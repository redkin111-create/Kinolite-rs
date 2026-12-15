package org.kinolite.probe;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.text.Normalizer;
import java.util.*;
/** Persist channel identity, not ephemeral native playlist revision/row IDs. */
final class ChannelPins {
    static final int LIMIT=128;
    private ChannelPins(){}
    static boolean valid(String key){return key!=null&&key.matches("[0-9a-f]{64}");}
    private static String normalize(String s){return Normalizer.normalize(s,Normalizer.Form.NFKC).trim().replaceAll("\\s+"," ").toLowerCase(Locale.ROOT);}
    static String key(ChannelNavigation.Row row){
        if(row==null||row.title()==null||row.group()==null||row.title().length()>1024||row.group().length()>256)return null;
        String title=normalize(row.title()),group=normalize(row.group());if(title.isEmpty()||title.indexOf(0)>=0||group.indexOf(0)>=0)return null;
        try{byte[] hash=MessageDigest.getInstance("SHA-256").digest((title+'\0'+group).getBytes(StandardCharsets.UTF_8));StringBuilder out=new StringBuilder(64);for(byte b:hash){out.append(Character.forDigit((b&255)>>>4,16));out.append(Character.forDigit(b&15,16));}return out.toString();}
        catch(NoSuchAlgorithmException e){throw new IllegalStateException(e);}
    }
    static Map<String,String> unique(List<? extends ChannelNavigation.Row> rows){
        Map<String,String> keys=new HashMap<>();Set<String> seen=new HashSet<>(),ambiguous=new HashSet<>();
        for(ChannelNavigation.Row row:rows){String key=key(row);if(key==null)continue;if(!seen.add(key))ambiguous.add(key);keys.put(row.id(),key);}
        keys.values().removeIf(ambiguous::contains);return keys;
    }
    static Set<String> sanitize(Collection<String> raw){Set<String> result=new LinkedHashSet<>();for(String key:raw){if(valid(key))result.add(key);if(result.size()>=LIMIT)break;}return result;}
    static Set<String> ids(Map<String,String> keys,Set<String> pinned){Set<String> result=new HashSet<>();for(Map.Entry<String,String> e:keys.entrySet())if(pinned.contains(e.getValue()))result.add(e.getKey());return result;}
    static String resolve(Map<String,String> keys,String key){if(!valid(key))return null;for(Map.Entry<String,String> e:keys.entrySet())if(key.equals(e.getValue()))return e.getKey();return null;}
}
