package org.kinolite.probe;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.SystemClock;
import java.io.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.GeneralSecurityException;
import java.text.DateFormat;
import java.util.Date;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.HttpsURLConnection;

/** One authorized local or remote guide. Remote refresh only on demand; no scheduled worker. */
final class XmltvSource {
    private static final String PREF="xmltv_source_v1", KEY="document", REMOTE="remote";
    private static final long FRESH_MS=6*60*60*1000L, MAX_AGE_MS=7*24*60*60*1000L, RETRY_MS=15*60*1000L;
    private static String attempted="";
    private static long attemptAt=-RETRY_MS;
    private XmltvSource() {}
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences(PREF,Context.MODE_PRIVATE);}
    private static File directory(Context c){return new File(c.getCacheDir(),"xmltv-v1");}
    private static void cleanup(Context c,File keep){
        File[] files=directory(c).listFiles();if(files==null)return;
        for(File f:files)if(f.isFile()&&(f.getName().matches("[0-9a-f]{64}\\.xml")||f.getName().equals("incoming.tmp"))&&!f.equals(keep))f.delete();
    }
    private static void dropRemote(Context c){
        try{PlaylistStore.guide(c).clear();}catch(Exception ignored){}
        cleanup(c,null);attempted="";attemptAt=-RETRY_MS;
    }
    static synchronized String select(Context c,Uri uri) {
        if(uri==null||!"content".equals(uri.getScheme())) return "read_error";
        String old=prefs(c).getString(KEY,"");
        try {
            c.getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);
            if(!prefs(c).edit().putString(KEY,uri.toString()).commit()) return "storage_error";
            if(!old.isEmpty()&&!REMOTE.equals(old)&&!old.equals(uri.toString())) release(c,old);
            dropRemote(c);
            return "ok";
        } catch(RuntimeException e) {return "read_error";}
    }
    static synchronized String clear(Context c) {
        String old=prefs(c).getString(KEY,"");
        if(!prefs(c).edit().remove(KEY).commit()) return "storage_error";
        if(!old.isEmpty()&&!REMOTE.equals(old)) release(c,old);
        try{PlaylistStore.guide(c).clear();}catch(IOException|GeneralSecurityException|RuntimeException e){cleanup(c,null);return "storage_error";}
        cleanup(c,null);attempted="";attemptAt=-RETRY_MS;
        return "ok";
    }
    private static void release(Context c,String old) {
        try {c.getContentResolver().releasePersistableUriPermission(Uri.parse(old),Intent.FLAG_GRANT_READ_URI_PERMISSION);}
        catch(RuntimeException ignored) {}
    }
    private static File cache(Context c,String url){
        // Hash keeps signed query strings out of the filename and separates changed sources.
        return new File(directory(c),TorrentResume.identity(url.getBytes(StandardCharsets.UTF_8))+".xml");
    }
    private static String url(Context c)throws IOException,GeneralSecurityException{
        PlaylistStore.Source source=PlaylistStore.guide(c).load();
        if(source==null||source.remote.isEmpty())throw new IOException("guide source");
        PlaylistInput.sourceUri(source.remote);return source.remote;
    }
    private static File currentCache(Context c){
        if(!REMOTE.equals(prefs(c).getString(KEY,"")))return null;
        try{return cache(c,url(c));}catch(Exception e){return null;}
    }
    static synchronized String selectUrl(Context c,String raw){
        try{PlaylistInput.sourceUri(raw);}catch(IllegalArgumentException e){return "invalid_url";}
        String old=prefs(c).getString(KEY,"");
        cleanup(c,currentCache(c));
        try{
            File downloaded=download(c,raw);
            if(Thread.currentThread().isInterrupted())return "cancelled";
            PlaylistStore.guide(c).save(new PlaylistStore.Source(raw,new byte[]{1}));
            if(!prefs(c).edit().putString(KEY,REMOTE).commit())return "storage_error";
            if(!old.isEmpty()&&!REMOTE.equals(old))release(c,old);
            cleanup(c,downloaded);
            attempted=downloaded.getName();attemptAt=SystemClock.elapsedRealtime();
            return "ok";
        }catch(GeneralSecurityException e){return "storage_error";}
        catch(Exception e){return Thread.currentThread().isInterrupted()?"cancelled":"guide_error";}
        finally{cleanup(c,currentCache(c));}
    }
    static synchronized String refreshRemote(Context c){
        if(!REMOTE.equals(prefs(c).getString(KEY,"")))return "no_remote_guide";
        try{String raw=url(c);File file=cache(c,raw);cleanup(c,file);attempted=file.getName();attemptAt=SystemClock.elapsedRealtime();download(c,raw);cleanup(c,file);return "ok";}
        catch(Exception e){return Thread.currentThread().isInterrupted()?"cancelled":"guide_error";}
    }
    private static File download(Context c,String raw)throws Exception{
        URI u=PlaylistInput.sourceUri(raw);File dir=directory(c);File target=cache(c,raw);
        if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("cache directory");
        // Remove abandoned staging file; keep only the configured guide and current candidate.
        File temp=new File(dir,"incoming.tmp");
        if(temp.exists()&&!temp.delete())throw new IOException("staging");
        HttpsURLConnection conn=(HttpsURLConnection)u.toURL().openConnection();
        try{
            conn.setInstanceFollowRedirects(false);conn.setConnectTimeout(5000);conn.setReadTimeout(5000);conn.setUseCaches(false);
            conn.setRequestProperty("Accept","application/xml,text/xml,application/gzip,application/octet-stream");
            conn.setRequestProperty("Accept-Encoding","identity");
            long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(25);
            if(conn.getResponseCode()!=200||conn.getContentLengthLong()>GuideInput.LIMIT)throw new IOException("network");
            try(InputStream in=conn.getInputStream();FileOutputStream out=new FileOutputStream(temp)){
                GuideInput.copy(in,out,GuideInput.LIMIT,deadline);out.getFD().sync();
            }
            // Validate XML structure before publication. Keep the old file on any exception.
            try(InputStream in=new FileInputStream(temp)){XmltvReader.scan(in,"__kinolite_validation_only__",System.currentTimeMillis()/1000);}
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("cancelled");
            Files.move(temp.toPath(),target.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            return target;
        }finally{conn.disconnect();if(temp.exists())temp.delete();}
    }
    private static long age(File f){
        long modified=f.lastModified(),now=System.currentTimeMillis();
        return modified<=0||modified>now?Long.MAX_VALUE:now-modified;
    }
    static synchronized String describe(Context c,String channelId) {
        String tvg=NativeCore.guideId(channelId);
        if(tvg==null) return "У канала отсутствует tvg-id.";
        String raw=prefs(c).getString(KEY,"");
        if(raw.isEmpty()) return "Добавьте XMLTV в меню источника IPTV.";
        if(REMOTE.equals(raw))try{
            String source=url(c);File file=cache(c,source);
            long now=SystemClock.elapsedRealtime();
            if(age(file)>=FRESH_MS&&(!file.getName().equals(attempted)||now-attemptAt>=RETRY_MS)){
                attempted=file.getName();attemptAt=now;
                cleanup(c,file);
                try{download(c,source);cleanup(c,file);}catch(Exception e){if(Thread.currentThread().isInterrupted())return "Обновление программы отменено.";}
            }
            long age=age(file);
            if(!file.isFile()||age>=MAX_AGE_MS)return "Телепрограмма недоступна. Обновите XMLTV в меню.";
            try(InputStream input=new FileInputStream(file)){
                return describe(input,tvg)+(age>=FRESH_MS?"\nСохранённое расписание, обновление недоступно.":"");
            }
        }catch(Exception e){return "Не удалось открыть сохранённую программу передач.";}
        try(InputStream input=c.getContentResolver().openInputStream(Uri.parse(raw))) {
            return describe(input,tvg);
        } catch(Exception e) {return "Не удалось прочитать XMLTV (формат, доступ или лимит 16 МиБ).";}
    }
    private static String describe(InputStream input,String tvg)throws Exception{
        XmltvWindow w=XmltvReader.scan(input,tvg,System.currentTimeMillis()/1000);
        if(!w.valid()) return "Противоречивое расписание.";
        return "Сейчас: "+format(w.current)+"\nДалее: "+format(w.next);
    }
    private static String format(XmltvWindow.Programme p) {
        return p==null?"нет данных":DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date(p.start*1000L))+" — "+p.title;
    }
}
