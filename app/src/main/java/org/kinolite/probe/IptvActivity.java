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
    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        id=getIntent().getStringExtra("channel_id");
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.BLACK);
        status=new TextView(this); status.setTextColor(Color.WHITE);
        root.addView(status);
        surface=new PlayerView(this);
        surface.setUseController(true); surface.setFocusable(true);
        root.addView(surface,new LinearLayout.LayoutParams(-1,0,1));
        SafeInsets.apply(root); setContentView(root); surface.requestFocus();
    }
    @Override protected void onResume() {
        super.onResume();
        if(player!=null) return;
        String url=NativeCore.stream(id);
        if(url==null) { status.setText("Канал недоступен. Импортируйте плейлист повторно."); return; }
        try {
            player=new SinglePlayer(this,surface,new SinglePlayer.Events() {
                @Override public void status(String text) { status.setText(text); }
                @Override public void ended() { status.setText("Трансляция завершена"); }
            });
            player.open(new MediaItem.Builder().setMediaId(id).setUri(url).build(),0);
        } catch(RuntimeException e) {
            release(); status.setText("Не удалось запустить канал");
        }
    }
    private void release() {
        if(player!=null) { SinglePlayer old=player; player=null; old.close(); }
    }
    @Override protected void onPause() { try { release(); } finally { super.onPause(); } }
    @Override protected void onStop() { try { release(); } finally { super.onStop(); } }
}
