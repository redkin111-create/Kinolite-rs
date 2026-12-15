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
    static boolean valid(String slot){return slot!=null&&slot.matches("[0-9a-f]{64}");}
    static Set<String> slots(String[] names){
        Set<String> result=new HashSet<>();if(names==null)return result;
        for(String name:names)if(name.matches("[0-9a-f]{64}\\.bin(?:\\.bak|\\.new)?"))result.add(name.substring(0,64));
        return result;
    }
    static boolean canSave(Set<String> existing,String slot){return valid(slot)&&(existing.contains(slot)||existing.size()<LIMIT);}
}
