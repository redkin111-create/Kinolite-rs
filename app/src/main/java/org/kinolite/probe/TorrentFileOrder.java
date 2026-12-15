package org.kinolite.probe;

import java.util.*;
import java.util.regex.*;

/** Best-effort filename hints only; preserves the native file index. */
final class TorrentFileOrder {
    private static final Pattern[] EPISODES={
        Pattern.compile("(?i)(?<![a-z0-9])s([0-9]{1,2})e([0-9]{1,3})(?![a-z0-9])"),
        Pattern.compile("(?i)(?<![a-z0-9])([0-9]{1,2})x([0-9]{1,3})(?![a-z0-9])"),
        Pattern.compile("(?iu)(?<![\\p{L}\\p{N}])сезон\\s*([0-9]{1,2})[\\s/._-]+серия\\s*([0-9]{1,3})(?![\\p{L}\\p{N}])")
    };
    private static final Pattern RANGE=Pattern.compile("(?i)^\\s*[-–+]\\s*(?:e|s[0-9]{1,2}e)?[0-9]{1,3}(?![a-z0-9])");
    private TorrentFileOrder(){}
    static final class Entry {
        final int index;final String name;final long size;final int season,episode;
        Entry(int index,String name,long size){this.index=index;this.name=name;this.size=size;int[] e=episode(name);season=e[0];episode=e[1];}
    }
    private static int[] episode(String name){
        for(Pattern pattern:EPISODES){
            Matcher m=pattern.matcher(name);
            if(!m.find())continue;
            int s=Integer.parseInt(m.group(1)),e=Integer.parseInt(m.group(2)),end=m.end();
            if(e==0||RANGE.matcher(name.substring(end)).find()||m.find())break;
            return new int[]{s,e};
        }
        return new int[]{-1,-1};
    }
    static String episodeLabel(String name){int[] e=episode(name);return e[1]<0?"":"Сезон "+e[0]+", серия "+e[1];}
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
