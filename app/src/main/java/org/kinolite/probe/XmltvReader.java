package org.kinolite.probe;

import android.util.Xml;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.util.concurrent.TimeUnit;

/** Stream one selected channel from a local XMLTV document. No DOM or network. */
final class XmltvReader {
    private static final long LIMIT=16L*1024*1024;
    private static final int MAX_TOKENS=2_000_000;
    private XmltvReader() {}
    private static final class Limited extends FilterInputStream {
        long count;
        final long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(20);
        Limited(InputStream in) {super(in);}
        void check(int n)throws IOException {
            if(Thread.currentThread().isInterrupted()||System.nanoTime()-deadline>=0)
                throw new InterruptedIOException("cancelled");
            if(n>0 && (count+=n)>LIMIT) throw new IOException("size");
        }
        @Override public int read()throws IOException {
            check(0);int r=super.read();check(r<0?0:1);return r;
        }
        @Override public int read(byte[] b,int off,int len)throws IOException {
            check(0);int r=super.read(b,off,len);check(r);return r;
        }
    }
    static XmltvWindow scan(InputStream input,String channel,long now)throws IOException,XmlPullParserException {
        if(input==null||channel==null||channel.isEmpty()) throw new IOException("source");
        XmlPullParser parser=Xml.newPullParser();
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL,false);
        parser.setInput(new Limited(input),null);
        XmltvWindow result=new XmltvWindow(now);
        boolean root=false,matched=false,titleSeen=false;
        int programmeDepth=-1,titleDepth=-1,count=0;
        long start=0,end=0;
        StringBuilder title=new StringBuilder();
        for(int token=parser.getEventType(); token!=XmlPullParser.END_DOCUMENT; token=parser.nextToken()) {
            if(++count>MAX_TOKENS||parser.getDepth()>32||Thread.currentThread().isInterrupted()) throw new IOException("limit");
            if(token==XmlPullParser.DOCDECL) throw new IOException("doctype");
            if(token==XmlPullParser.START_TAG) {
                int depth=parser.getDepth();String name=parser.getName();
                if(depth==1) {
                    if(root||!"tv".equals(name)) throw new IOException("root");
                    root=true;
                } else if(depth==2&&"programme".equals(name)) {
                    matched=channel.equals(parser.getAttributeValue(null,"channel"));
                    programmeDepth=depth; titleDepth=-1;titleSeen=false;title.setLength(0);
                    if(matched) {
                        try {
                            start=XmltvWindow.epoch(parser.getAttributeValue(null,"start"));
                            end=XmltvWindow.epoch(parser.getAttributeValue(null,"stop"));
                            matched=end>now&&end>start;
                        } catch(RuntimeException e) {matched=false;}
                    }
                } else if(matched&&depth==programmeDepth+1&&"title".equals(name)&&!titleSeen) {
                    titleDepth=depth;titleSeen=true;
                }
            } else if(matched&&titleDepth>0&&(token==XmlPullParser.TEXT||token==XmlPullParser.CDSECT||token==XmlPullParser.ENTITY_REF)) {
                String value=parser.getText();
                if(value==null||value.length()>1024-title.length()) throw new IOException("title");
                title.append(value);
            } else if(token==XmlPullParser.END_TAG) {
                if(parser.getDepth()==titleDepth) titleDepth=-1;
                if(parser.getDepth()==programmeDepth) {
                    if(matched) result.add(title.toString(),start,end);
                    matched=false;programmeDepth=-1;
                }
            }
        }
        if(!root) throw new IOException("root");
        return result;
    }
}
