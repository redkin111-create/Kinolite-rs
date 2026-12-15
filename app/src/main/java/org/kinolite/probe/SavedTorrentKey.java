package org.kinolite.probe;
import java.nio.charset.StandardCharsets;
import java.util.*;
/** Bounded identifiers for user-linked, encrypted descriptors. No URL or file name in the key. */
final class SavedTorrentKey {
    static final int LIMIT=24;
    private SavedTorrentKey(){}
    static String slot(String work){
        if(work==null||work.isEmpty()||work.length()>1024||work.chars().anyMatch(Character::isISOControl))return null;
        return TorrentResume.identity(work.getBytes(StandardCharsets.UTF_8));
    }
    static String label(String raw){
        if(raw==null)return "Мой источник";
        String s=raw.replaceAll("[\\p{Cntrl}\\p{Cf}]"," ").trim().replaceAll(" +"," ");
        if(s.length()>256)s=s.substring(0,256);
        if(!s.isEmpty()&&Character.isHighSurrogate(s.charAt(s.length()-1)))s=s.substring(0,s.length()-1);
        return s.isEmpty()?"Мой источник":s;
    }
    static boolean valid(String slot){return slot!=null&&slot.matches("[0-9a-f]{64}");}
    static Set<String> slots(String[] names){
        Set<String> result=new HashSet<>();if(names==null)return result;
        for(String name:names)if(name.matches("[0-9a-f]{64}\\.bin(?:\\.bak|\\.new)?"))result.add(name.substring(0,64));
        return result;
    }
    static boolean canSave(Set<String> existing,String slot){return valid(slot)&&(existing.contains(slot)||existing.size()<LIMIT);}
}
