package org.kinolite.probe;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.media3.common.MediaItem;
import androidx.media3.ui.PlayerView;

@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
public final class CinemaPlayerActivity extends Activity {
    private SinglePlayer player;private VodOptions options;private PlayerView view;private TextView status;private LinearLayout top;
    private String id,title,url,credit;private long resume;
    private boolean completed;
    private final android.os.Handler ui=new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable saveTick=new Runnable(){public void run(){if(player!=null){try{checkpoint();}catch(RuntimeException ignored){}ui.postDelayed(this,30000);}}};
    @Override public void onCreate(Bundle state){
        super.onCreate(state);id=getIntent().getStringExtra("id");title=getIntent().getStringExtra("title");
        url=getIntent().getStringExtra("url");credit=getIntent().getStringExtra("credit");
        try{if(id==null||!id.matches("(Q[1-9][0-9]{0,15}|open:[a-z0-9:]{1,64})")||!"upload.wikimedia.org".equals(PlaylistInput.sourceUri(url).getHost())){finish();return;}}
        catch(RuntimeException e){finish();return;}
        resume=state==null?history().get("cinema",id):state.getLong("resume");
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if(Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(false);
        FrameLayout root=new FrameLayout(this);root.setBackgroundColor(Color.BLACK);
        view=new PlayerView(this);view.setUseController(true);view.setControllerShowTimeoutMs(4000);view.setFocusable(true);view.setFocusableInTouchMode(true);
        root.addView(view,new FrameLayout.LayoutParams(-1,-1));options=new VodOptions(this,view,()->player);
        top=new LinearLayout(this);top.setGravity(Gravity.CENTER_VERTICAL);top.setBackgroundColor(0xe611171d);top.setPadding(TvUi.dp(this,10),0,TvUi.dp(this,10),0);
        TextView name=TvUi.label(this,title==null?"Кино":title,17,Color.WHITE);name.setSingleLine(true);name.setEllipsize(android.text.TextUtils.TruncateAt.END);top.addView(name,new LinearLayout.LayoutParams(0,-2,1));
        android.widget.Button source=TvUi.button(this,"Источник");source.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Автор и лицензия").setMessage(credit).setPositiveButton("Закрыть",null).show());
        top.addView(source,new LinearLayout.LayoutParams(TvUi.dp(this,100),TvUi.dp(this,40)));
        android.widget.Button settings=TvUi.button(this,"Настройки");settings.setOnClickListener(v->options.open());top.addView(settings,new LinearLayout.LayoutParams(TvUi.dp(this,116),TvUi.dp(this,40)));
        android.widget.Button back=TvUi.button(this,"Назад");back.setOnClickListener(v->finish());top.addView(back,new LinearLayout.LayoutParams(TvUi.dp(this,82),TvUi.dp(this,40)));
        root.addView(top,new FrameLayout.LayoutParams(-1,TvUi.dp(this,44),Gravity.TOP));
        status=TvUi.label(this,"Подключение…",16,Color.WHITE);status.setGravity(Gravity.CENTER);
        root.addView(status,new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER));
        view.setControllerVisibilityListener((PlayerView.ControllerVisibilityListener)visibility->top.setVisibility(visibility));
        SafeInsets.apply(top);setContentView(root);view.requestFocus();immersive();
    }
    private ResumeHistory history(){return ResumeHistory.decode(getSharedPreferences("cinema_history",MODE_PRIVATE).getString("positions",""));}
    private void save(long position){if(id==null)return;ResumeHistory h=history();h.save("cinema",id,position,-1,false,false);getSharedPreferences("cinema_history",MODE_PRIVATE).edit().putString("positions",h.encode()).apply();}
    private void immersive(){
        if(Build.VERSION.SDK_INT>=30){WindowInsetsController c=getWindow().getInsetsController();if(c!=null){c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);c.hide(WindowInsets.Type.systemBars());}}
        else getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }
    @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);if(focus)immersive();}
    @Override protected void onResume(){
        super.onResume();if(isFinishing()||view==null)return;immersive();
        if(player==null)try{
            player=new SinglePlayer(this,view,new SinglePlayer.Events(){
                public void status(String message){if(message.startsWith("Первый кадр"))status.setVisibility(View.GONE);else{status.setText(message);status.setVisibility(View.VISIBLE);}}
                public void ended(){completed=true;resume=0;try{save(0);}catch(RuntimeException ignored){}status.setText("Просмотр завершён");status.setVisibility(View.VISIBLE);}
                public void state(int state,boolean playing){if(state==androidx.media3.common.Player.STATE_BUFFERING){status.setText("Буферизация…");status.setVisibility(View.VISIBLE);}else if(state==androidx.media3.common.Player.STATE_READY&&player!=null&&player.hasRenderedFrame())status.setVisibility(View.GONE);}
            });
            options.apply();
            completed=false;player.open(new MediaItem.Builder().setMediaId(id).setUri(url).build(),resume);
            ui.removeCallbacks(saveTick);ui.postDelayed(saveTick,30000);
        }catch(RuntimeException e){status.setText("Не удалось открыть видео");status.setVisibility(View.VISIBLE);}
    }
    @Override public boolean dispatchKeyEvent(android.view.KeyEvent event){
        if(player!=null&&options!=null&&!options.isOpen()){
            int k=event.getKeyCode();
            if(k==android.view.KeyEvent.KEYCODE_MENU||k==android.view.KeyEvent.KEYCODE_MEDIA_REWIND||k==android.view.KeyEvent.KEYCODE_MEDIA_FAST_FORWARD){
                if(event.getAction()==android.view.KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0){
                    if(k==android.view.KeyEvent.KEYCODE_MENU)options.open();else options.seek(k==android.view.KeyEvent.KEYCODE_MEDIA_REWIND?-10000:10000);
                }return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }
    private void checkpoint(){
        if(player!=null&&(completed||player.hasRenderedFrame())){resume=completed?0:player.position();save(resume);}
    }
    private void release(){
        ui.removeCallbacks(saveTick);if(options!=null)options.close();
        if(player!=null){SinglePlayer old=player;try{checkpoint();}catch(RuntimeException ignored){}finally{player=null;old.close();}}
    }
    @Override protected void onPause(){try{release();}finally{super.onPause();}}
    @Override protected void onStop(){try{release();}finally{super.onStop();}}
    @Override protected void onSaveInstanceState(Bundle out){out.putLong("resume",completed?0:player==null||!player.hasRenderedFrame()?resume:player.position());super.onSaveInstanceState(out);}
}
