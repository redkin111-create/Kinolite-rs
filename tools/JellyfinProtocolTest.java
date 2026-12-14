package org.kinolite.probe;
import java.io.IOException;
public final class JellyfinProtocolTest {
    private static int n;
    private static final String ID="0123456789abcdef0123456789abcdef";
    interface Checked{void run()throws Exception;}
    static void check(boolean ok){if(!ok)throw new AssertionError("check "+n);n++;}
    static void reject(Checked c)throws Exception{try{c.run();throw new AssertionError("accepted invalid input");}catch(IOException expected){n++;}}
    public static void main(String[] args)throws Exception{
        JellyfinProtocol api=new JellyfinProtocol("https://example.org:8443/jellyfin/","device-1");
        check(api.login().toString().equals("https://example.org:8443/jellyfin/Users/AuthenticateByName"));
        check(api.authorization(null).contains("DeviceId=\"device-1\""));
        check(api.authorization("token-1").endsWith("Token=\"token-1\""));
        check(api.catalog(ID,"Movie","Кино & TV",48).toString().contains("SearchTerm=%D0%9A%D0%B8%D0%BD%D0%BE+%26+TV"));
        check(api.catalog(ID,"Series","",0).toString().contains("IncludeItemTypes=Series"));
        check(api.episodes(ID,ID,0).getPath().equals("/jellyfin/Shows/"+ID+"/Episodes"));
        check(api.logout().getPath().equals("/jellyfin/Sessions/Logout"));
        check(JellyfinProtocol.id(ID.toUpperCase()).equals(ID));
        check(JellyfinProtocol.nextPage(0,48,100)==48);
        check(JellyfinProtocol.nextPage(48,2,50)==-1);
        check(JellyfinProtocol.nextPage(48,0,100)==-1);
        for(String url:new String[]{"http://example.org","https://x/a?b=1","https://x/a/../b","https://x/%2e%2e","https://u:p@x","https://x/#frag","https://x/a//b"})reject(()->new JellyfinProtocol(url,"device-1"));
        reject(()->new JellyfinProtocol("https://x","x\r\nAuthorization: evil"));
        reject(()->api.authorization("bad\"token"));
        reject(()->api.authorization(""));
        reject(()->api.catalog("../bad","Movie","",0));
        reject(()->api.catalog(ID,"Audio","",0));
        reject(()->api.catalog(ID,"Movie","x\n",0));
        reject(()->api.catalog(ID,"Movie","x".repeat(129),0));
        reject(()->api.catalog(ID,"Movie","",-1));
        reject(()->api.episodes(ID,"https://evil.org",0));
        reject(()->JellyfinProtocol.nextPage(0,49,100));
        reject(()->JellyfinProtocol.nextPage(0,1,-1));
        System.out.println("JellyfinProtocol: "+n+" checks PASS");
    }
}
