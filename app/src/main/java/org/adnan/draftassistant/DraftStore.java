package org.adnan.draftassistant;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONObject;

final class DraftStore extends SQLiteOpenHelper {
    private static final String ALIAS="drafts_v1";
    DraftStore(Context c){super(c,"drafts.db",null,1);}
    public void onCreate(SQLiteDatabase db){db.execSQL("CREATE TABLE drafts (id TEXT PRIMARY KEY, updated INTEGER NOT NULL, iv BLOB NOT NULL, ciphertext BLOB NOT NULL)");}
    public void onUpgrade(SQLiteDatabase db,int a,int b){throw new IllegalStateException("Migration required");}
    private SecretKey key() throws Exception {
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(ks.containsAlias(ALIAS)) return (SecretKey)ks.getKey(ALIAS,null);
        KeyGenerator gen=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        gen.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build());
        return gen.generateKey();
    }
    void save(String id, JSONObject json) throws Exception {
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key());
        cipher.updateAAD(id.getBytes(StandardCharsets.UTF_8));
        ContentValues v=new ContentValues();v.put("id",id);v.put("updated",System.currentTimeMillis());v.put("iv",cipher.getIV());
        v.put("ciphertext",cipher.doFinal(json.toString().getBytes(StandardCharsets.UTF_8)));
        if(getWritableDatabase().insertWithOnConflict("drafts",null,v,SQLiteDatabase.CONFLICT_REPLACE)==-1) throw new IllegalStateException("Write failed");
    }
    JSONObject load(String id) throws Exception {
        try(Cursor c=getReadableDatabase().query("drafts",new String[]{"iv","ciphertext"},"id=?",new String[]{id},null,null,null)){
            if(!c.moveToFirst()) throw new IllegalStateException("Missing draft");
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,c.getBlob(0)));
            cipher.updateAAD(id.getBytes(StandardCharsets.UTF_8));
            return new JSONObject(new String(cipher.doFinal(c.getBlob(1)),StandardCharsets.UTF_8));
        }
    }
    static final class Entry {final String id;final long updated;Entry(String id,long updated){this.id=id;this.updated=updated;}}
    List<Entry> list(){
        List<Entry> entries=new ArrayList<>();
        try(Cursor c=getReadableDatabase().query("drafts",new String[]{"id","updated"},null,null,null,null,"updated DESC")){
            while(c.moveToNext())entries.add(new Entry(c.getString(0),c.getLong(1)));
        }return entries;
    }
    void delete(String id){getWritableDatabase().delete("drafts","id=?",new String[]{id});}
}
