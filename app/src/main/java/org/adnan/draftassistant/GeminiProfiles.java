package org.adnan.draftassistant;
import android.content.*;
import android.security.keystore.*;
import android.util.Base64;
import java.security.KeyStore;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import java.nio.charset.StandardCharsets;
import org.json.*;
final class GeminiProfiles {
    private static final String ALIAS="gemini_profiles_v1";
    private final SharedPreferences prefs;
    GeminiProfiles(Context c){prefs=c.getSharedPreferences("gemini_profiles",Context.MODE_PRIVATE);}
    private SecretKey key() throws Exception {
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(ks.containsAlias(ALIAS))return (SecretKey)ks.getKey(ALIAS,null);
        KeyGenerator gen=KeyGenerator.getInstance("AES","AndroidKeyStore");
        gen.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build());
        return gen.generateKey();
    }
    JSONArray read() throws Exception {
        String blob=prefs.getString("data",null);if(blob==null)return new JSONArray();
        byte[] all=Base64.decode(blob,Base64.NO_WRAP);
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,all,0,12));
        return new JSONArray(new String(cipher.doFinal(all,12,all.length-12),StandardCharsets.UTF_8));
    }
    void save(JSONArray a) throws Exception {
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key());
        byte[] iv=cipher.getIV(), encrypted=cipher.doFinal(a.toString().getBytes(StandardCharsets.UTF_8));
        if(iv.length!=12)throw new IllegalStateException("IV");
        byte[] all=new byte[iv.length+encrypted.length];System.arraycopy(iv,0,all,0,iv.length);System.arraycopy(encrypted,0,all,iv.length,encrypted.length);
        if(!prefs.edit().putString("data",Base64.encodeToString(all,Base64.NO_WRAP)).putInt("next",0).commit())throw new java.io.IOException("Save failed");
    }
    int nextIndex(int count){return count==0?0:Math.floorMod(prefs.getInt("next",0),count);}
    JSONObject take() throws Exception {
        synchronized(GeminiProfiles.class){
            JSONArray a=read();if(a.length()==0)throw new IllegalStateException("No profiles");
            int index=nextIndex(a.length());
            if(!prefs.edit().putInt("next",(index+1)%a.length()).commit())throw new java.io.IOException("Save failed");
            return a.getJSONObject(index);
        }
    }
}
