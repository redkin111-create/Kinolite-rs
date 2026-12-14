package org.kinolite.probe;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.media3.common.MediaItem;
import androidx.media3.ui.PlayerView;

/** Playback only for an explicitly selected entry in the user's in-memory M3U. */
@androidx.annotation.OptIn(markerClass = androidx.media3.common.util.UnstableApi.class)
public final class IptvActivity extends Activity {
    private SinglePlayer player;
    private PlayerView surface;
    private TextView status;
    private String id;
    private boolean forceHls;
    private android.widget.Button hls;
    private TextView guide;
    private java.util.concurrent.Future<?> guideTask;
    private int guideGeneration;
    private final java.util.concurrent.ThreadPoolExecutor guideWorker=new java.util.concurrent.ThreadPoolExecutor(1,1,5,java.util.concurrent.TimeUnit.SECONDS,new java.util.concurrent.LinkedBlockingQueue<>());
    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        id=saved==null?getIntent().getStringExtra("channel_id"):saved.getString("channel_id");
        forceHls=saved!=null&&saved.getBoolean("force_hls");
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.BLACK);
        status=new TextView(this); status.setTextColor(Color.WHITE);
        root.addView(status);
        guideWorker.allowCoreThreadTimeOut(true);
        guide=new TextView(this);guide.setTextColor(Color.WHITE);guide.setVisibility(android.view.View.GONE);
        root.addView(guide);
        LinearLayout controls=new LinearLayout(this);
        android.widget.Button previous=new android.widget.Button(this); previous.setText("Предыдущий");
        previous.setOnClickListener(v->step(false));
        android.widget.Button next=new android.widget.Button(this); next.setText("Следующий");
        next.setOnClickListener(v->step(true));
        hls=new android.widget.Button(this); updateHlsLabel();
        hls.setOnClickListener(v->{forceHls=!forceHls; updateHlsLabel(); open();});
        android.widget.Button epg=new android.widget.Button(this); epg.setText("Программа"); epg.setOnClickListener(v->showGuide());
        controls.addView(previous); controls.addView(next); controls.addView(hls); controls.addView(epg);root.addView(controls);
        surface=new PlayerView(this);
        surface.setUseController(true); surface.setFocusable(true);
        root.addView(surface,new LinearLayout.LayoutParams(-1,0,1));
        SafeInsets.apply(root); setContentView(root); surface.requestFocus();
    }
    @Override protected void onResume() {
        super.onResume();
        if(player==null) open();
    }
    private void step(boolean forward) {
        String next=NativeCore.adjacent(id,forward);
        if(next==null) { status.setText("Список изменился. Вернитесь к каналам."); return; }
        cancelGuide();id=next; forceHls=false; updateHlsLabel(); open();
    }
    private void cancelGuide() {
        ++guideGeneration;
        if(guideTask!=null) {guideTask.cancel(true);guideTask=null;}
        guideWorker.purge();guide.setVisibility(android.view.View.GONE);
    }
    private void showGuide() {
        cancelGuide();int request=guideGeneration;String selected=id;
        guide.setVisibility(android.view.View.VISIBLE);guide.setText("Загрузка…");
        guideTask=guideWorker.submit(()->{
            String result=XmltvSource.describe(getApplicationContext(),selected);
            runOnUiThread(()->{if(!isDestroyed()&&request==guideGeneration) guide.setText(result);});
        });
    }
    private void updateHlsLabel() { hls.setText(forceHls?"HLS: принудительно":"Формат: авто"); }
    private void open() {
        String url=NativeCore.stream(id);
        if(url==null) { release(); status.setText("Канал недоступен. Вернитесь к списку каналов."); return; }
        try {
            if(player==null) player=new SinglePlayer(this,surface,new SinglePlayer.Events() {
                @Override public void status(String text) { status.setText(text); }
                @Override public void ended() { status.setText("Трансляция завершена"); }
            });
            MediaItem.Builder item=new MediaItem.Builder().setMediaId(id).setUri(url);
            if(forceHls) item.setMimeType(androidx.media3.common.MimeTypes.APPLICATION_M3U8);
            player.open(item.build(),0);
        } catch(RuntimeException e) {
            release(); status.setText("Не удалось запустить канал");
        }
    }
    @Override public boolean onKeyDown(int keyCode,android.view.KeyEvent event) {
        if(keyCode==android.view.KeyEvent.KEYCODE_CHANNEL_UP||keyCode==android.view.KeyEvent.KEYCODE_CHANNEL_DOWN) {
            if(event.getRepeatCount()==0) step(keyCode==android.view.KeyEvent.KEYCODE_CHANNEL_UP);
            return true;
        }
        return super.onKeyDown(keyCode,event);
    }
    @Override protected void onSaveInstanceState(Bundle out) {
        out.putString("channel_id",id); out.putBoolean("force_hls",forceHls); super.onSaveInstanceState(out);
    }
    private void release() {
        if(player!=null) { SinglePlayer old=player; player=null; old.close(); }
    }
    @Override protected void onPause() { try { cancelGuide();release(); } finally { super.onPause(); } }
    @Override protected void onDestroy() {guideWorker.shutdownNow();super.onDestroy();}
    @Override protected void onStop() { try { release(); } finally { super.onStop(); } }
}
