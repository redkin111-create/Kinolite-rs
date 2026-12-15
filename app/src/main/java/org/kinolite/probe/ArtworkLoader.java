package org.kinolite.probe;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.view.View;
import android.widget.ImageView;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.HttpsURLConnection;

/** Bounded, lazy artwork for recycled rows. No video preloading or disk writes. */
final class ArtworkLoader {
    private static final int MAX_BYTES=512*1024;
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private static final LruCache<String,Bitmap> CACHE=new LruCache<String,Bitmap>(4*1024*1024){
        @Override protected int sizeOf(String key,Bitmap value){return value.getAllocationByteCount();}
    };
    private static final Map<String,Long> FAILED=new LinkedHashMap<String,Long>(64,.75f,true){
        @Override protected boolean removeEldestEntry(Map.Entry<String,Long> e){return size()>256;}
    };
    private static final ThreadPoolExecutor POOL=new ThreadPoolExecutor(2,2,15,TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(24),new ThreadPoolExecutor.AbortPolicy());
    static {POOL.allowCoreThreadTimeOut(true);}
    private ArtworkLoader(){}
    static void bind(ImageView image,String url){
        image.setTag(url);image.setImageDrawable(null);image.setVisibility(View.INVISIBLE);
        if(url==null||url.isEmpty())return;
        Bitmap cached=CACHE.get(url);
        if(cached!=null){apply(image,cached);return;}
        synchronized(FAILED){Long until=FAILED.get(url);if(until!=null&&until>android.os.SystemClock.elapsedRealtime())return;}
        WeakReference<ImageView> ref=new WeakReference<>(image);
        try{POOL.execute(()->{
            Bitmap bitmap=CACHE.get(url);
            if(bitmap==null)try{
                bitmap=fetch(url);
                if(bitmap!=null)CACHE.put(url,bitmap);
            }catch(Exception ignored){}
            if(bitmap==null){synchronized(FAILED){FAILED.put(url,android.os.SystemClock.elapsedRealtime()+120000);}return;}
            Bitmap result=bitmap;
            MAIN.post(()->{ImageView current=ref.get();if(current!=null&&url.equals(current.getTag()))apply(current,result);});
        });}catch(java.util.concurrent.RejectedExecutionException ignored){}
    }
    private static void apply(ImageView view,Bitmap bitmap){view.setImageBitmap(bitmap);view.setVisibility(View.VISIBLE);}
    private static Bitmap fetch(String url)throws Exception{
        URI uri=PlaylistInput.sourceUri(url);
        // Callers supply curated logo/Commons or strictly validated TMDB poster URLs.
        for(int i=0;i<2;i++){
            HttpsURLConnection conn=(HttpsURLConnection)uri.toURL().openConnection();
            try{
                conn.setInstanceFollowRedirects(false);conn.setConnectTimeout(4000);conn.setReadTimeout(4000);
                conn.setRequestProperty("User-Agent","KinoLiteRS/0.7.3 (https://github.com/redkin111-create/Kinolite-rs)");
                conn.setRequestProperty("Accept","image/png,image/jpeg,image/webp,image/gif");
                int code=conn.getResponseCode();
                if((code==301||code==302||code==307||code==308)&&("commons.wikimedia.org".equals(uri.getHost())||"images.metahub.space".equals(uri.getHost()))){
                    String location=conn.getHeaderField("Location");if(location==null)return null;
                    URI dest=PlaylistInput.sourceUri(uri.resolve(location).toString());
                    boolean commons="commons.wikimedia.org".equals(uri.getHost());
                    if(commons?!"upload.wikimedia.org".equals(dest.getHost()):!("image.tmdb.org".equals(dest.getHost())||"m.media-amazon.com".equals(dest.getHost())||"images.metahub.space".equals(dest.getHost())))return null;uri=dest;continue;
                }
                if(code!=200||conn.getContentLengthLong()>MAX_BYTES)return null;
                String type=conn.getContentType();if(type==null||!type.toLowerCase(java.util.Locale.ROOT).startsWith("image/"))return null;
                byte[] bytes;
                try(InputStream in=conn.getInputStream()){bytes=PlaylistInput.read(in,MAX_BYTES,System.nanoTime()+TimeUnit.SECONDS.toNanos(8));}
                BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;
                BitmapFactory.decodeByteArray(bytes,0,bytes.length,opts);
                if(opts.outWidth<=0||opts.outHeight<=0||opts.outWidth>8192||opts.outHeight>8192)return null;
                opts.inJustDecodeBounds=false;opts.inSampleSize=1;
                while(Math.max(opts.outWidth,opts.outHeight)/opts.inSampleSize>384)opts.inSampleSize*=2;
                opts.inPreferredConfig=Bitmap.Config.ARGB_8888;
                return BitmapFactory.decodeByteArray(bytes,0,bytes.length,opts);
            }finally{conn.disconnect();}
        }
        return null;
    }
}
