package org.adnan.draftassistant;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.JSONObject;
final class LocalInference {
    interface Progress { void update(int done,int total); }
    private static native long open(byte[] path) throws IOException;
    private static native void close(long handle);
    private static native byte[] generate(long handle,byte[] prompt,AtomicBoolean cancelled) throws IOException;
    static List<String> chunks(String raw){
        List<String> parts=new ArrayList<>();
        for(int start=0;start<raw.length();){
            int end=Math.min(raw.length(),start+900);
            if(end<raw.length()){
                int cut=raw.lastIndexOf('\n',end-1);
                if(cut<start+450)cut=raw.lastIndexOf(' ',end-1);
                if(cut>=start+450)end=cut+1;
                if(Character.isHighSurrogate(raw.charAt(end-1)))end--;
            }
            parts.add(raw.substring(start,end));start=end;
        }
        return parts;
    }
    static void merge(Map<String,String> result,Set<String> conflicts,Map<String,String> part,String raw){
        for(Map.Entry<String,String> e:part.entrySet()){
            String k=e.getKey(),v=e.getValue();
            if(conflicts.contains(k))continue;
            String old=result.get(k);
            if(old==null||v.contains(old)){result.put(k,v);continue;}
            if(old.contains(v))continue;
            if(k.endsWith("Editor")){
                int a=raw.indexOf(old),b=raw.indexOf(v,a+old.length());
                if(a>=0&&b>=0&&raw.substring(a+old.length(),b).trim().isEmpty()){
                    result.put(k,raw.substring(a,b+v.length()));continue;
                }
            }
            result.remove(k);conflicts.add(k);
        }
    }
    static synchronized Map<String,String> analyze(File file,String raw,AtomicBoolean cancelled,Progress progress)throws Exception {
        if(file==null||!file.isFile())throw new IOException("Download Qwen first");
        if(raw.contains("<|im_start|>")||raw.contains("<|im_end|>")||raw.contains("<think>")||raw.contains("</think>"))throw new IOException("Reserved template marker");
        try{System.loadLibrary("draft_llama");}catch(LinkageError e){throw new IOException("Native engine unavailable",e);}
        List<String> parts=chunks(raw);
        Map<String,String> result=new LinkedHashMap<>();
        Set<String> conflicts=new HashSet<>();
        progress.update(0,parts.size());
        if(cancelled.get())throw new InterruptedIOException("Cancelled");
        long handle=open(file.getAbsolutePath().getBytes(StandardCharsets.UTF_8));
        try {
        for(int i=0;i<parts.size();i++){
            if(cancelled.get())throw new InterruptedIOException("Cancelled");
            String part=parts.get(i);
            String prompt="<|im_start|>system\n"+AnalysisEngine.INSTRUCTIONS+"<|im_end|>\n<|im_start|>user\n"+part+" /no_think<|im_end|>\n<|im_start|>assistant\n<think>\n\n</think>\n\n";
            String answer=new String(generate(handle,prompt.getBytes(StandardCharsets.UTF_8),cancelled),StandardCharsets.UTF_8).trim();
            if(cancelled.get())throw new InterruptedIOException("Cancelled");
            merge(result,conflicts,AnalysisEngine.verify(part,new JSONObject(answer)),raw);
            progress.update(i+1,parts.size());
        }
        return result;
        } finally { close(handle); }
    }
}
