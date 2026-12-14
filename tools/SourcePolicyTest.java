package org.kinolite.probe;
import java.io.*;
import java.util.Arrays;
public final class SourcePolicyTest {
    private static int count;
    private interface Checked {void run()throws Exception;}
    private static void fail(Checked action)throws Exception {
        try{action.run();throw new AssertionError("accepted invalid input");}catch(IOException expected){count++;}
    }
    private static void check(boolean value){if(!value)throw new AssertionError("check failed");count++;}
    public static void main(String[] args)throws Exception {
        check(SourcePolicy.https("https://example.org/a.m3u8?q=1").getHost().equals("example.org"));
        check(SourcePolicy.https("https://example.org:8443/list").getPort()==8443);
        for(String url:new String[]{"http://example.org/a","file:///a","https://user:pass@example.org/a","https://example.org/a#fragment","https:///a","https://example.org:99999/a","https://example.org:0/a","https://example.org/a b","https://example.org/a|b"})fail(()->SourcePolicy.https(url));
        byte[] exact=new byte[SourcePolicy.LIMIT];Arrays.fill(exact,(byte)42);
        check(Arrays.equals(exact,SourcePolicy.read(new ByteArrayInputStream(exact),SourcePolicy.deadline())));
        fail(()->SourcePolicy.read(new ByteArrayInputStream(new byte[SourcePolicy.LIMIT+1]),SourcePolicy.deadline()));
        fail(()->SourcePolicy.read(new ByteArrayInputStream(new byte[1]),System.nanoTime()-1));
        fail(()->SourcePolicy.read(null,SourcePolicy.deadline()));
        check(SourcePolicy.read(new ByteArrayInputStream(new byte[4]),SourcePolicy.deadline(),4).length==4);
        fail(()->SourcePolicy.read(new ByteArrayInputStream(new byte[5]),SourcePolicy.deadline(),4));
        Thread.currentThread().interrupt();
        try{fail(()->SourcePolicy.read(new ByteArrayInputStream(new byte[1]),SourcePolicy.deadline()));}finally{Thread.interrupted();}
        System.out.println("SourcePolicy: "+count+" checks PASS");
    }
}
