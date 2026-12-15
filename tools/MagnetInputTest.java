package org.kinolite.probe;
public final class MagnetInputTest {
    private static int n;
    private static void check(boolean ok,String label){if(!ok)throw new AssertionError(label);n++;}
    private static final String HEX="0123456789ABCDEF0123456789ABCDEF01234567";
    private static void reject(String text){try{MagnetInput.parse(text);throw new AssertionError("accepted invalid magnet");}catch(IllegalArgumentException expected){n++;}}
    public static void main(String[] args){
        MagnetInput a=MagnetInput.parse("magnet:?xt=urn:btih:"+HEX+"&tr=https%3A%2F%2Ftracker.example%2Fannounce&dn=Film");
        check(a.hash.equals(HEX.toLowerCase(java.util.Locale.ROOT)),"hex normalization");
        check(a.trackers.size()==1&&a.trackers.get(0).equals("https://tracker.example/announce"),"tracker decode");
        check(a.uri().startsWith("magnet:?xt=urn:btih:"+a.hash)&&!a.uri().contains("Film"),"no display name in canonical request");
        MagnetInput b=MagnetInput.parse("magnet:?xt=urn:btih:AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA&tr=udp%3A%2F%2Ftracker.example%3A6969%2Fannounce");
        check(b.hash.equals("0".repeat(40)),"base32 normalization");
        check(MagnetInput.parse(a.uri()).hash.equals(a.hash),"roundtrip");
        check(MagnetInput.parse(a.uri()+"&tr=https%3A%2F%2Ftracker.example%2Fannounce").trackers.size()==1,"dedup");
        reject("https://example.com/file.torrent");reject("magnet:?xt=urn:btih:abc&tr=https%3A%2F%2Ftracker.example");
        reject("magnet:?xt=urn:btih:"+HEX);reject(a.uri()+"&xt=urn:btih:"+HEX);
        reject("magnet:?xt=urn:btih:"+HEX+"&tr=file%3A%2F%2F%2Ftmp%2Fx");
        reject("magnet:?xt=urn:btih:"+HEX+"&tr=https%3A%2F%2Fu%3Ap%40tracker.example%2Fannounce");
        reject(a.uri()+"&xs=https%3A%2F%2Fexample.com%2Ffile.torrent");reject(a.uri()+"#fragment");
        reject(a.uri()+"&dn=%0A");reject(a.uri()+"&dn="+"x".repeat(9000));
        System.out.println("MagnetInputTest "+n+"/"+n+" PASS");
    }
}
