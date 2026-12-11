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
    DraftStore(Context c){super(c,"drafts.db",null,3);}
    public void onCreate(SQLiteDatabase db){db.execSQL("CREATE TABLE drafts (id TEXT PRIMARY KEY, updated INTEGER NOT NULL, iv BLOB NOT NULL, ciphertext BLOB NOT NULL)");createHistory(db);results(db);}
    private void createHistory(SQLiteDatabase db){
        db.execSQL("CREATE TABLE draft_history (version_id INTEGER PRIMARY KEY AUTOINCREMENT, draft_id TEXT NOT NULL, updated INTEGER NOT NULL, iv BLOB NOT NULL, ciphertext BLOB NOT NULL)");
        db.execSQL("CREATE INDEX history_draft_idx ON draft_history(draft_id,version_id)");
    }
    private void results(SQLiteDatabase db){
        db.execSQL("CREATE TABLE outcomes (draft_id TEXT PRIMARY KEY, state TEXT NOT NULL, changed INTEGER NOT NULL)");
    }
    public void onUpgrade(SQLiteDatabase db,int a,int b){if(a<2)createHistory(db);if(a<3)results(db);}
    int bucket(String id){
        if(id==null)return 0;
        try(Cursor c=getReadableDatabase().rawQuery("SELECT state FROM outcomes WHERE draft_id=?",new String[]{id})){
            if(!c.moveToFirst())return 0;
            switch(c.getString(0)){
                case "saved":return 1;
                case "manualYes":return 3;
                case "failed":case "manualNo":return 2;
                case "unknown":return 3;
                default:return 0;
            }
        }
    }
    boolean duplicate(JSONObject d)throws Exception{
        String sig=Cases.signature(d);
        if(sig.isEmpty()||Cases.names(d,0).isEmpty())return false;
        for(Entry entry:list())if(bucket(entry.id)==1){
            JSONObject old=load(entry.id);
            if(sig.equals(Cases.signature(old)))return true;
            if(old.has("webBackup")&&sig.equals(Cases.signature(old.getJSONObject("webBackup"))))return true;
        }
        return false;
    }
    boolean locked(String id){int b=bucket(id);return b==1||b==3;}
    void mark(String id,String state){
        if(bucket(id)==1)return;
        if(id==null)return;
        if("manualYes".equals(state))state="unknown";
        getWritableDatabase().execSQL("INSERT OR REPLACE INTO outcomes SELECT id,?,? FROM drafts WHERE id=?",new Object[]{state,System.currentTimeMillis(),id});
    }
    String outcome(String id){
        try(Cursor c=getReadableDatabase().rawQuery("SELECT state FROM outcomes WHERE draft_id=?",new String[]{id})){
            if(!c.moveToFirst())return "محلية";
            switch(c.getString(0)){
                case "saved":return "أكد الموقع حفظ الدعوى";
                case "failed":return "أبلغ الموقع بفشل الحفظ";
                case "unknown":return "نتيجة غير مؤكدة • تحقق من الدعاوى";
                case "filled":return "تمت التعبئة فقط";
                case "manualYes":return "حفظ مؤكد منك";
                case "manualNo":return "فشل مؤكد منك";
                default:return "لم تكتمل التعبئة";
            }
        }
    }
    private SecretKey key() throws Exception {
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(ks.containsAlias(ALIAS)) return (SecretKey)ks.getKey(ALIAS,null);
        KeyGenerator gen=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        gen.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build());
        return gen.generateKey();
    }
    private static final String OPTION_CACHE="cascade_options_v1";
    void cacheOptions(JSONObject doc)throws Exception{
        org.json.JSONArray fields=doc.optJSONArray("fields");
        if(fields==null)return;
        JSONObject cache=new JSONObject();
        try{cache=load(OPTION_CACHE);}catch(Exception ignored){}
        boolean changed=false;
        for(int i=0;i<fields.length();i++){
            JSONObject f=fields.optJSONObject(i);
            if(f==null)continue;
            JSONObject m=f.optJSONObject("meta");
            if(m==null||m.isNull("context"))continue;
            org.json.JSONArray options=m.optJSONArray("options");
            if(options==null||options.length()==0)continue;
            boolean populated=false;
            for(int n=0;n<options.length();n++){org.json.JSONArray o=options.optJSONArray(n);if(o!=null&&!o.optString(0).isEmpty())populated=true;}
            if(!populated)continue;
            org.json.JSONArray parents=new org.json.JSONArray(m.getString("context"));
            boolean complete=true;for(int n=0;n<parents.length();n++)if(parents.optString(n).isEmpty())complete=false;
            if(!complete)continue;
            String name=Cases.key(f).optString(1);
            if(!name.equals("Lawsuit.Side1No")&&!name.equals("Lawsuit.Side2No"))continue;
            String k=name+":"+m.getString("context");
            if(!options.toString().equals(cache.optString(k))){
                cache.put(k,options.toString());changed=true;
            }
        }
        if(changed&&cache.toString().length()<500000)save(OPTION_CACHE,cache);
    }
    org.json.JSONArray cachedOptions(String name,String context){
        try{return new org.json.JSONArray(load(OPTION_CACHE).getString(name+":"+context));}
        catch(Exception ignored){return new org.json.JSONArray();}
    }
    void save(String id, JSONObject json) throws Exception {
        if(locked(id))throw new IllegalStateException("Locked");
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key());
        cipher.updateAAD(id.getBytes(StandardCharsets.UTF_8));
        ContentValues v=new ContentValues();v.put("id",id);v.put("updated",System.currentTimeMillis());v.put("iv",cipher.getIV());
        v.put("ciphertext",cipher.doFinal(json.toString().getBytes(StandardCharsets.UTF_8)));
        SQLiteDatabase db=getWritableDatabase();
        db.beginTransaction();
        try {
            // Retain older encrypted snapshots atomically with the new draft.
            db.execSQL("INSERT INTO draft_history(draft_id,updated,iv,ciphertext) SELECT id,updated,iv,ciphertext FROM drafts WHERE id=?",new Object[]{id});
            if(db.insertWithOnConflict("drafts",null,v,SQLiteDatabase.CONFLICT_REPLACE)==-1) throw new IllegalStateException("Write failed");
            db.execSQL("DELETE FROM draft_history WHERE draft_id=? AND version_id NOT IN (SELECT version_id FROM draft_history WHERE draft_id=? ORDER BY version_id DESC LIMIT 60)",new Object[]{id,id});
            db.setTransactionSuccessful();
        } finally {db.endTransaction();}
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
            while(c.moveToNext())if(!OPTION_CACHE.equals(c.getString(0))&&!"browser_template_v1".equals(c.getString(0)))entries.add(new Entry(c.getString(0),c.getLong(1)));
        }return entries;
    }
    static final class Version {
        final long id,updated;
        Version(long id,long updated){this.id=id;this.updated=updated;}
    }
    List<Version> history(String id){
        List<Version> versions=new ArrayList<>();
        try(Cursor c=getReadableDatabase().query("draft_history",new String[]{"version_id","updated"},"draft_id=?",new String[]{id},null,null,"version_id DESC")){
            while(c.moveToNext())versions.add(new Version(c.getLong(0),c.getLong(1)));
        }
        return versions;
    }
    JSONObject loadVersion(String id,long version) throws Exception {
        try(Cursor c=getReadableDatabase().query("draft_history",new String[]{"iv","ciphertext"},"draft_id=? AND version_id=?",new String[]{id,Long.toString(version)},null,null,null)){
            if(!c.moveToFirst())throw new IllegalStateException("Missing version");
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,c.getBlob(0)));
            cipher.updateAAD(id.getBytes(StandardCharsets.UTF_8));
            return new JSONObject(new String(cipher.doFinal(c.getBlob(1)),StandardCharsets.UTF_8));
        }
    }
    void delete(String id){
        if(locked(id))return;
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{
            db.delete("draft_history","draft_id=?",new String[]{id});
            db.delete("outcomes","draft_id=?",new String[]{id});
            db.delete("drafts","id=?",new String[]{id});
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
    }
}
