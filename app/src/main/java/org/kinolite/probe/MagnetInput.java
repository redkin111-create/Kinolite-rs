package org.kinolite.probe;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.*;
/** Offline validation for a future user-provided magnet entry point. No network. */
final class MagnetInput {
    static final int MAX_LENGTH=8192,MAX_TRACKERS=8;
    final String hash;final List<String> trackers;
    private MagnetInput(String hash,Collection<String> trackers){this.hash=hash;this.trackers=Collections.unmodifiableList(new ArrayList<>(trackers));}
    private static IllegalArgumentException bad(){return new IllegalArgumentException("invalid_magnet");}
    private static String decode(String raw){try{return URLDecoder.decode(raw,"UTF-8");}catch(java.io.UnsupportedEncodingException e){throw new AssertionError(e);}}
    private static String encode(String raw){try{return URLEncoder.encode(raw,"UTF-8");}catch(java.io.UnsupportedEncodingException e){throw new AssertionError(e);}}
    private static String hex(String s){
        if(s.matches("[0-9a-fA-F]{40}"))return s.toLowerCase(Locale.ROOT);
        if(!s.matches("[A-Za-z2-7]{32}"))throw bad();
        String alphabet="ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";StringBuilder out=new StringBuilder(40);int buffer=0,bits=0;
        for(char c:s.toUpperCase(Locale.ROOT).toCharArray()){
            buffer=(buffer<<5)|alphabet.indexOf(c);bits+=5;
            while(bits>=4){bits-=4;out.append(Character.forDigit((buffer>>>bits)&15,16));}
        }
        return out.toString();
    }
    static MagnetInput parse(String raw){
        if(raw==null||raw.length()>MAX_LENGTH||!raw.startsWith("magnet:?")||raw.indexOf('#')>=0||raw.chars().anyMatch(c->Character.isWhitespace(c)||Character.isISOControl(c)))throw bad();
        String hash=null;Set<String> trackers=new LinkedHashSet<>();int count=0;
        for(String field:raw.substring(8).split("&",-1)){
            if(++count>32)throw bad();int at=field.indexOf('=');if(at<=0)throw bad();
            String key=decode(field.substring(0,at)),value=decode(field.substring(at+1));
            if(value.chars().anyMatch(Character::isISOControl))throw bad();
            switch(key){
                case "xt":if(hash!=null||!value.startsWith("urn:btih:"))throw bad();hash=hex(value.substring(9));break;
                case "tr":
                    if(value.length()>1024||value.chars().anyMatch(Character::isWhitespace))throw bad();URI u=URI.create(value);
                    if(!Arrays.asList("https","udp").contains(u.getScheme())||u.getHost()==null||u.getRawUserInfo()!=null||u.getRawFragment()!=null||u.getPort()==0||u.getPort()>65535||("udp".equals(u.getScheme())&&u.getPort()<1))throw bad();
                    trackers.add(value);if(trackers.size()>MAX_TRACKERS)throw bad();break;
                case "dn":if(value.length()>512)throw bad();break;
                default:throw bad();
            }
        }
        if(hash==null||trackers.isEmpty())throw bad();
        MagnetInput result=new MagnetInput(hash,trackers);if(result.uri().length()>MAX_LENGTH)throw bad();return result;
    }
    String uri(){StringBuilder out=new StringBuilder("magnet:?xt=urn:btih:").append(hash);for(String tr:trackers)out.append("&tr=").append(encode(tr));return out.toString();}
}
