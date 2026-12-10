package org.adnan.draftassistant;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
public class LocalInferenceTest {
 @Test public void splitPreservesEveryCharacter(){
   String raw=("نص الدعوى الأصلية 😀\n").repeat(200);
   List<String> parts=LocalInference.chunks(raw);
   assertTrue(parts.size()>1);
   assertEquals(raw,String.join("",parts));
   for(String p:parts)assertTrue(p.length()<=900);
 }
 @Test public void mergeAdjacentVerbatim(){
   Map<String,String> out=new LinkedHashMap<>();
   Set<String> conflicts=new HashSet<>();
   String raw="الواقعة الأولى\nالواقعة الثانية";
   LocalInference.merge(out,conflicts,Collections.singletonMap("lawsDetlsEditor","الواقعة الأولى"),raw);
   LocalInference.merge(out,conflicts,Collections.singletonMap("lawsDetlsEditor","الواقعة الثانية"),raw);
   assertEquals(raw,out.get("lawsDetlsEditor"));
 }
 @Test public void rejectConflictingNames(){
   Map<String,String> out=new LinkedHashMap<>();
   Set<String> conflicts=new HashSet<>();
   LocalInference.merge(out,conflicts,Collections.singletonMap("plaintiff","أحمد"),"أحمد محمد");
   LocalInference.merge(out,conflicts,Collections.singletonMap("plaintiff","محمد"),"أحمد محمد");
   assertFalse(out.containsKey("plaintiff"));
   assertTrue(conflicts.contains("plaintiff"));
 }
}
