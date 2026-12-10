package org.adnan.draftassistant;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.json.JSONObject;
final class LocalInference {
    private static native byte[] generate(byte[] path,byte[] prompt) throws IOException;
    static synchronized Map<String,String> analyze(File file,String raw)throws Exception {
        if(file==null||!file.isFile())throw new IOException("Download Qwen first");
        if(raw.contains("<|im_start|>")||raw.contains("<|im_end|>")||raw.contains("<think>")||raw.contains("</think>"))throw new IOException("Reserved template marker");
        try{System.loadLibrary("draft_llama");}catch(LinkageError e){throw new IOException("Native engine unavailable",e);}
        String prompt="<|im_start|>system\n"+AnalysisEngine.INSTRUCTIONS+"<|im_end|>\n<|im_start|>user\n"+raw+" /no_think<|im_end|>\n<|im_start|>assistant\n<think>\n\n</think>\n\n";
        String answer=new String(generate(file.getAbsolutePath().getBytes(StandardCharsets.UTF_8),prompt.getBytes(StandardCharsets.UTF_8)),StandardCharsets.UTF_8).trim();
        return AnalysisEngine.verify(raw,new JSONObject(answer));
    }
}
