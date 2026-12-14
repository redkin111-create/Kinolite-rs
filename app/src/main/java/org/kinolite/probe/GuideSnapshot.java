package org.kinolite.probe;

import org.json.JSONObject;
import org.json.JSONException;
import java.text.DateFormat;
import java.util.Date;

/** Optional one-channel guide; no background requests or cached schedules. */
final class GuideSnapshot {
    private static String programme(JSONObject p) throws JSONException {
        if(p==null) return null;
        String title=p.getString("title");
        long start=p.getLong("start"), end=p.getLong("end");
        if(title.trim().isEmpty()||title.length()>1024||start<0||end<=start||end>253402300799L)
            throw new JSONException("Invalid programme");
        return DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date(start*1000L))+" — "+title;
    }
    static String describe(String raw) {
        if(raw==null||raw.length()>16000) return "Программа передач недоступна.";
        try {
            JSONObject root=new JSONObject(raw);
            if(!"ok".equals(root.getString("status"))) return "Программа передач недоступна.";
            String current=programme(root.optJSONObject("current"));
            String next=programme(root.optJSONObject("next"));
            if(current==null&&next==null) return "Нет данных о передачах.";
            return "Сейчас: "+(current==null?"нет данных":current)+"\nДалее: "+(next==null?"нет данных":next);
        } catch(JSONException e) {return "Программа передач недоступна.";}
    }
}
