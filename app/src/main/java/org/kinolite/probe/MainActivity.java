package org.kinolite.probe;

import android.app.Activity;
import android.app.ActivityManager;
import android.graphics.Color;
import android.media.MediaDrm;
import android.os.Build;
import android.os.Bundle;
import android.os.Debug;
import android.os.SystemClock;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.ui.PlayerView;

/** Public Media3 demonstration streams only. No account data or Kinopoisk endpoints. */
@androidx.media3.common.util.UnstableApi
public final class MainActivity extends Activity {
    private static final String TAG = "KinoLiteProbe";
    private static final String CLEAR = "https://storage.googleapis.com/wvmedia/clear/h264/tears/tears.mpd";
    private static final String DRM = "https://storage.googleapis.com/wvmedia/cenc/h264/tears/tears.mpd";
    private static final String LICENSE = "https://proxy.uat.widevine.com/proxy?video_id=2015_tears&provider=widevine_test";
    private PlayerView surface;
    private TextView status;
    private ExoPlayer player;
    private long started;
    private String mode = "idle";
    private String deviceInfo;
    private boolean firstFrame;
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(24,16,24,16);
        root.setBackgroundColor(Color.rgb(17,23,29));
        TextView header = new TextView(this);
        header.setText("KinoLite RS / тест телевизора"); header.setTextColor(Color.WHITE); header.setTextSize(22);
        root.addView(header);
        LinearLayout buttons = new LinearLayout(this);
        buttons.setGravity(Gravity.CENTER_VERTICAL);
        Button clear = button("Без DRM", () -> play(false));
        Button drm = button("Widevine", () -> play(true));
        Button stop = button("Стоп", () -> { releasePlayer(); report("Остановлено"); });
        Button memory = button("Память", () -> report("Измерение PSS"));
        for (Button b : new Button[]{clear,drm,stop,memory}) buttons.addView(b,new LinearLayout.LayoutParams(0,-2,1));
        root.addView(buttons);
        status = new TextView(this); status.setTextColor(Color.WHITE); status.setTextSize(15);
        root.addView(status);
        surface = new PlayerView(this); surface.setUseController(false); surface.setFocusable(false);
        root.addView(surface,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(root);
        deviceInfo = inspectDevice();
        report("Выберите тест пультом. Используются открытые тестовые потоки Google.");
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
    private void play(boolean protectedStream) {
        releasePlayer(); mode = protectedStream ? "Widevine" : "Clear"; firstFrame = false;
        started = SystemClock.elapsedRealtime();
        report("Подключение");
        try {
            DefaultLoadControl buffers = new DefaultLoadControl.Builder()
                .setBufferDurationsMs(5000,15000,1000,2000).build();
            player = new ExoPlayer.Builder(this).setLoadControl(buffers).build();
            player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon().setMaxVideoSize(1280,720).build());
            surface.setPlayer(player);
            MediaItem.Builder item = new MediaItem.Builder().setUri(protectedStream ? DRM : CLEAR).setMimeType(MimeTypes.APPLICATION_MPD);
            if(protectedStream) item.setDrmConfiguration(new MediaItem.DrmConfiguration.Builder(C.WIDEVINE_UUID).setLicenseUri(LICENSE).build());
            player.addListener(new Player.Listener() {
                @Override public void onRenderedFirstFrame() {
                    if (!firstFrame) { firstFrame = true; report("Первый кадр: " + (SystemClock.elapsedRealtime()-started) + " мс"); }
                }
                @Override public void onPlayerError(PlaybackException error) { report("Ошибка: " + error.getErrorCodeName()); }
                @Override public void onPlaybackStateChanged(int state) {
                    if(state==Player.STATE_ENDED) report("Воспроизведение завершено");
                }
            });
            player.setMediaItem(item.build()); player.prepare(); player.play();
        } catch(RuntimeException e) { releasePlayer(); report("Ошибка запуска: " + e.getClass().getSimpleName()); }
    }
    private void releasePlayer() {
        if(player != null) { surface.setPlayer(null); player.release(); player=null; }
    }
    @Override protected void onStop() { releasePlayer(); super.onStop(); }
}
