package org.kinolite.probe;
import android.content.Context;
import android.util.AtomicFile;
import org.json.*;
import java.io.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.HttpsURLConnection;

/** Metadata only. Explicit HTTPS host, bounded responses, no stream endpoints. */
final class CinemetaCatalog {
    private static final int CATALOG_MAX=1024*1024, DETAIL_MAX=4*1024*1024;
    private static final long MAX_AGE=7L*24*60*60*1000;
    private CinemetaCatalog(){}
    static final class Page {
        final List<MediaCatalogPolicy.Entry> rows;final int next;
        Page(List<MediaCatalogPolicy.Entry> rows,int next){this.rows=rows;this.next=next;}
    }
    static final class Detail {
        final MediaCatalogPolicy.Entry entry;final List<MediaCatalogPolicy.Episode> episodes;
        Detail(MediaCatalogPolicy.Entry e,List<MediaCatalogPolicy.Episode> v){entry=e;episodes=v;}
    }
    static Page load(Context c,boolean series,String query,String genre,int skip)throws Exception{
        byte[] raw=fetch(MediaCatalogPolicy.catalog(series,query,genre,skip),CATALOG_MAX);
        Page page=parsePage(raw,series,skip);
        if(skip==0&&query.isEmpty()&&genre.isEmpty()&&!page.rows.isEmpty()&&!Thread.currentThread().isInterrupted())try{save(c,series,raw);}catch(IOException ignored){}
        return page;
    }
    static List<MediaCatalogPolicy.Entry> cached(Context c,boolean series){
        AtomicFile file=cache(c,series);
        long age=System.currentTimeMillis()-file.getBaseFile().lastModified();
        if(age<0||age>MAX_AGE)return Collections.emptyList();
        try(InputStream in=file.openRead()){return parsePage(PlaylistInput.read(in,CATALOG_MAX,0),series,0).rows;}
        catch(Exception e){return Collections.emptyList();}
    }
    private static AtomicFile cache(Context c,boolean series){return new AtomicFile(new File(c.getCacheDir(),series?"cinemeta-series-v1.json":"cinemeta-movie-v1.json"));}
    private static synchronized void save(Context c,boolean series,byte[] raw)throws IOException{
        AtomicFile file=cache(c,series);FileOutputStream out=null;
        try{out=file.startWrite();out.write(raw);file.finishWrite(out);}
        catch(IOException e){if(out!=null)file.failWrite(out);throw e;}
    }
    static Page parsePage(byte[] raw,boolean series,int skip)throws Exception{
        JSONArray list=new JSONObject(new String(raw,StandardCharsets.UTF_8)).getJSONArray("metas");
        List<MediaCatalogPolicy.Entry> rows=new ArrayList<>();Set<String> ids=new HashSet<>();
        int count=Math.min(list.length(),MediaCatalogPolicy.LIMIT);
        for(int i=0;i<count;i++){
            JSONObject row=list.optJSONObject(i);if(row==null)continue;
            MediaCatalogPolicy.Entry e=parseEntry(row,series);
            if(e!=null&&ids.add(e.id))rows.add(e);
        }
        // Provider may return a short page; use actual consumed rows rather than a guessed page size.
        int next=count==0||rows.isEmpty()||skip+count>10000?-1:skip+count;
        return new Page(rows,next);
    }
    static Detail detail(MediaCatalogPolicy.Entry expected)throws Exception{
        byte[] bytes=fetch(MediaCatalogPolicy.detail(expected.series,expected.id),DETAIL_MAX);
        return parseDetail(bytes,expected);
    }
    static Detail parseDetail(byte[] bytes,MediaCatalogPolicy.Entry expected)throws Exception{
        JSONObject meta=new JSONObject(new String(bytes,StandardCharsets.UTF_8)).getJSONObject("meta");
        MediaCatalogPolicy.Entry e=parseEntry(meta,expected.series);
        if(e==null||!e.id.equals(expected.id))throw new IOException("unexpected metadata identity");
        List<MediaCatalogPolicy.Episode> episodes=new ArrayList<>();
        JSONArray v=meta.optJSONArray("videos");
        if(expected.series&&v!=null)for(int i=0;i<Math.min(v.length(),4000);i++){
            JSONObject row=v.optJSONObject(i);if(row==null)continue;
            int s=row.optInt("season",-1),n=row.optInt("episode",-1);
            if(s<0||s>200||n<1||n>10000||!row.optString("id").equals(e.id+":"+s+":"+n))continue;
            String name=MediaCatalogPolicy.clean(row.optString("title",""),256);
            String date=MediaCatalogPolicy.clean(row.optString("released",""),10);
            if(!date.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}"))date="";
            episodes.add(new MediaCatalogPolicy.Episode(s,n,name.isEmpty()?"Серия "+n:name,date,MediaCatalogPolicy.clean(row.optString("overview",""),1200)));
        }
        return new Detail(e,episodes);
    }
    private static MediaCatalogPolicy.Entry parseEntry(JSONObject row,boolean series){
        String id=row.optString("id",""),type=row.optString("type","");
        if(!MediaCatalogPolicy.id(id)||!MediaCatalogPolicy.kind(series).equals(type)||row.optBoolean("adult",false))return null;
        String original=MediaCatalogPolicy.clean(row.optString("name",""),256);
        if(original.isEmpty())return null;
        MediaCatalogPolicy.Entry local=MediaSeeds.local(series,id);
        String title=local==null?original:local.title;
        String year=MediaCatalogPolicy.clean(row.optString("releaseInfo",row.optString("year","")),24);
        if(!year.matches("[0-9]{4}([–—-][0-9]{0,4})?"))year=local==null?"":local.year;
        String desc=MediaCatalogPolicy.clean(row.optString("description",""),3000);
        LinkedHashSet<String> genres=new LinkedHashSet<>();JSONArray a=row.optJSONArray("genres");
        if(a!=null)for(int i=0;i<Math.min(a.length(),12);i++){String g=MediaCatalogPolicy.clean(a.optString(i,""),32);if(!g.isEmpty())genres.add(g);}
        String genre=genres.isEmpty()&&local!=null?local.genre:String.join(", ",genres);
        String rating=MediaCatalogPolicy.clean(row.optString("imdbRating",""),8);if(!rating.matches("([0-9](\\.[0-9])?|10(\\.0)?)"))rating="";
        return new MediaCatalogPolicy.Entry(id,series,title,original,year,desc,MediaCatalogPolicy.poster(id,row.optString("poster","")),genre,rating);
    }
    private static byte[] fetch(String address,int max)throws Exception{
        URI u=PlaylistInput.sourceUri(address);
        if(!"v3-cinemeta.strem.io".equals(u.getHost())||u.getPort()!=-1)throw new IOException("host");
        HttpsURLConnection c=(HttpsURLConnection)u.toURL().openConnection();
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(18);
        try{
            c.setInstanceFollowRedirects(false);c.setConnectTimeout(6000);c.setReadTimeout(6000);c.setUseCaches(false);
            c.setRequestProperty("User-Agent","KinoLiteRS/0.8 (catalog metadata)");
            c.setRequestProperty("Accept","application/json");c.setRequestProperty("Accept-Encoding","identity");
            CatalogFailure.checkHttp(c.getResponseCode());
            if(c.getContentLengthLong()>max)throw new PlaylistInput.TooLarge();
            try(InputStream in=c.getInputStream()){return PlaylistInput.read(in,max,deadline);}
        }finally{c.disconnect();}
    }
}
