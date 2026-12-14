package org.kinolite.probe;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import java.io.InputStream;
import java.text.DateFormat;
import java.util.Date;

/** Local SAF document only. Persist read grant; never cache the full guide. */
final class XmltvSource {
    private static final String PREF="xmltv_source_v1", KEY="document";
    private XmltvSource() {}
    static String select(Context c,Uri uri) {
        if(uri==null||!"content".equals(uri.getScheme())) return "read_error";
        android.content.SharedPreferences prefs=c.getSharedPreferences(PREF,Context.MODE_PRIVATE);
        String old=prefs.getString(KEY,"");
        try {
            c.getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);
            if(!prefs.edit().putString(KEY,uri.toString()).commit()) return "storage_error";
            if(!old.isEmpty()&&!old.equals(uri.toString())) release(c,old);
            return "ok";
        } catch(RuntimeException e) {return "read_error";}
    }
    static String clear(Context c) {
        android.content.SharedPreferences prefs=c.getSharedPreferences(PREF,Context.MODE_PRIVATE);
        String old=prefs.getString(KEY,"");
        if(!prefs.edit().remove(KEY).commit()) return "storage_error";
        if(!old.isEmpty()) release(c,old);
        return "ok";
    }
    private static void release(Context c,String old) {
        try {c.getContentResolver().releasePersistableUriPermission(Uri.parse(old),Intent.FLAG_GRANT_READ_URI_PERMISSION);}
        catch(RuntimeException ignored) {}
    }
    static String describe(Context c,String channelId) {
        String tvg=NativeCore.guideId(channelId);
        if(tvg==null) return "У канала отсутствует tvg-id.";
        String raw=c.getSharedPreferences(PREF,Context.MODE_PRIVATE).getString(KEY,"");
        if(raw.isEmpty()) return "Добавьте XMLTV в меню источника IPTV.";
        try(InputStream input=c.getContentResolver().openInputStream(Uri.parse(raw))) {
            XmltvWindow w=XmltvReader.scan(input,tvg,System.currentTimeMillis()/1000);
            if(!w.valid()) return "Противоречивое расписание.";
            return "Сейчас: "+format(w.current)+"\nДалее: "+format(w.next);
        } catch(Exception e) {return "Не удалось прочитать XMLTV (формат, доступ или лимит 16 МиБ).";}
    }
    private static String format(XmltvWindow.Programme p) {
        return p==null?"нет данных":DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date(p.start*1000L))+" — "+p.title;
    }
}
