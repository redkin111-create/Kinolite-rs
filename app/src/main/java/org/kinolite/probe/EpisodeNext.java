package org.kinolite.probe;
import java.util.*;
/** Only unambiguous consecutive episode hints; never jump across seasons or gaps. */
final class EpisodeNext {
    private EpisodeNext(){}
    static int choose(List<TorrentFileOrder.Entry> files,int current){
        TorrentFileOrder.Entry selected=null;
        for(TorrentFileOrder.Entry e:files)if(e.index==current){if(selected!=null)return -1;selected=e;}
        if(selected==null||selected.season<0||selected.episode<1)return -1;
        int next=-1, same=0;
        for(TorrentFileOrder.Entry e:files){
            if(!EpisodeLayout.sameFamily(selected.hint,e.hint))continue;
            if(e.episode==selected.episode)same++;
            if(e.episode==selected.episode+1){if(next>=0)return -1;next=e.index;}
        }
        return same==1?next:-1;
    }
}
