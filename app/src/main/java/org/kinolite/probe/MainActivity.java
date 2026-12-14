package org.kinolite.probe;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.media.MediaDrm;
import android.os.Build;
import android.os.Bundle;
import android.os.Debug;
import android.util.Log;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.ui.PlayerView;

/** Public Media3 demonstration streams only. No account data or Kinopoisk endpoints. */
@androidx.annotation.OptIn(markerClass = androidx.media3.common.util.UnstableApi.class)
public final class MainActivity extends Activity {
    private static final String TAG = "KinoLiteProbe";
    private static final String CLEAR = "https://storage.googleapis.com/wvmedia/clear/h264/tears/tears.mpd";
    private static final String DRM = "https://storage.googleapis.com/wvmedia/cenc/h264/tears/tears.mpd";
    private static final String LICENSE = "https://proxy.uat.widevine.com/proxy?video_id=2015_tears&provider=widevine_test";
    private static final String HLS = "https://devstreaming-cdn.apple.com/videos/streaming/examples/bipbop_16x9/bipbop_16x9_variant.m3u8";
    private PlayerView surface;
    private TextView status;
    private SinglePlayer player;
    private int selected = -1;
    private static final int DEMO_COUNT = 3;
    private ResumeHistory history;
    private SharedPreferences historyPrefs;
    private int selectionGeneration;
    private boolean sequence;
    private String mode = "idle";
    private String deviceInfo;
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        historyPrefs=getSharedPreferences("diagnostic_resume_v1",MODE_PRIVATE);
        history=ResumeHistory.decode(historyPrefs.getString("positions",""));
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        float density=getResources().getDisplayMetrics().density;
        root.setPadding(Math.round(24*density),Math.round(16*density),Math.round(24*density),Math.round(16*density));
        root.setBackgroundColor(Color.rgb(17,23,29));
        TextView header = new TextView(this);
        header.setText("KinoLite RS / тест телевизора"); header.setTextColor(Color.WHITE); header.setTextSize(22);
        root.addView(header);
        LinearLayout buttons = new LinearLayout(this);
        buttons.setGravity(Gravity.CENTER_VERTICAL);
        Button clear = button("Без DRM", () -> startTest(0));
        Button drm = button("Widevine", () -> startTest(1));
        Button hls = button("HLS", () -> startTest(2));
        Button next = button("Далее", () -> startTest(selected<0?0:PlaybackOrder.channel(selected,3,true)));
        Button stop = button("Стоп", () -> { releasePlayer(); mode="idle"; report("Остановлено"); });
        Button memory = button("Память", () -> report("Измерение PSS"));
        for (Button b : new Button[]{clear,drm,hls,next,stop,memory}) buttons.addView(b,new LinearLayout.LayoutParams(0,-2,1));
        root.addView(buttons);
        Button auto = button("Автопереход: выкл.", () -> {});
        auto.setOnClickListener(v -> { sequence=!sequence; auto.setText(sequence?"Автопереход: вкл.":"Автопереход: выкл."); });
        root.addView(auto);
        status = new TextView(this); status.setTextColor(Color.WHITE); status.setTextSize(15);
        root.addView(status);
        surface = new PlayerView(this); surface.setUseController(true); surface.setFocusable(true);
        root.addView(surface,new LinearLayout.LayoutParams(-1,0,1));
        SafeInsets.apply(root);
        setContentView(root);
        root.requestApplyInsets();
        deviceInfo = inspectDevice();
        report("Выберите тест пультом. Только тестовые потоки Google и Apple; не телеканалы Кинопоиска.");
        clear.requestFocus();
    }
    private Button button(String text,Runnable action) {
        Button b = new Button(this); b.setText(text); b.setAllCaps(false); b.setFocusable(true);
        b.setOnClickListener(v -> action.run()); return b;
    }
    private String inspectDevice() {
        ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
        ((ActivityManager)getSystemService(ACTIVITY_SERVICE)).getMemoryInfo(info);
        String widevine = "не поддерживается";
        try {
            if (MediaDrm.isCryptoSchemeSupported(C.WIDEVINE_UUID)) {
                try (MediaDrm drm = new MediaDrm(C.WIDEVINE_UUID)) { widevine = drm.getPropertyString("securityLevel"); }
            }
        } catch (Exception e) { widevine = "ошибка: " + e.getClass().getSimpleName(); }
        return Build.MODEL + " | Android " + Build.VERSION.RELEASE + " | ABI " + String.join(",", Build.SUPPORTED_ABIS)
            + " | RAM " + info.totalMem/1048576 + " MiB | Widevine " + widevine;
    }
    private void report(String message) {
        Debug.MemoryInfo mem = new Debug.MemoryInfo(); Debug.getMemoryInfo(mem);
        String line = mode + " | " + message + " | PSS " + mem.getTotalPss()/1024 + " MiB";
        status.setText(deviceInfo + "\n" + line); Log.i(TAG,deviceInfo + " | " + line);
    }
    private void startTest(int index) {
        if(index<0||index>=DEMO_COUNT) return;
        remember(); ++selectionGeneration;
        selected=index; mode=index==0?"Clear":index==1?"Widevine":"HLS (демо)";
        try {
            if(player==null) player=new SinglePlayer(this,surface,new SinglePlayer.Events() {
                @Override public void status(String message) { report(message); }
                @Override public void ended() {
                    if(selected>=0) {
                        history.save("diagnostic",demoId(selected),0,-1,true,false);
                        persistHistory();
                    }
                    report("Воспроизведение завершено");
                    int next=PlaybackOrder.nextEpisode(selected,DEMO_COUNT);
                    int request=selectionGeneration;
                    if(sequence&&next>=0) surface.post(()-> {
                        if(player!=null&&sequence&&request==selectionGeneration) startTest(next);
                    });
                }
            });
            MediaItem.Builder item=new MediaItem.Builder()
                .setMediaId("demo-"+index)
                .setUri(index==0?CLEAR:index==1?DRM:HLS)
                .setMimeType(index==2?MimeTypes.APPLICATION_M3U8:MimeTypes.APPLICATION_MPD);
            if(index==1) item.setDrmConfiguration(new MediaItem.DrmConfiguration.Builder(C.WIDEVINE_UUID)
                .setLicenseUri(LICENSE).build());
            player.open(item.build(),history.get("diagnostic",demoId(index)));
        } catch(RuntimeException e) {
            releasePlayer(); report("Ошибка запуска: "+e.getClass().getSimpleName());
        }
    }
    private String demoId(int index) { return "demo-"+index; }
    private void persistHistory() {
        historyPrefs.edit().putString("positions",history.encode()).apply();
    }
    private void remember() {
        if(player!=null&&selected>=0&&player.hasRenderedFrame()&&!player.isLive()) {
            history.save("diagnostic",demoId(selected),player.position(),-1,false,false);
            persistHistory();
        }
    }
    private void releasePlayer() {
        ++selectionGeneration;
        if(player!=null) {remember(); player.close(); player=null;}
    }
    @Override protected void onPause() {
        if(player!=null) {releasePlayer(); mode="idle"; report("Остановлено при уходе с экрана");}
        super.onPause();
    }
    @Override protected void onStop() { releasePlayer(); super.onStop(); }
}

