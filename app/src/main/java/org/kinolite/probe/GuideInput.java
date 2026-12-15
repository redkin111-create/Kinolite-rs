package org.kinolite.probe;
import java.io.*;
import java.util.zip.GZIPInputStream;
/** Stream a bounded raw or gzip guide. No DOM, full-body buffer or network here. */
final class GuideInput {
    static final int LIMIT=16*1024*1024;
    private GuideInput(){}
    private static void check(long deadline)throws InterruptedIOException{
        if(Thread.currentThread().isInterrupted()||(deadline!=0&&System.nanoTime()-deadline>=0))throw new InterruptedIOException("cancelled");
    }
    private static final class Limited extends FilterInputStream {
        final long cap,deadline;long count;
        Limited(InputStream in,long cap,long deadline){super(in);this.cap=cap;this.deadline=deadline;}
        private void account(int n)throws IOException{check(deadline);if(n>0&&(count+=n)>cap)throw new IOException("guide_size");}
        @Override public int read()throws IOException{check(deadline);int r=super.read();account(r<0?0:1);return r;}
        @Override public int read(byte[] b,int off,int len)throws IOException{check(deadline);int n=super.read(b,off,len);account(n);return n;}
    }
    static void copy(InputStream input,OutputStream output,int cap,long deadline)throws IOException{
        if(input==null||output==null||cap<=0||cap>LIMIT)throw new IOException("guide_input");
        PushbackInputStream raw=new PushbackInputStream(new Limited(input,cap,deadline),2);
        int a=raw.read(),b=raw.read();if(b!=-1)raw.unread(b);if(a!=-1)raw.unread(a);
        if(a==-1)throw new IOException("empty_guide");
        try(InputStream body=a==31&&b==139?new GZIPInputStream(raw,8192):raw){
            byte[] buf=new byte[8192];long count=0;
            for(;;){check(deadline);int n=body.read(buf);if(n<0)break;if(n==0|| (count+=n)>cap)throw new IOException("guide_size");output.write(buf,0,n);}
            if(count==0)throw new IOException("empty_guide");
        }
    }
}
