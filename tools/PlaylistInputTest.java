package org.kinolite.probe;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Arrays;

public final class PlaylistInputTest {
    private static int checks;
    private static void check(boolean yes) { if(!yes) throw new AssertionError("check "+checks); checks++; }
    public static void main(String[] args) throws Exception {
        check(PlaylistInput.sourceUri("https://example.invalid/list.m3u?k=abc%2Fdef").getRawQuery().equals("k=abc%2Fdef"));
        for(String url:new String[]{"http://example.invalid/x","file:///tmp/x","https://u:p@example.invalid/x",
            "https://example.invalid/x#f","https://example.invalid/a b","https://example.invalid:99999/x",
            "https://example.invalid/x|header","https://example.invalid\\x","https:///x"}) {
            boolean rejected=false; try { PlaylistInput.sourceUri(url); } catch(IllegalArgumentException e) { rejected=true; }
            check(rejected);
        }
        byte[] exact=new byte[PlaylistInput.MAX_BYTES]; Arrays.fill(exact,(byte)7);
        check(Arrays.equals(exact,PlaylistInput.read(new ByteArrayInputStream(exact),exact.length,0)));
        boolean tooLarge=false; try { PlaylistInput.read(new ByteArrayInputStream(exact),exact.length-1,0); }
        catch(PlaylistInput.TooLarge e) { tooLarge=true; } check(tooLarge);
        boolean timeout=false; try { PlaylistInput.read(new ByteArrayInputStream(exact),exact.length,System.nanoTime()-1); }
        catch(IOException e) { timeout=true; } check(timeout);
        System.out.println("PlaylistInput: "+checks+" checks PASS");
    }
}
