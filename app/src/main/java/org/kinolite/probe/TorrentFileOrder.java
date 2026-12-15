package org.kinolite.probe;

import java.util.*;

/** Best-effort filename hints only; preserves the native file index. */
final class TorrentFileOrder {
    private TorrentFileOrder(){}
    static final class Entry {
        final int index;final String name;final long size;final int season,episode;final EpisodeLayout.Hint hint;
        Entry(int index,String name,long size){this.index=index;this.name=name;this.size=size;hint=EpisodeLayout.parse(name);season=hint.season;episode=hint.episode;}
    }
    static String episodeLabel(String name){EpisodeLayout.Hint e=EpisodeLayout.parse(name);return e.episode<0?"":"Сезон "+e.season+", серия "+e.episode;}
    static List<Entry> sorted(List<Entry> entries){
        List<Entry> result=new ArrayList<>(entries);
        result.sort((a,b)->{
            boolean ak=a.episode>0,bk=b.episode>0;
            if(ak!=bk)return ak?-1:1;
            if(ak){int c=Integer.compare(a.season,b.season);if(c!=0)return c;c=Integer.compare(a.episode,b.episode);if(c!=0)return c;}
            int c=natural(a.name.toLowerCase(Locale.ROOT),b.name.toLowerCase(Locale.ROOT));
            return c!=0?c:Integer.compare(a.index,b.index);
        });
        return result;
    }
    private static boolean digit(char c){return c>='0'&&c<='9';}
    private static int natural(String a,String b){
        int i=0,j=0;
        while(i<a.length()&&j<b.length()){
            char x=a.charAt(i),y=b.charAt(j);
            if(digit(x)&&digit(y)){
                int p=i,q=j;while(p<a.length()&&digit(a.charAt(p)))p++;while(q<b.length()&&digit(b.charAt(q)))q++;
                int u=i,v=j;while(u<p&&a.charAt(u)=='0')u++;while(v<q&&b.charAt(v)=='0')v++;
                int c=Integer.compare(p-u,q-v);if(c!=0)return c;
                while(u<p){c=Character.compare(a.charAt(u++),b.charAt(v++));if(c!=0)return c;}
                i=p;j=q;
            }else{int c=Character.compare(x,y);if(c!=0)return c;i++;j++;}
        }
        return Integer.compare(a.length()-i,b.length()-j);
    }
}
