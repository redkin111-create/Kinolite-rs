package org.kinolite.probe;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.*;

/** Pure catalogue logic. A source listing is not evidence of playback rights or availability. */
final class TrackerLibrary {
    private static final Pattern YEAR=Pattern.compile("[\\[(]((?:19|20)\\d{2})[\\])]");
    private static final Pattern SERIES=Pattern.compile("(?iu)\\s*(?:\\(|\\[)?(?:сезон|season|S\\d{1,2}E\\d{1,3}|серии?\\s*\\d|эпизод\\s*\\d).*");
    private TrackerLibrary(){}
    static final class Release {
        final String source,id,raw,title,year; final int seeds; final boolean series;
        Release(String source,String id,String raw,int seeds,boolean series){
            this.source=source;this.id=id;this.raw=raw;this.seeds=seeds;this.series=series;
            Matcher m=YEAR.matcher(raw);
            year=m.find()?m.group(1):"";
            String name=year.isEmpty()?raw:raw.substring(0,m.start());
            if(series){
                name=name.replaceAll("(?iu)\\s*\\[(?:S\\d{1,2}[^\\]]*|\\d{1,3}(?:x\\d{1,3}|[-–]\\d{1,3}|\\s+из\\s+\\d{1,3})[^\\]]*)\\]\\s*"," ");
                name=SERIES.matcher(name).replaceFirst("");
            }
            int slash=name.indexOf(" / ");if(slash>0)name=name.substring(0,slash);
            name=name.replaceFirst("^[\\s\\[]+","").replaceFirst("[\\s:;,\\-\\[(]+$","").trim();
            title=name.isEmpty()?raw:name;
        }
        String key(){
            // Never merge uncertain film years. Series with no year remain source-specific.
            if(year.isEmpty()||"Internet Archive".equals(source))return source+":"+id;
            return (series?"s:":"m:")+normalize(title)+":"+year;
        }
    }
    static String normalize(String s){return Normalizer.normalize(s,Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).replace('ё','е').replaceAll("[^\\p{L}\\p{N}]+"," ").trim();}
    static final class Work {
        final Release first;final List<Release> releases=new ArrayList<>();
        Work(Release r){first=r;}
        int seedCount(){int best=-1;for(Release r:releases)best=Math.max(best,r.seeds);return best;}
        String sources(){Set<String> names=new LinkedHashSet<>();for(Release r:releases)names.add(r.source);return String.join(" + ",names);}
    }
    static List<Work> group(List<Release> rows,String query,boolean popular){
        Map<String,Work> grouped=new LinkedHashMap<>();Set<String> ids=new HashSet<>();
        for(Release r:rows){
            if(!ids.add(r.source+":"+r.id))continue;
            Work w=grouped.computeIfAbsent(r.key(),k->new Work(r));w.releases.add(r);
        }
        String q=normalize(query);List<Work> result=new ArrayList<>();
        for(Work w:grouped.values()){
            if(!q.isEmpty()&&w.releases.stream().noneMatch(r->normalize(r.raw).contains(q)))continue;
            w.releases.sort(Comparator.comparingInt((Release r)->r.seeds).reversed().thenComparing(r->r.source).thenComparing(r->r.id));
            result.add(w);
        }
        if(popular)result.sort(Comparator.comparingInt(Work::seedCount).reversed().thenComparing(w->w.first.title));
        return result;
    }
}
