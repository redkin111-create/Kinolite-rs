package org.kinolite.probe;

import java.io.*;
import java.net.URI;
import java.net.URLEncoder;
import java.util.Locale;

/** Fixed Jellyfin endpoint builder. Never accepts arbitrary remote URLs or tokens in query strings. */
final class JellyfinProtocol {
    static final int PAGE=48, MAX_OFFSET=1000000;
    private final String base, device;
    JellyfinProtocol(String server,String deviceId)throws IOException {
        URI u=SourcePolicy.https(server);
        String path=u.getRawPath();
        if(u.getRawQuery()!=null||path==null||!path.matches("(?:/[A-Za-z0-9._~-]+)*/?")||
            !u.normalize().getRawPath().equals(path)||path.endsWith("/.")||path.endsWith("/.."))throw new IOException("invalid server base");
        base=u.toASCIIString().replaceAll("/+$","");
        device=opaque(deviceId,128);
    }
    private static String opaque(String value,int max)throws IOException {
        if(value==null||value.length()>max||!value.matches("[A-Za-z0-9._~-]+"))throw new IOException("invalid identifier");
        return value;
    }
    static String id(String value)throws IOException {
        if(value==null||!value.matches("(?i)([0-9a-f]{32}|[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})"))throw new IOException("invalid item id");
        return value.toLowerCase(Locale.ROOT);
    }
    private static String encode(String v)throws IOException{return URLEncoder.encode(v,"UTF-8");}
    private static int offset(int n)throws IOException{if(n<0||n>MAX_OFFSET)throw new IOException("invalid page");return n;}
    URI login()throws IOException{return SourcePolicy.https(base+"/Users/AuthenticateByName");}
    String authorization(String token)throws IOException {
        String header="MediaBrowser Client=\"KinoLite RS\", Device=\"Android\", DeviceId=\""+device+"\", Version=\"0.7.0-dev\"";
        return token==null?header:header+", Token=\""+opaque(token,512)+"\"";
    }
    URI catalog(String user,String type,String search,int start)throws IOException {
        if(!"Movie".equals(type)&&!"Series".equals(type))throw new IOException("invalid media type");
        if(search==null||search.length()>128||search.chars().anyMatch(Character::isISOControl))throw new IOException("invalid search");
        return SourcePolicy.https(base+"/Items?UserId="+id(user)+"&IncludeItemTypes="+type+
            "&Recursive=true&EnableImages=false&EnableUserData=true&EnableTotalRecordCount=true&SortBy=SortName&SortOrder=Ascending&Limit="+PAGE+
            "&StartIndex="+offset(start)+(search.isEmpty()?"":"&SearchTerm="+encode(search)));
    }
    URI episodes(String user,String series,int start)throws IOException {
        return SourcePolicy.https(base+"/Shows/"+id(series)+"/Episodes?UserId="+id(user)+
            "&EnableImages=false&EnableUserData=true&Limit="+PAGE+"&StartIndex="+offset(start));
    }
    URI logout()throws IOException{return SourcePolicy.https(base+"/Sessions/Logout");}
    static int nextPage(int start,int count,int total)throws IOException {
        offset(start);
        if(count<0||count>PAGE||total<0)throw new IOException("invalid page response");
        int next=start+count;
        return count>0&&next<total&&next<=MAX_OFFSET?next:-1;
    }
}
