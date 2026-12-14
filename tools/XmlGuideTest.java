package org.kinolite.probe;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import java.util.zip.GZIPOutputStream;
public final class XmlGuideTest {
    private static int n;
    private static final long NOW=XmlGuide.time("20261214200000 +0000");
    private static final Set<String> IDS=Collections.singleton("a");
    private static byte[] bytes(String s){return s.getBytes(StandardCharsets.UTF_8);}
    private static XmlGuide parse(String s)throws Exception{return XmlGuide.parse(bytes(s),IDS,NOW);}
    private static String p(String id,String start,String end,String title){return "<programme channel=\""+id+"\" start=\""+start+"\" stop=\""+end+"\"><title>"+title+"</title></programme>";}
    private static String tv(String s){return "<tv>"+s+"</tv>";}
    private static void check(boolean v){if(!v)throw new AssertionError("check "+n);n++;}
    private static void reject(String s)throws Exception{try{parse(s);throw new AssertionError("invalid accepted");}catch(org.xml.sax.SAXException|IOException expected){n++;}}
    public static void main(String[] args)throws Exception{
        check(XmlGuide.time("20261214230000 +0300")==NOW);
        check(XmlGuide.time("20261214200000")==NOW);
        try{XmlGuide.time("20260230000000");throw new AssertionError("bad date");}catch(DateTimeException expected){n++;}
        String first=p("a","20261214193000","20261214203000","Новости &amp; погода");
        String second=p("a","20261214203000","20261214210000","Кино");
        String other=p("b","20261214193000","20261214203000","Other");
        String xml=tv(second+other+first);
        XmlGuide g=parse(xml);
        check(g.count()==2);
        check(g.describe("a",NOW,ZoneOffset.ofHours(3)).equals("Сейчас: Новости & погода  •  Далее 23:30: Кино"));
        check(g.describe("a",NOW+1800,ZoneOffset.UTC).equals("Сейчас: Кино"));
        check(g.describe("a",NOW+3600,ZoneOffset.UTC).contains("устарела"));
        check(g.describe("b",NOW,ZoneOffset.UTC).contains("Нет программы"));
        check(parse(tv(first+first)).describe("a",NOW,ZoneOffset.UTC).contains("противоречива"));
        check(parse(tv(p("a","20261214210000","20261214220000","Future"))).describe("a",NOW,ZoneOffset.UTC).startsWith("Сейчас: нет данных"));
        check(parse(tv(p("a","20261214210000","","No stop"))).count()==0);
        reject("<bad/>");reject("<tv>");reject("<!DOCTYPE tv SYSTEM 'file:///etc/passwd'><tv/>");
        reject("<!DOCTYPE tv [<!ENTITY x 'boom'>]><tv>&x;</tv>");
        reject(tv(first.repeat(97)));
        ByteArrayOutputStream out=new ByteArrayOutputStream();try(GZIPOutputStream zip=new GZIPOutputStream(out)){zip.write(bytes(xml));}
        check(XmlGuide.parse(out.toByteArray(),IDS,NOW).count()==2);
        try{XmlGuide.parse(new byte[XmlGuide.FILE_LIMIT+1],IDS,NOW);throw new AssertionError("limit");}catch(IOException expected){n++;}
        System.out.println("XmlGuide: "+n+" checks PASS");
    }
}
