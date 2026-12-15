package org.kinolite.probe;
import java.nio.charset.StandardCharsets;
import java.util.*;
/** Open Archive items only. No descriptor, tracker URL, credentials or automatic playback. */
final class ArchiveRecent {
    static final int LIMIT=40,MAX_TITLE=256,MAX_SNAPSHOT=96000;
    static final class Entry {
        final String id,digest,title;final int index;final long position,updated;
        Entry(String id,String digest,int index,String title,long position,long updated){this.id=id;this.digest=digest;this.index=index;this.title=title;this.position=position;this.updated=updated;}
        boolean matches(String id,String digest,int index){return this.id.equals(id)&&this.digest.equals(digest)&&this.index==index;}
    }
    private final Map<String,Entry> items=new LinkedHashMap<>();
    private static boolean valid(String id,String digest,int index){return id!=null&&id.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,127}")&&digest!=null&&digest.matches("[0-9a-f]{64}")&&index>=0&&index<128;}
    private static String key(String id,String digest,int index){return id+":"+digest+":"+index;}
    void save(String id,String digest,int index,String title,long position,long updated){
        if(!valid(id,digest,index)||updated<=0)return;
        String k=key(id,digest,index);Entry prior=items.get(k);if(prior!=null&&prior.updated>updated)return;
        if(position<=0){items.remove(k);return;}
        if(title==null||title.trim().isEmpty())title=id;
        if(title.length()>MAX_TITLE)title=title.substring(0,MAX_TITLE);
        items.put(k,new Entry(id,digest,index,title,position,updated));
        List<Entry> all=entries();for(int i=LIMIT;i<all.size();i++){Entry e=all.get(i);items.remove(key(e.id,e.digest,e.index));}
    }
    List<Entry> entries(){List<Entry> all=new ArrayList<>(items.values());all.sort(Comparator.comparingLong((Entry e)->e.updated).reversed().thenComparing(e->key(e.id,e.digest,e.index)));return all;}
    void clear(){items.clear();}
    String encode(){StringBuilder s=new StringBuilder();for(Entry e:entries())s.append(e.id).append('\t').append(e.digest).append('\t').append(e.index).append('\t').append(e.position).append('\t').append(e.updated).append('\t').append(Base64.getUrlEncoder().withoutPadding().encodeToString(e.title.getBytes(StandardCharsets.UTF_8))).append('\n');return s.toString();}
    static ArchiveRecent decode(String raw){
        ArchiveRecent h=new ArchiveRecent();if(raw==null||raw.length()>MAX_SNAPSHOT)return h;
        for(String line:raw.split("\n"))try{
            String[] p=line.split("\t",-1);if(p.length!=6||p[5].length()>1400)continue;
            long pos=Long.parseLong(p[3]);if(pos<=0)continue;
            h.save(p[0],p[1],Integer.parseInt(p[2]),new String(Base64.getUrlDecoder().decode(p[5]),StandardCharsets.UTF_8),pos,Long.parseLong(p[4]));
        }catch(IllegalArgumentException ignored){}
        return h;
    }
}
