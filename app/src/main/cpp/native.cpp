#include <jni.h>
#include <llama.h>
#include <vector>
#include <string>
#include <memory>
#include <mutex>
#include <stdexcept>
#include <algorithm>
static std::mutex gate;
static std::string bytes(JNIEnv* e,jbyteArray a){
    std::string s(e->GetArrayLength(a),'\0');
    e->GetByteArrayRegion(a,0,s.size(),reinterpret_cast<jbyte*>(s.data()));return s;
}
extern "C" JNIEXPORT jbyteArray JNICALL Java_org_adnan_draftassistant_LocalInference_generate(JNIEnv* e,jclass,jbyteArray path,jbyteArray input,jobject cancelled){
    std::lock_guard<std::mutex> lock(gate);
    try {
        jclass flagClass=e->GetObjectClass(cancelled);
        jmethodID get=e->GetMethodID(flagClass,"get","()Z");
        auto check=[&](){if(e->CallBooleanMethod(cancelled,get))throw std::runtime_error("Cancelled");};
        check();
        static bool initialized=[](){llama_backend_init();return true;}(); (void)initialized;
        auto mp=llama_model_default_params();mp.n_gpu_layers=0;mp.use_mmap=true;
        std::unique_ptr<llama_model,decltype(&llama_model_free)> model(llama_model_load_from_file(bytes(e,path).c_str(),mp),llama_model_free);
        check();
        if(!model)throw std::runtime_error("Model load failed");
        auto cp=llama_context_default_params();cp.n_ctx=4096;cp.n_batch=256;cp.n_ubatch=64;cp.n_threads=2;cp.n_threads_batch=2;
        std::unique_ptr<llama_context,decltype(&llama_free)> ctx(llama_init_from_model(model.get(),cp),llama_free);
        if(!ctx)throw std::runtime_error("Context allocation failed");
        auto vocab=llama_model_get_vocab(model.get());
        auto prompt=bytes(e,input);
        int n=llama_tokenize(vocab,prompt.data(),prompt.size(),nullptr,0,false,true);
        if(n>=0)throw std::runtime_error("Tokenization failed");
        std::vector<llama_token> tokens(-n);
        n=llama_tokenize(vocab,prompt.data(),prompt.size(),tokens.data(),tokens.size(),false,true);
        if(n<=0||n>3072)throw std::runtime_error("Document exceeds local context");
        for(int i=0;i<n;i+=256){
            check();
            auto batch=llama_batch_get_one(tokens.data()+i,std::min(256,n-i));
            if(llama_decode(ctx.get(),batch)!=0)throw std::runtime_error("Prompt decode failed");
        }
        std::unique_ptr<llama_sampler,decltype(&llama_sampler_free)> sampler(llama_sampler_init_greedy(),llama_sampler_free);
        std::string result;bool ended=false;
        for(int i=0;i<1024;i++){
            check();
            auto token=llama_sampler_sample(sampler.get(),ctx.get(),-1);
            if(llama_vocab_is_eog(vocab,token)){ended=true;break;}
            char piece[256];int len=llama_token_to_piece(vocab,token,piece,sizeof(piece),0,false);
            if(len<0)throw std::runtime_error("Token too long");
            result.append(piece,len);
            if(llama_decode(ctx.get(),llama_batch_get_one(&token,1))!=0)throw std::runtime_error("Generation failed");
        }
        if(!ended)throw std::runtime_error("Output exceeded limit");
        auto out=e->NewByteArray(result.size());
        if(out)e->SetByteArrayRegion(out,0,result.size(),reinterpret_cast<const jbyte*>(result.data()));
        return out;
    }catch(const std::exception& ex){e->ThrowNew(e->FindClass("java/io/IOException"),ex.what());return nullptr;}
}
