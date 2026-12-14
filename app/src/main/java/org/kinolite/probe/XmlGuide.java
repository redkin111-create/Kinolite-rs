package org.kinolite.probe;

import java.io.*;
import java.time.*;
import java.time.format.*;
import java.util.*;
import java.util.zip.GZIPInputStream;
import javax.xml.parsers.SAXParserFactory;
import org.xml.sax.*;
import org.xml.sax.ext.DefaultHandler2;

/** Bounded XMLTV snapshot, exact channel IDs, no external entities or network. */
final class XmlGuide {
    static final int FILE_LIMIT=8*1024*1024, XML_LIMIT=16*1024*1024, MAX_ROWS=8192;
    private static final DateTimeFormatter TIME=DateTimeFormatter.ofPattern("uuuuMMddHHmmss",Locale.ROOT).withResolverStyle(ResolverStyle.STRICT);
    private static final DateTimeFormatter DISPLAY=DateTimeFormatter.ofPattern("HH:mm",Locale.ROOT);
    private final Map<String,List<Programme>> rows;
    private XmlGuide(Map<String,List<Programme>> rows){this.rows=rows;}
    static XmlGuide empty(){return new XmlGuide(Collections.emptyMap());}
    static final class Programme {
        final long start,end;
        final String title;
        Programme(long start,long end,String title){this.start=start;this.end=end;this.title=title;}
    }
    static long time(String value){
        if(value==null)throw new DateTimeException("missing timestamp");
        String s=value.trim();
        if(!s.matches("[0-9]{14}( [+-][0-9]{4})?"))throw new DateTimeException("unsupported timestamp");
        ZoneOffset offset=s.length()==14?ZoneOffset.UTC:ZoneOffset.of(s.substring(15));
        return LocalDateTime.parse(s.substring(0,14),TIME).toEpochSecond(offset);
    }
    static XmlGuide parse(byte[] file,Set<String> ids,long now)throws Exception {
        if(file==null||file.length==0||file.length>FILE_LIMIT||ids.size()>512)throw new IOException("guide limit");
        Handler h=new Handler(ids,now);
        SAXParserFactory factory=SAXParserFactory.newInstance();
        factory.setNamespaceAware(false);factory.setValidating(false);
        XMLReader reader=factory.newSAXParser().getXMLReader();
        reader.setFeature("http://xml.org/sax/features/external-general-entities",false);
        reader.setFeature("http://xml.org/sax/features/external-parameter-entities",false);
        reader.setProperty("http://xml.org/sax/properties/lexical-handler",h);
        reader.setContentHandler(h);reader.setErrorHandler(h);reader.setEntityResolver(h);
        try(InputStream raw=new ByteArrayInputStream(file);
            InputStream decoded=file.length>=2&&(file[0]&255)==31&&(file[1]&255)==139?new GZIPInputStream(raw):raw;
            InputStream bounded=new Bounded(decoded)){
            reader.parse(new InputSource(bounded));
        }
        if(!h.root||h.depth!=0)throw new IOException("invalid guide");
        for(List<Programme> list:h.rows.values())list.sort(Comparator.comparingLong(p->p.start));
        return new XmlGuide(h.rows);
    }
    int count(){int n=0;for(List<Programme> list:rows.values())n+=list.size();return n;}
    String describe(String id,long now,ZoneId zone){
        List<Programme> list=rows.get(id);
        if(list==null||list.isEmpty())return "Нет программы передач";
        Programme current=null,next=null;
        for(Programme p:list){
            if(p.start<=now&&now<p.end){if(current!=null)return "Программа передач противоречива";current=p;}
            if(p.start>now&&next==null)next=p;
            else if(next!=null&&p.start==next.start&&p!=next)return "Программа передач противоречива";
        }
        if(current!=null&&next!=null&&current.end>next.start)return "Программа передач противоречива";
        if(current==null&&next==null)return "Программа передач устарела";
        return (current==null?"Сейчас: нет данных":"Сейчас: "+current.title)+
            (next==null?"":"  •  Далее "+DISPLAY.format(Instant.ofEpochSecond(next.start).atZone(zone))+": "+next.title);
    }
    private static final class Bounded extends FilterInputStream {
        int total;
        Bounded(InputStream in){super(in);}
        private void add(int n)throws IOException{if(n>0){total+=n;if(total>XML_LIMIT)throw new IOException("expanded XML limit");}if(Thread.currentThread().isInterrupted())throw new IOException("cancelled");}
        @Override public int read()throws IOException{int b=in.read();add(b<0?0:1);return b;}
        @Override public int read(byte[] b,int off,int len)throws IOException{int n=in.read(b,off,len);add(n);return n;}
    }
    private static final class Handler extends DefaultHandler2 {
        final Set<String> ids;
        final long now;
        final Map<String,List<Programme>> rows=new HashMap<>();
        int depth,count,titleDepth;
        boolean root;
        String id;
        long start,end;
        StringBuilder title;
        Handler(Set<String> ids,long now){this.ids=ids;this.now=now;}
        @Override public void startDTD(String name,String publicId,String systemId)throws SAXException{throw new SAXException("DTD disabled");}
        @Override public InputSource resolveEntity(String publicId,String systemId)throws SAXException{throw new SAXException("external entity disabled");}
        @Override public InputSource resolveEntity(String name,String publicId,String base,String systemId)throws SAXException{throw new SAXException("external entity disabled");}
        @Override public void error(SAXParseException e)throws SAXException{throw e;}
        @Override public void fatalError(SAXParseException e)throws SAXException{throw e;}
        @Override public void startElement(String uri,String local,String q,Attributes a)throws SAXException{
            if(++depth>32||Thread.currentThread().isInterrupted())throw new SAXException("guide limit");
            if(depth==1){if(!"tv".equals(q)||root)throw new SAXException("expected tv");root=true;}
            if(depth==2&&"programme".equals(q)){
                id=null;title=null;titleDepth=0;
                String channel=a.getValue("channel");
                if(channel==null||!ids.contains(channel))return;
                try{start=time(a.getValue("start"));end=time(a.getValue("stop"));}
                catch(DateTimeException e){return;}
                if(start<0||end<=start||end<=now||start>now+86400)return;
                id=channel;
            }else if(depth==3&&id!=null&&"title".equals(q)&&title==null){title=new StringBuilder();titleDepth=depth;}
        }
        @Override public void characters(char[] ch,int start,int length)throws SAXException{
            if(titleDepth>0){if(length>1024-title.length())throw new SAXException("title limit");title.append(ch,start,length);}
        }
        @Override public void endElement(String uri,String local,String q)throws SAXException{
            if(depth==titleDepth)titleDepth=0;
            if(depth==2&&"programme".equals(q)){
                if(id!=null&&title!=null&&!title.toString().trim().isEmpty()){
                    List<Programme> list=rows.computeIfAbsent(id,k->new ArrayList<>());
                    if(list.size()>=96||++count>MAX_ROWS)throw new SAXException("programme limit");
                    list.add(new Programme(start,end,title.toString().trim()));
                }
                id=null;title=null;
            }
            depth--;
        }
    }
}
