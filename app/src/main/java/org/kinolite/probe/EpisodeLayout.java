package org.kinolite.probe;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.*;

/** Explicit filename hints, not verified episode metadata. */
final class EpisodeLayout {
    private static final Pattern[] PATTERNS={
        Pattern.compile("(?i)(?<![a-z0-9])s([0-9]{1,2})e([0-9]{1,3})(?![a-z0-9])"),
        Pattern.compile("(?i)(?<![a-z0-9])([0-9]{1,2})x([0-9]{1,3})(?![a-z0-9])"),
        Pattern.compile("(?iu)(?<![\\p{L}\\p{N}])сезон\\s*([0-9]{1,2})[\\s/._-]+серия\\s*([0-9]{1,3})(?![\\p{L}\\p{N}])")
    };
    private static final Pattern RANGE=Pattern.compile("(?i)^\\s*[-–+]\\s*(?:e|s[0-9]{1,2}e)?[0-9]{1,3}(?![a-z0-9])");
    static final class Hint {
        final int season,episode;final String family;
        Hint(int season,int episode,String family){this.season=season;this.episode=episode;this.family=family;}
    }
    private static final Hint UNKNOWN=new Hint(-1,-1,"");
    private EpisodeLayout(){}
    static Hint parse(String name){
        if(name==null||name.length()>1024)return UNKNOWN;
        Hint result=null;
        for(Pattern pattern:PATTERNS){
            Matcher m=pattern.matcher(name);
            while(m.find()){
                int s=Integer.parseInt(m.group(1)),e=Integer.parseInt(m.group(2));
                if(result!=null||e==0||RANGE.matcher(name.substring(m.end())).find())return UNKNOWN;
                String prefix=Normalizer.normalize(name.substring(0,m.start()),Normalizer.Form.NFKC).toLowerCase(Locale.ROOT)
                    .replaceAll("[^\\p{L}\\p{N}/\\\\]+"," ").trim().replace('\\','/').replaceAll("[ /]+$","");
                result=new Hint(s,e,prefix);
            }
        }
        return result==null?UNKNOWN:result;
    }
    static boolean sameFamily(Hint a,Hint b){return a.episode>0&&b.episode>0&&a.season==b.season&&!a.family.isEmpty()&&a.family.equals(b.family);}
    static Map<Integer,List<Integer>> groups(List<Integer> seasons){
        Map<Integer,List<Integer>> result=new TreeMap<>();
        for(int i=0;i<seasons.size();i++){int season=seasons.get(i);if(season>=0)result.computeIfAbsent(season,k->new ArrayList<>()).add(i);}
        List<Integer> unknown=new ArrayList<>();for(int i=0;i<seasons.size();i++)if(seasons.get(i)<0)unknown.add(i);
        Map<Integer,List<Integer>> ordered=new LinkedHashMap<>(result);if(!unknown.isEmpty())ordered.put(-1,unknown);return ordered;
    }
}
