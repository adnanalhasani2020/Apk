package org.adnan.draftassistant;

import org.json.*;
import java.util.*;

final class Cases {
    static String group(int index){return index==0?"Plaintiffs":"Defendants";}
    static JSONArray key(JSONObject f)throws Exception{return new JSONArray(f.getString("key"));}
    static String names(JSONObject doc,int side)throws Exception{
        StringBuilder out=new StringBuilder();
        JSONArray a=doc.getJSONArray("fields");
        for(int i=0;i<a.length();i++){
            JSONObject f=a.getJSONObject(i);String n=key(f).optString(1),v=f.optString("value").trim();
            if(n.startsWith(group(side)+"[")&&n.endsWith("].LitName")&&!v.isEmpty()){
                if(out.length()>0)out.append("، ");out.append(v);
            }
        }
        return out.toString();
    }
    static String query(String s){
        return s.toLowerCase(Locale.ROOT).replaceAll("[\\u064B-\\u065Fـ\\s]","").replaceAll("[إأآ]","ا").replace('ى','ي');
    }
    private static void clear(JSONObject f)throws Exception{
        String t=key(f).optString(2);
        if(t.startsWith("select-"))return;
        if(t.equals("checkbox")||t.equals("radio"))f.put("value",false);
        else f.put("value","");
    }
    static JSONObject blank(JSONObject original)throws Exception{
        JSONObject d=new JSONObject(original.toString());
        d.remove("webBackup");d.remove("notes");d.remove("pendingImport");
        JSONArray a=d.getJSONArray("fields");
        for(int i=0;i<a.length();i++)clear(a.getJSONObject(i));
        return d;
    }
    static void append(JSONObject d,int side)throws Exception{
        JSONArray a=d.getJSONArray("fields"),rows=d.getJSONArray("rows"),result=new JSONArray();
        int n=rows.getInt(side),last=-1;
        String g=group(side);
        for(int i=0;i<a.length();i++)if(key(a.getJSONObject(i)).optString(1).startsWith(g+"["))last=i;
        if(last<0)throw new IllegalStateException();
        int added=0;
        for(int i=0;i<a.length();i++){
            result.put(a.getJSONObject(i));
            if(i!=last)continue;
            for(int j=0;j<a.length();j++){
                JSONObject f=new JSONObject(a.getJSONObject(j).toString());JSONArray k=key(f);
                if(!k.optString(1).startsWith(g+"[0]"))continue;
                clear(f);
                k.put(0,k.optString(0).replace(g+"_0__",g+"_"+n+"__").replace(g+"[0]",g+"["+n+"]"));
                k.put(1,k.getString(1).replace(g+"[0]",g+"["+n+"]"));
                f.put("key",k.toString());result.put(f);added++;
            }
        }
        if(added==0)throw new IllegalStateException();
        d.put("fields",result);rows.put(side,n+1);
    }
    static String signature(JSONObject d)throws Exception{
        TreeMap<String,String> fields=new TreeMap<>();
        JSONArray a=d.getJSONArray("fields");
        for(int i=0;i<a.length();i++){
            JSONObject f=a.getJSONObject(i);JSONArray k=key(f);
            String value=f.optString("value").trim();
            if(value.isEmpty()||value.equals("false")||value.equals("[]"))continue;
            fields.put(k.optString(1,k.optString(0))+"#"+k.optString(3),value);
        }
        return fields.isEmpty()?"":new JSONObject(fields).toString();
    }
}
