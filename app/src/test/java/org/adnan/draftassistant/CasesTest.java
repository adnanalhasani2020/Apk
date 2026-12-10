package org.adnan.draftassistant;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class CasesTest {
 @Test public void preserveOptionsAndSeparatePeople() throws Exception{
  JSONObject d=new JSONObject().put("offline",true).put("rows",new JSONArray("[1,1,0]")).put("notes","secret");
  JSONArray a=new JSONArray();d.put("fields",a);
  for(String g:new String[]{"Plaintiffs","Defendants"})for(String field:new String[]{"LitName","NatiNo"}){
    boolean choice=field.equals("NatiNo");
    JSONArray k=new JSONArray().put(g+"_0__"+field).put(g+"[0]."+field).put(choice?"select-one":"text").put("");
    a.put(new JSONObject().put("key",k.toString()).put("value",choice?"1":"أحمد").put("meta",new JSONObject().put("options",new JSONArray().put("Y"))));
  }
  JSONObject blank=Cases.blank(d);
  assertFalse(blank.has("notes"));assertEquals("",Cases.names(blank,0));
  assertEquals("أحمد",Cases.names(d,1));
  assertEquals("1",blank.getJSONArray("fields").getJSONObject(1).getString("value"));
  assertEquals("احمد",Cases.query("أحْمَد"));
  for(int i=1;i<12;i++)Cases.append(blank,0);
  Cases.append(blank,1);
  assertEquals(12,blank.getJSONArray("rows").getInt(0));
  assertEquals("Plaintiffs[11].LitName",Cases.key(blank.getJSONArray("fields").getJSONObject(22)).getString(1));
  assertEquals("Defendants_1__NatiNo",Cases.key(blank.getJSONArray("fields").getJSONObject(27)).getString(0));
  assertEquals(1,blank.getJSONArray("fields").getJSONObject(27).getJSONObject("meta").getJSONArray("options").length());
  assertNotEquals(Cases.signature(d),Cases.signature(blank));
 }
}