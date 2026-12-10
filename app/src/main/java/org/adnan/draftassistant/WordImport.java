package org.adnan.draftassistant;

import java.io.*;
import java.util.zip.*;
import org.xmlpull.v1.XmlPullParser;
import android.util.Xml;

final class WordImport {
    private static final int MAX_XML=8*1024*1024, MAX_TEXT=200000;
    static String read(InputStream input)throws Exception{
        try(ZipInputStream zip=new ZipInputStream(input)){
            ZipEntry entry;int count=0;
            while((entry=zip.getNextEntry())!=null){
                if(++count>2000)throw new IOException("Too many entries");
                if(!"word/document.xml".equals(entry.getName())){zip.closeEntry();continue;}
                ByteArrayOutputStream out=new ByteArrayOutputStream();
                byte[] buffer=new byte[8192];int n;
                while((n=zip.read(buffer))!=-1){
                    if(out.size()+n>MAX_XML)throw new IOException("Document too large");
                    out.write(buffer,0,n);
                }
                XmlPullParser p=Xml.newPullParser();
                p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES,true);
                p.setInput(new ByteArrayInputStream(out.toByteArray()),null);
                StringBuilder text=new StringBuilder();
                String ns="http://schemas.openxmlformats.org/wordprocessingml/2006/main";
                for(int event=p.getEventType();event!=XmlPullParser.END_DOCUMENT;event=p.next()){
                    if(event==XmlPullParser.DOCDECL)throw new IOException("Unsupported XML");
                    if(event==XmlPullParser.START_TAG&&ns.equals(p.getNamespace())){
                        if("t".equals(p.getName()))text.append(p.nextText());
                        else if("tab".equals(p.getName()))text.append(' ');
                        else if("br".equals(p.getName()))text.append('\n');
                    }else if(event==XmlPullParser.END_TAG&&ns.equals(p.getNamespace())&&"p".equals(p.getName()))text.append('\n');
                    if(text.length()>MAX_TEXT)throw new IOException("Text too large");
                }
                return text.toString().trim();
            }
        }
        throw new IOException("Not a DOCX document");
    }
    static java.util.Map<String,String> sections(String text){
        java.util.Map<String,String> result=new java.util.LinkedHashMap<>();
        String active=null;
        for(String line:text.split("\\r?\\n")){
            String s=line.trim();
            java.util.regex.Matcher m=java.util.regex.Pattern.compile("^(المدعي|المدعى عليه|موضوع الدعوى|وقائع الدعوى|تفاصيل الدعوى|أسباب الدعوى|اسباب الدعوى|الأسانيد|الاسانيد|طلبات المدعي|الطلبات)\\s*[:：]\\s*(.*)$").matcher(s);
            if(m.matches()){
                String h=m.group(1);
                active=h.equals("المدعي")?"plaintiff":h.equals("المدعى عليه")?"defendant":h.equals("موضوع الدعوى")?"subject":h.contains("وقائع")||h.contains("تفاصيل")?"lawsDetlsEditor":h.contains("سباب")||h.contains("سانيد")?"lawsResEditor":"plaReqEditor";
                if(!m.group(2).isEmpty())result.merge(active,m.group(2),(a,b)->a+"\n"+b);
            }else if(active!=null&&!active.equals("plaintiff")&&!active.equals("defendant")&&!active.equals("subject")&&!s.isEmpty())result.merge(active,s,(a,b)->a+"\n"+b);
        }
        return result;
    }
}
