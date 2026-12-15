package org.kinolite.probe;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
public final class TorrentIdentityTest {
    private static int n;
    private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);n++;}
    private static String hash(String s){return TorrentIdentity.infoHash(s.getBytes(StandardCharsets.US_ASCII));}
    public static void main(String[] args)throws Exception{
        String info="d4:name4:test6:lengthi12ee";
        String a=hash("d8:announce1:a4:info"+info+"e"),b=hash("d8:announce1:b4:info"+info+"e");
        String expected=java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(info.getBytes(StandardCharsets.US_ASCII)));
        check(expected.equals(a),"exact info bytes");check(a.equals(b),"announce change");
        check(!a.equals(hash("d4:infod4:name4:test6:lengthi13eee")),"different payload");
        check(hash("d4:info"+info+"4:info"+info+"e")==null,"duplicate info");
        check(hash("d4:info1:xe")==null,"info must be dict");
        check(hash("d4:foo1:xe")==null,"missing info");
        check(hash("d4:info"+info+"eX")==null,"trailing bytes");
        check(hash("d4:infod1:xi-0eee")==null,"negative zero");
        check(hash("d4:infod1:x01:aee")==null,"noncanonical length");
        check(hash("d4:infod1:x99:aee")==null,"truncation");
        check(hash("d4:infod1:x"+"l".repeat(35)+"e".repeat(35)+"ee")==null,"depth cap");
        check(TorrentIdentity.infoHash(new byte[1024*1024+1])==null,"size limit");
        System.out.println("TorrentIdentityTest "+n+"/"+n+" PASS");
    }
}
