package org.kinolite.probe;
import java.util.*;
public final class MediaCatalogPolicyTest {
    private static int n;
    private static void check(boolean v){if(!v)throw new AssertionError("case "+n);n++;}
    public static void main(String[] args){
        check(MediaCatalogPolicy.id("tt0816692")&&!MediaCatalogPolicy.id("tt1")&&!MediaCatalogPolicy.id("../tt0816692"));
        check(MediaCatalogPolicy.catalog(false,"","",0).endsWith("/catalog/movie/top.json"));
        check(MediaCatalogPolicy.catalog(true,"a/b & c","",20).endsWith("/catalog/series/top/search=a%2Fb%20%26%20c&skip=20.json"));
        check(MediaCatalogPolicy.catalog(false,"","Comedy",0).endsWith("/genre=Comedy.json"));
        check(MediaCatalogPolicy.detail(true,"tt0903747").endsWith("/meta/series/tt0903747.json"));
        check(MediaCatalogPolicy.poster("tt0903747","https://evil.example/x").equals(MediaCatalogPolicy.poster("tt0903747")));
        check(MediaCatalogPolicy.poster("tt0903747","https://image.tmdb.org/t/p/w342/x.jpg").endsWith("x.jpg"));
        check(MediaCatalogPolicy.filter(MediaSeeds.list(false),"интерстеллар","").size()==1);
        check(MediaCatalogPolicy.filter(MediaSeeds.list(true),"breaking bad","").size()==1);
        check(MediaCatalogPolicy.filter(MediaSeeds.list(false),"","Animation").size()>=5);
        check(MediaCatalogPolicy.merge(MediaSeeds.list(false),MediaSeeds.list(false),100).size()==30);
        check(MediaCatalogPolicy.merge(MediaSeeds.list(false),MediaSeeds.list(true),5).size()==5);
        check(!MediaCatalogPolicy.key(true,"tt0903747").equals(MediaCatalogPolicy.episodeKey("tt0903747",1,1)));
        check(!MediaCatalogPolicy.episodeKey("tt0903747",1,1).equals(MediaCatalogPolicy.episodeKey("tt0903747",1,2)));
        Map<Integer,List<MediaCatalogPolicy.Episode>> s=MediaCatalogPolicy.seasons(Arrays.asList(new MediaCatalogPolicy.Episode(2,2,"B","",""),new MediaCatalogPolicy.Episode(1,1,"A","",""),new MediaCatalogPolicy.Episode(2,1,"C","",""),new MediaCatalogPolicy.Episode(2,1,"duplicate","",""),new MediaCatalogPolicy.Episode(-1,1,"bad","","")));
        check(new ArrayList<>(s.keySet()).equals(Arrays.asList(1,2)));
        check(s.get(2).size()==2&&s.get(2).get(0).number==1&&s.get(2).get(0).title.equals("C"));
        check(MediaSeeds.list(true).size()==26);
        try{MediaCatalogPolicy.catalog(false,"","../../bad",0);throw new AssertionError("bad genre");}catch(IllegalArgumentException expected){n++;}
        try{MediaCatalogPolicy.catalog(false,"","",-1);throw new AssertionError("bad page");}catch(IllegalArgumentException expected){n++;}
        System.out.println("MediaCatalogPolicyTest "+n+"/"+n+" PASS");
    }
}
