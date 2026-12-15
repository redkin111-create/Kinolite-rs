package org.kinolite.probe;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
public final class DescriptorHttpTest {
    private static int n;
    private static final byte[] GOOD="d4:infod4:name4:test6:lengthi12eee".getBytes(StandardCharsets.US_ASCII);
    private static void check(boolean ok){if(!ok)throw new AssertionError("check "+n);n++;}
    private static byte[] read(int code,long length,byte[] body,long deadline)throws IOException{return DescriptorHttp.readResponse(code,length,new ByteArrayInputStream(body),deadline);}
    private static void reject(int code,long length,byte[] body,long deadline)throws Exception{try{read(code,length,body,deadline);throw new AssertionError("accepted invalid response");}catch(IOException expected){n++;}}
    public static void main(String[] args)throws Exception{
        check(Arrays.equals(GOOD,read(200,GOOD.length,GOOD,0)));
        check(Arrays.equals(GOOD,read(200,-1,GOOD,0)));
        reject(302,GOOD.length,GOOD,0);reject(401,GOOD.length,GOOD,0);
        reject(200,PlaylistInput.MAX_BYTES+1L,GOOD,0);
        reject(200,-1,new byte[PlaylistInput.MAX_BYTES+1],0);
        reject(200,GOOD.length+1,GOOD,0);
        reject(200,0,new byte[0],0);
        reject(200,-1,"<html>login</html>".getBytes(StandardCharsets.US_ASCII),0);
        reject(200,-1,GOOD,System.nanoTime()-1);
        Thread.currentThread().interrupt();try{reject(200,-1,GOOD,0);}finally{Thread.interrupted();}
        System.out.println("DescriptorHttpTest "+n+"/"+n+" PASS");
    }
}
