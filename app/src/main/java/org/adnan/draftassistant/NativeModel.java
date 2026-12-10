package org.adnan.draftassistant;

import java.io.File;
import java.io.IOException;

/** Optional JNI runtime. Existing analysis modes remain available without it. */
final class NativeModel {
    private static final boolean AVAILABLE;
    static {
        boolean loaded=false;
        try { System.loadLibrary("draft_llama"); loaded=true; }
        catch (LinkageError | SecurityException ignored) {}
        AVAILABLE=loaded;
    }
    static boolean available(){return AVAILABLE;}
    static synchronized String generate(File model,String prompt)throws IOException{
        if(!AVAILABLE)throw new IOException("Native runtime is not installed");
        if(model==null||!model.isFile())throw new IOException("Model file missing");
        if(prompt==null||prompt.length()>24000)throw new IOException("Invalid prompt");
        byte[] result=infer(model.getAbsolutePath(),prompt.getBytes(java.nio.charset.StandardCharsets.UTF_8),4096,768);
        if(result==null||result.length==0)throw new IOException("Native inference failed");
        return new String(result,java.nio.charset.StandardCharsets.UTF_8);
    }
    private static native byte[] infer(String modelPath,byte[] prompt,int context,int maxTokens);
}
