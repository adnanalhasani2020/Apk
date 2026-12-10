package org.adnan.draftassistant;
import org.junit.Test;
import org.json.JSONObject;
import java.util.Map;
import static org.junit.Assert.*;

public class AnalysisEngineTest {
    @Test public void rejectsRewrittenText() throws Exception {
        String raw="محمد أحمد\nلم يسدد المبلغ.\nالطلبات: إعادة المبلغ";
        JSONObject reply=new JSONObject().put("plaintiff","محمد أحمد").put("lawsDetlsEditor","لم يدفع المبلغ.").put("plaReqEditor","إعادة المبلغ");
        Map<String,String> result=AnalysisEngine.verify(raw,reply);
        assertEquals("محمد أحمد",result.get("plaintiff"));
        assertFalse(result.containsKey("lawsDetlsEditor"));
        assertEquals("إعادة المبلغ",result.get("plaReqEditor"));
    }
    @Test public void preservesParagraphWhitespace() throws Exception {
        String original="فقرة أولى.\n\n  فقرة ثانية.";
        assertEquals(original,AnalysisEngine.verify("الوقائع:\n"+original,new JSONObject().put("lawsDetlsEditor",original)).get("lawsDetlsEditor"));
    }
    @Test public void ignoresUnknownAndNonStringFields() throws Exception {
        assertTrue(AnalysisEngine.verify("123",new JSONObject().put("plaintiffPhone",123).put("unknown","123")).isEmpty());
    }
    @Test public void structuredImportPreservesText() throws Exception {
        String original="فقرة أولى.\n\nفقرة ثانية.";
        assertEquals(original,AnalysisEngine.structuredOrText(new JSONObject().put("lawsDetlsEditor",original).toString()).get("lawsDetlsEditor"));
    }
}
