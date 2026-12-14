package org.kinolite.probe;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;

/** Parse bounded snapshots. No playback addresses or account data accepted. */
final class CatalogSnapshot {
    static final class Item implements ChannelNavigation.Row {
        final String id, title, group;
        final int season, number;
        public String id(){return id;}
        public String title(){return title;}
        public String group(){return group;}
        Item(String id,String title,int season,int number,String group) {
            this.id=id; this.title=title; this.group=group; this.season=season; this.number=number;
        }
    }
    final String status, nextCursor;
    final List<Item> items;
    private CatalogSnapshot(String status,List<Item> items,String cursor) {
        this.status=status; this.items=Collections.unmodifiableList(items); this.nextCursor=cursor;
    }
    static CatalogSnapshot failure(String status) {
        return new CatalogSnapshot(status,Collections.emptyList(),"");
    }
    static CatalogSnapshot parse(String raw,int kind) {
        if(raw==null) return failure("native_error");
        if(raw.length()>2_000_000) return failure("invalid_response");
        try {
            JSONObject root=new JSONObject(raw);
            String status=root.getString("status");
            if(!"ok".equals(status)) return failure(status);
            JSONArray rows=root.getJSONArray("items");
            int max=kind==NativeCore.CHANNELS?512:kind==NativeCore.SERIES?48:500;
            if(rows.length()>max) return failure("invalid_response");
            ArrayList<Item> items=new ArrayList<>(rows.length());
            HashSet<String> ids=new HashSet<>();
            for(int i=0;i<rows.length();i++) {
                JSONObject row=rows.getJSONObject(i);
                String id=row.getString("id"), title=row.getString("title");
                if(id.trim().isEmpty()||id.length()>256||title.trim().isEmpty()||title.length()>1024||!ids.add(id))
                    return failure("invalid_response");
                int season=kind==NativeCore.EPISODES?row.getInt("season"):0;
                int number=kind==NativeCore.EPISODES?row.getInt("number"):0;
                if(kind==NativeCore.EPISODES&&(season<0||number<=0)) return failure("invalid_response");
                String group=kind==NativeCore.CHANNELS?row.optString("group",""):"";
                if(group.length()>256) return failure("invalid_response");
                items.add(new Item(id,title,season,number,group));
            }
            String cursor=kind==NativeCore.SERIES&&!root.isNull("next_cursor")?root.optString("next_cursor",""):"";
            if(cursor.length()>2048) return failure("invalid_response");
            return new CatalogSnapshot("ok",items,cursor);
        } catch(JSONException e) { return failure("invalid_response"); }
    }
}
