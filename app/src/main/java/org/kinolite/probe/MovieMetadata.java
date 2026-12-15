package org.kinolite.probe;

import android.net.Uri;
import org.json.*;
import java.net.URI;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import java.util.*;
import javax.net.ssl.HttpsURLConnection;

/** Optional TMDB enrichment. Bearer token is held only in process memory.
 * A match requires exact normalized title and year; ambiguity fails closed. */
final class MovieMetadata {
    static volatile String token="";
    static final class Entry {
        final String poster,overview; final int id; final Set<Integer> genres;
        Entry(int id,String poster,String overview,Set<Integer> genres){this.id=id;this.poster=poster;this.overview=overview;this.genres=Collections.unmodifiableSet(new HashSet<>(genres));}
    }
    private MovieMetadata(){}
    static Entry fetch(TrackerLibrary.Release r,String credential)throws Exception{
        if(credential.isEmpty()||r.year.isEmpty()||r.title.length()>128)return null;
        Uri.Builder b=Uri.parse("https://api.themoviedb.org/3/search/"+(r.series?"tv":"movie")).buildUpon()
            .appendQueryParameter("query",r.title).appendQueryParameter("language","ru-RU")
            .appendQueryParameter("include_adult","false").appendQueryParameter("page","1")
            .appendQueryParameter(r.series?"first_air_date_year":"year",r.year);
        URI u=PlaylistInput.sourceUri(b.build().toString());
        if(!"api.themoviedb.org".equals(u.getHost()))return null;
        HttpsURLConnection c=(HttpsURLConnection)u.toURL().openConnection();
        try{
            c.setInstanceFollowRedirects(false);c.setConnectTimeout(5000);c.setReadTimeout(5000);c.setUseCaches(false);
            c.setRequestProperty("Authorization","Bearer "+credential);
            c.setRequestProperty("Accept","application/json");
            c.setRequestProperty("Accept-Encoding","identity");
            if(c.getResponseCode()!=200||c.getContentLengthLong()>512*1024)return null;
            byte[] data;
            try(InputStream in=c.getInputStream()){data=PlaylistInput.read(in,512*1024,System.nanoTime()+TimeUnit.SECONDS.toNanos(10));}
            JSONArray rows=new JSONObject(new String(data,StandardCharsets.UTF_8)).optJSONArray("results");
            if(rows==null)return null;
            Entry result=null;
            for(int i=0;i<Math.min(rows.length(),30);i++){
                JSONObject row=rows.optJSONObject(i);if(row==null||row.optBoolean("adult",false))continue;
                String name=row.optString(r.series?"name":"title"), original=row.optString(r.series?"original_name":"original_title");
                String date=row.optString(r.series?"first_air_date":"release_date");
                if(!date.startsWith(r.year+"-"))continue;
                String key=TrackerLibrary.normalize(r.title);
                if(!key.equals(TrackerLibrary.normalize(name))&&!key.equals(TrackerLibrary.normalize(original)))continue;
                int id=row.optInt("id",-1);if(id<1)continue;
                if(result!=null&&result.id!=id)return null;
                String path=row.optString("poster_path","");
                String poster=path.matches("/[A-Za-z0-9_-]{1,120}\\.(jpg|png|webp)")?"https://image.tmdb.org/t/p/w342"+path:"";
                String overview=row.optString("overview","");if(overview.length()>3000)overview=overview.substring(0,3000);
                Set<Integer> genres=new LinkedHashSet<>();JSONArray genreIds=row.optJSONArray("genre_ids");
                if(genreIds!=null)for(int g=0;g<Math.min(genreIds.length(),20);g++){int value=genreIds.optInt(g,-1);if(value>0&&value<=100000)genres.add(value);}
                result=new Entry(id,poster,overview,genres);
            }
            return result;
        }finally{c.disconnect();}
    }
}
