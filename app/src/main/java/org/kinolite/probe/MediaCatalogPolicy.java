package org.kinolite.probe;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.*;

final class MediaCatalogPolicy {
    private MediaCatalogPolicy(){}
    static boolean id(String s){return s!=null&&s.matches("tt[0-9]{7,12}");}
    static String kind(boolean series){return series?"series":"movie";}
    static final String ROOT="https://v3-cinemeta.strem.io";
    static final int LIMIT=100;
    static String query(String q){
        if(q==null)return "";
        String s=q.replaceAll("[\\p{Cntrl}\\p{Cf}]"," ").trim().replaceAll(" +"," ");
        return s.length()>128?s.substring(0,128):s;
    }
    static String catalog(boolean series,String q,String genre,int skip){
        if(skip<0||skip>10000)throw new IllegalArgumentException("skip");
        q=query(q);
        String extra="";
        if(!q.isEmpty())extra="search="+encode(q);
        else if(genre!=null&&!genre.isEmpty()){
            if(!Arrays.asList("Action","Adventure","Animation","Comedy","Crime","Documentary","Drama","Family","Fantasy","Horror","Mystery","Romance","Sci-Fi","Thriller","War","Western").contains(genre))throw new IllegalArgumentException("genre");
            extra="genre="+encode(genre);
        }
        if(skip>0)extra+=(extra.isEmpty()?"":"&")+"skip="+skip;
        return ROOT+"/catalog/"+kind(series)+"/top"+(extra.isEmpty()?"":"/"+extra)+".json";
    }
    private static String encode(String s){try{return URLEncoder.encode(s,"UTF-8").replace("+","%20");}catch(java.io.UnsupportedEncodingException e){throw new AssertionError(e);}}
    static String detail(boolean series,String id){if(!id(id))throw new IllegalArgumentException("id");return ROOT+"/meta/"+kind(series)+"/"+id+".json";}
    static String poster(String id){return id(id)?"https://images.metahub.space/poster/medium/"+id+"/img":"";}
    static String poster(String id,String url){
        try{
            URI u=PlaylistInput.sourceUri(url);
            if(u.getPort()==-1&&Arrays.asList("images.metahub.space","image.tmdb.org","m.media-amazon.com").contains(u.getHost()))return url;
        }catch(IllegalArgumentException ignored){}
        return poster(id);
    }
    static String key(boolean series,String id){if(!id(id))throw new IllegalArgumentException("id");return "imdb:"+kind(series)+":"+id;}
    static String episodeKey(String id,int season,int episode){
        if(!id(id)||season<0||season>200||episode<1||episode>10000)throw new IllegalArgumentException("episode");
        return key(true,id)+":"+season+":"+episode;
    }
    static final class Entry {
        final String id,title,original,year,description,poster,genre,rating;
        final boolean series;
        Entry(String id,boolean series,String title,String original,String year,String description,String poster,String genre,String rating){
            this.id=id;this.series=series;this.title=title;this.original=original;this.year=year;this.description=description;this.poster=poster;this.genre=genre;this.rating=rating;
        }
    }
    static String clean(String s,int max){
        if(s==null)return "";
        String t=s.replaceAll("[\\p{Cntrl}\\p{Cf}]"," ").trim();
        if(t.length()>max)t=t.substring(0,max);
        if(!t.isEmpty()&&Character.isHighSurrogate(t.charAt(t.length()-1)))t=t.substring(0,t.length()-1);
        return t;
    }
    static List<Entry> filter(List<Entry> rows,String q,String genre){
        String search=TrackerLibrary.normalize(query(q));List<Entry> out=new ArrayList<>();
        for(Entry e:rows){
            if(!search.isEmpty()&&!TrackerLibrary.normalize(e.title+" "+e.original).contains(search))continue;
            if(genre!=null&&!genre.isEmpty()&&!Arrays.asList(e.genre.split(", ")).contains(genre))continue;
            out.add(e);
        }return out;
    }
    static List<Entry> merge(List<Entry> first,List<Entry> second,int max){
        Map<String,Entry> unique=new LinkedHashMap<>();
        for(List<Entry> rows:Arrays.asList(first,second))for(Entry e:rows){
            if(unique.size()>=max)return new ArrayList<>(unique.values());
            if(id(e.id)&&!e.title.isEmpty())unique.putIfAbsent(key(e.series,e.id),e);
        }return new ArrayList<>(unique.values());
    }
    static final class Episode {
        final int season,number;final String title,date,description;
        Episode(int s,int n,String t,String d,String o){season=s;number=n;title=t;date=d;description=o;}
    }
    static Map<Integer,List<Episode>> seasons(List<Episode> rows){
        Map<Integer,TreeMap<Integer,Episode>> sorted=new TreeMap<>();
        for(Episode e:rows)if(e.season>=0&&e.season<=200&&e.number>0&&e.number<=10000)
            sorted.computeIfAbsent(e.season,x->new TreeMap<>()).putIfAbsent(e.number,e);
        Map<Integer,List<Episode>> out=new LinkedHashMap<>();
        for(Map.Entry<Integer,TreeMap<Integer,Episode>> e:sorted.entrySet())out.put(e.getKey(),new ArrayList<>(e.getValue().values()));
        return out;
    }
}
