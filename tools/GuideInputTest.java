package org.kinolite.probe;
import java.io.*;
import java.util.Arrays;
import java.util.zip.GZIPOutputStream;
public final class GuideInputTest {
    private static int n;
    private static void check(boolean ok,String label){if(!ok)throw new AssertionError(label);n++;}
    private static byte[] gzip(byte[] b)throws IOException{ByteArrayOutputStream o=new ByteArrayOutputStream();try(GZIPOutputStream z=new GZIPOutputStream(o)){z.write(b);}return o.toByteArray();}
    private static byte[] copy(byte[] b,int cap)throws IOException{ByteArrayOutputStream o=new ByteArrayOutputStream();GuideInput.copy(new ByteArrayInputStream(b),o,cap,0);return o.toByteArray();}
    private static void fails(byte[] b,int cap,String label)throws Exception{try{copy(b,cap);throw new AssertionError(label);}catch(IOException expected){n++;}}
    public static void main(String[] args)throws Exception{
        byte[] xml="<tv><channel id='x'/></tv>".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        check(Arrays.equals(copy(xml,xml.length),xml),"plain XML exact limit");
        check(Arrays.equals(copy(gzip(xml),256),xml),"gzip detected by magic");
        fails(xml,xml.length-1,"raw limit");
        fails(gzip(new byte[4096]),128,"decompressed limit");
        fails(new byte[]{31,(byte)139,0,0},128,"malformed gzip");
        fails(new byte[0],128,"empty body");
        try{GuideInput.copy(new ByteArrayInputStream(xml),new ByteArrayOutputStream(),100,System.nanoTime()-1);throw new AssertionError("deadline");}catch(InterruptedIOException expected){n++;}
        Thread.currentThread().interrupt();try{copy(xml,128);throw new AssertionError("interrupt");}catch(InterruptedIOException expected){n++;}finally{Thread.interrupted();}
        System.out.println("GuideInputTest "+n+"/"+n+" PASS");
    }
}
