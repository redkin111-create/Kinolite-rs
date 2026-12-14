package org.kinolite.probe;

import android.content.Context;
import android.net.Uri;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.security.GeneralSecurityException;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.HttpsURLConnection;

/** Serialize imports, restore, refresh and removal, even across Activity recreation.
 * All methods are called on a worker; no periodic work, no plaintext persistent cache. */
final class IptvSources {
    private static boolean restored;
    private static String restoreStatus="not_configured";
    private IptvSources() {}
    static synchronized String restore(Context context) {
        if(restored) return restoreStatus;
        try {
            PlaylistStore.Source source=new PlaylistStore(context).load();
            restoreStatus=NativeCore.importPlaylist(source==null?builtIn(context):source.bytes);
        } catch(IOException|GeneralSecurityException|RuntimeException e) { restoreStatus="storage_error"; }
        if(Thread.currentThread().isInterrupted()) return "cancelled";
        restored=true; return restoreStatus;
    }
    private static byte[] builtIn(Context context)throws IOException {
        try(InputStream in=context.getAssets().open("KinoLite_RU_123.m3u")){return PlaylistInput.read(in,PlaylistInput.MAX_BYTES,0);}
    }
    static synchronized String importFile(Context context,Uri uri) {
        try(InputStream in=context.getContentResolver().openInputStream(uri)) {
            return install(context,"",PlaylistInput.read(in,PlaylistInput.MAX_BYTES,0));
        } catch(PlaylistInput.TooLarge e) { return "too_large"; }
          catch(IOException|RuntimeException e) { return "read_error"; }
    }
    static synchronized String importUrl(Context context,String raw) {
        try { return install(context,raw,download(raw)); }
        catch(IllegalArgumentException e) { return "invalid_url"; }
        catch(PlaylistInput.TooLarge e) { return "too_large"; }
        catch(IOException|RuntimeException e) { return "network"; }
    }
    static synchronized String refresh(Context context) {
        try {
            PlaylistStore.Source source=new PlaylistStore(context).load();
            if(source==null || source.remote.isEmpty()) return "no_remote_source";
            return importUrl(context,source.remote);
        } catch(IOException|GeneralSecurityException|RuntimeException e) { return "storage_error"; }
    }
    static synchronized String clear(Context context) {
        try {
            byte[] defaults=builtIn(context);
            String valid=NativeCore.validatePlaylist(defaults);
            if(!"ok".equals(valid))return valid;
            if(Thread.currentThread().isInterrupted())return "cancelled";
            new PlaylistStore(context).clear();
            restoreStatus=NativeCore.importPlaylist(defaults);
            restored="ok".equals(restoreStatus);
            return restoreStatus;
        }catch(IOException|GeneralSecurityException|RuntimeException e){return "storage_error";}
    }
    private static String install(Context context,String remote,byte[] bytes) {
        String valid=NativeCore.validatePlaylist(bytes);
        if(!"ok".equals(valid)) return valid;
        if(Thread.currentThread().isInterrupted()) return "cancelled";
        try { new PlaylistStore(context).save(new PlaylistStore.Source(remote,bytes)); }
        catch(IOException|GeneralSecurityException|RuntimeException e) { return "storage_error"; }
        // Persist validated data before publishing. On the rare JNI failure, retry restore next time.
        String result=NativeCore.importPlaylist(bytes);
        restored="ok".equals(result); restoreStatus=result; return result;
    }
    private static byte[] download(String raw) throws IOException {
        URI uri=PlaylistInput.sourceUri(raw);
        HttpsURLConnection conn=(HttpsURLConnection)uri.toURL().openConnection();
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(20);
        try {
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(8000); conn.setReadTimeout(8000); conn.setUseCaches(false);
            conn.setRequestProperty("Accept","application/x-mpegURL, audio/mpegurl, text/plain, */*");
            conn.setRequestProperty("Accept-Encoding","identity");
            if(conn.getResponseCode()!=200) throw new IOException("http_status");
            long length=conn.getContentLengthLong();
            if(length>PlaylistInput.MAX_BYTES) throw new PlaylistInput.TooLarge();
            try(InputStream in=conn.getInputStream()) {
                return PlaylistInput.read(in,PlaylistInput.MAX_BYTES,deadline);
            }
        } finally { conn.disconnect(); }
    }
}
