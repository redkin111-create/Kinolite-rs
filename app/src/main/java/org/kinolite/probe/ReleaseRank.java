package org.kinolite.probe;
import java.util.*;
import java.util.regex.*;

/** Preference ranking for listing metadata; never an availability or rights decision. */
final class ReleaseRank {
    private static final Pattern AUDIO=Pattern.compile("(?iu)(?<![\\p{L}\\p{N}])(?:audio|аудио|озвучка|звук)\\s*[:=]\\s*([^|;\\[\\]\\r\\n]{1,80})");
    private static final Pattern RUS=Pattern.compile("(?iu)(?<![\\p{L}\\p{N}])(?:rus|ru|russian|русский|русская|русское|рус)(?![\\p{L}\\p{N}])");
    private static final Pattern ENG=Pattern.compile("(?iu)(?<![\\p{L}\\p{N}])(?:eng|en|english|английский|английская|англ)(?![\\p{L}\\p{N}])");
    static final int ANY=0,RU=1,EN=2;
    private ReleaseRank(){}
    static int language(String raw){
        if(raw==null||raw.length()>1024)return 0;int bits=0;Matcher m=AUDIO.matcher(raw);
        while(m.find()){String field=m.group(1);if(RUS.matcher(field).find())bits|=RU;if(ENG.matcher(field).find())bits|=EN;}
        return bits;
    }
    static String label(int bits){return bits==3?"RU + EN":bits==RU?"RU":bits==EN?"EN":"";}
    static int audioPreference(int raw){return raw==RU||raw==EN?raw:ANY;}
    static int qualityPreference(int raw){return raw==480||raw==576||raw==720||raw==1080||raw==2160?raw:0;}
    static int compare(int audioA,int heightA,int seedsA,int audioB,int heightB,int seedsB,int preferredAudio,int cap){
        int c=Integer.compare(audioTier(audioA,preferredAudio),audioTier(audioB,preferredAudio));if(c!=0)return c;
        c=Integer.compare(qualityTier(heightA,cap),qualityTier(heightB,cap));if(c!=0)return c;
        if(cap>0&&heightA>0&&heightB>0){c=Integer.compare(Math.abs(heightA-cap),Math.abs(heightB-cap));if(c!=0)return c;}
        return Integer.compare(seedsB,seedsA);
    }
    private static int audioTier(int bits,int preference){return preference==0||(bits&preference)!=0?0:bits==0?1:2;}
    private static int qualityTier(int height,int cap){return cap==0||height==cap?0:height>0&&height<cap?1:height==0?2:3;}
}
