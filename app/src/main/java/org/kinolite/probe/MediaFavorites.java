package org.kinolite.probe;
import android.content.Context;
import org.json.*;
import java.util.*;

/** Store short display records, not credentials, streams or episode lists. */
final class MediaFavorites {
    static final int LIMIT=100;
    private static final String PREF="media_favorites_v2";
    private MediaFavorites(){}
    static LinkedHashMap<String,MediaCatalogPolicy.Entry> load(Context c){
        LinkedHashMap<String,MediaCatalogPolicy.Entry> out=new LinkedHashMap<>();
        String raw=c.getSharedPreferences(PREF,Context.MODE_PRIVATE).getString("rows","[]");
        if(raw==null||raw.length()>512*1024)return out;
        try{
            JSONArray list=new JSONArray(raw);
            for(int i=0;i<Math.min(list.length(),LIMIT);i++){
                JSONObject row=list.optJSONObject(i);if(row==null)continue;
                String id=row.optString("id","");if(!MediaCatalogPolicy.id(id))continue;
                boolean series=row.optBoolean("series",false);
                String title=MediaCatalogPolicy.clean(row.optString("title",""),256);if(title.isEmpty())continue;
                String original=MediaCatalogPolicy.clean(row.optString("original",""),256);
                MediaCatalogPolicy.Entry e=new MediaCatalogPolicy.Entry(id,series,title,original,MediaCatalogPolicy.clean(row.optString("year",""),24),"",MediaCatalogPolicy.poster(id),MediaCatalogPolicy.clean(row.optString("genre",""),256),"");
                out.putIfAbsent(MediaCatalogPolicy.key(series,id),e);
            }
        }catch(JSONException|RuntimeException ignored){}
        return out;
    }
    static void save(Context c,Map<String,MediaCatalogPolicy.Entry> records){
        JSONArray list=new JSONArray();
        for(MediaCatalogPolicy.Entry e:records.values()){
            if(list.length()>=LIMIT)break;
            try{
                JSONObject o=new JSONObject();o.put("id",e.id);o.put("series",e.series);
                o.put("title",MediaCatalogPolicy.clean(e.title,256));o.put("original",MediaCatalogPolicy.clean(e.original,256));
                o.put("year",MediaCatalogPolicy.clean(e.year,24));o.put("genre",MediaCatalogPolicy.clean(e.genre,256));list.put(o);
            }catch(JSONException ignored){}
        }
        c.getSharedPreferences(PREF,Context.MODE_PRIVATE).edit().putString("rows",list.toString()).apply();
    }
}
