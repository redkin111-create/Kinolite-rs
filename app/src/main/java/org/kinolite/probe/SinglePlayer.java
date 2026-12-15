package org.kinolite.probe;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;

/** One ExoPlayer per active screen. Main-thread only. Caller supplies an authorized item.
 * No URL discovery, DRM fallback, speculative requests or account credentials. */
@androidx.media3.common.util.UnstableApi
final class SinglePlayer implements Player.Listener {
    interface Events {
        void status(String message);
        void ended();
        default void state(int state,boolean playing) {}
    }
    private final ExoPlayer player;
    private final PlayerView view;
    private final Events events;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private boolean closed, active, firstFrame;
    private int retries, generation;
    private long started;
    private Runnable retry;
    SinglePlayer(Context context, PlayerView view, Events events) {
        this.view=view; this.events=events;
        DefaultLoadControl buffers=new DefaultLoadControl.Builder()
            .setBufferDurationsMs(5000,15000,1000,2000).build();
        player=new ExoPlayer.Builder(context).setLoadControl(buffers).build();
        player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
            .setMaxVideoSize(1280,720)
            .setPreferredAudioLanguage("ru")
            .setPreferredTextLanguage("ru").setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_TEXT,true).build());
        try {
            player.addListener(this); view.setPlayer(player);
        } catch(RuntimeException error) {
            player.removeListener(this); player.release(); throw error;
        }
    }
    void open(MediaItem item,long position) {openInternal(item,null,position);}
    void openTorrent(androidx.media3.exoplayer.source.MediaSource source,long position) {openInternal(null,source,position);}
    private void openInternal(MediaItem item,androidx.media3.exoplayer.source.MediaSource source,long position) {
        if(closed) throw new IllegalStateException("Player released");
        cancelRetry(); ++generation; active=false;
        player.stop(); player.clearMediaItems();
        retries=0; firstFrame=false; started=SystemClock.elapsedRealtime();
        active=true;
        if(source==null)player.setMediaItem(item);else player.setMediaSource(source);
        if(position>0) player.seekTo(position);
        player.prepare(); player.play();
        events.status("Подключение");
    }
    boolean isPlaying() {return active&&!closed&&player.isPlaying();}
    boolean wantsToPlay(){return active&&!closed&&player.getPlayWhenReady();}
    void setPlaying(boolean play){if(active&&!closed){if(play)player.play();else player.pause();}}
    void togglePause(){if(!active||closed)return;if(player.getPlayWhenReady())player.pause();else player.play();}
    void setAudioPreference(String language){if(!closed)player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon().setPreferredAudioLanguage(language.isEmpty()?null:language).build());}
    void setQuality(int width,int height){if(!closed)player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon().setMaxVideoSize(width,height).build());}
    Player tracksPlayer(){return player;}
    @Override public void onIsPlayingChanged(boolean playing){if(active&&!closed)events.state(player.getPlaybackState(),playing);}
    @Override public void onPlayWhenReadyChanged(boolean playWhenReady,int reason){if(active&&!closed)events.state(player.getPlaybackState(),player.isPlaying());}
    boolean hasRenderedFrame() { return active && !closed && firstFrame; }
    boolean isLive() { return active && !closed && player.isCurrentMediaItemLive(); }
    long position() {
        return active&&!closed ? PlaybackOrder.resumePosition(player.getCurrentPosition(),
            player.getDuration(),player.getPlaybackState()==Player.STATE_ENDED,player.isCurrentMediaItemLive()) : 0;
    }
    @Override public void onRenderedFirstFrame() {
        if(active&&!closed&&!firstFrame) {
            firstFrame=true;
            events.status("Первый кадр: "+(SystemClock.elapsedRealtime()-started)+" мс");
        }
    }
    @Override public void onPlaybackStateChanged(int state) {
        if(active&&!closed)events.state(state,player.isPlaying());
        if(active&&!closed&&state==Player.STATE_ENDED&&player.getPlaybackState()==Player.STATE_ENDED) {
            cancelRetry(); events.ended();
        }
    }
    @Override public void onPlayerError(PlaybackException error) {
        if(closed||!active) return;
        cancelRetry();
        int code=error.errorCode;
        boolean liveWindow=code==PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW;
        boolean recoverable=liveWindow||code==PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
            ||code==PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT;
        long delay=recoverable?PlaybackOrder.retryDelay(retries):-1;
        if(delay<0) {
            events.status("Ошибка: "+error.getErrorCodeName()); return;
        }
        retries++;
        final int request=generation;
        events.status("Повтор подключения "+retries+"/"+PlaybackOrder.MAX_RETRIES);
        retry=()-> {
            retry=null;
            if(closed||!active||request!=generation) return;
            if(liveWindow) player.seekToDefaultPosition();
            player.prepare(); // Keep the user's current playWhenReady, including changes while retry was pending.
        };
        handler.postDelayed(retry,delay);
    }
    private void cancelRetry() {
        if(retry!=null) {handler.removeCallbacks(retry); retry=null;}
    }
    void close() {
        if(closed) return;
        closed=true; active=false; ++generation; cancelRetry();
        player.removeListener(this);
        try { view.setPlayer(null); } finally { player.release(); }
    }
}
