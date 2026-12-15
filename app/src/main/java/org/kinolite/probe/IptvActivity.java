package org.kinolite.probe;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import androidx.media3.ui.AspectRatioFrameLayout;
import androidx.media3.ui.PlayerView;
import androidx.media3.ui.TrackSelectionDialogBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Fullscreen IPTV; one player, overlays only, no network catalogue refresh on playback. */
@androidx.annotation.OptIn(markerClass = androidx.media3.common.util.UnstableApi.class)
public final class IptvActivity extends Activity {
    private SinglePlayer player;
    private PlayerView surface;
    private FrameLayout root,chrome,drawerLayer;
    private LinearLayout drawer;
    private TextView title,detail,busy,guide;
    private Button pauseButton,channelButton;
    private ListView channelList;
    private String id,group,query;
    private List<CatalogSnapshot.Item> all=new ArrayList<>(),channels=new ArrayList<>();
    private boolean forceHls,zoom,drawerOpen,started,failed,favoritesOnly,federalOnly;
    private java.util.Map<String,String> channelKeys=java.util.Collections.emptyMap();
    private int quality=720,guideGeneration;
    private Future<?> guideTask;
    private Dialog modal;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final Runnable hide=()->{if(started&&!drawerOpen&&modal==null&&player!=null&&player.isPlaying())hideControls();};
    private final ThreadPoolExecutor guideWorker=new ThreadPoolExecutor(1,1,5,TimeUnit.SECONDS,new LinkedBlockingQueue<>());

    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        id=saved==null?getIntent().getStringExtra("channel_id"):saved.getString("channel_id");
        group=saved==null?getIntent().getStringExtra("channel_group"):saved.getString("channel_group");
        query=saved==null?getIntent().getStringExtra("channel_query"):saved.getString("channel_query");
        forceHls=saved!=null&&saved.getBoolean("force_hls");
        zoom=saved==null?getPreferences(MODE_PRIVATE).getBoolean("zoom",false):saved.getBoolean("zoom");
        quality=saved==null?getPreferences(MODE_PRIVATE).getInt("quality",720):saved.getInt("quality",720);
        if(quality!=480&&quality!=720&&quality!=1080&&quality!=0)quality=720;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if(Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(false);
        guideWorker.allowCoreThreadTimeOut(true);

        CatalogSnapshot snapshot=CatalogSnapshot.parse(NativeCore.catalog(NativeCore.CHANNELS,"",""),NativeCore.CHANNELS);
        if("ok".equals(snapshot.status))all=new ArrayList<>(snapshot.items);
        favoritesOnly=saved==null?getIntent().getBooleanExtra("favoritesOnly",false):saved.getBoolean("favoritesOnly",false);
        federalOnly=saved==null?getIntent().getBooleanExtra("federalOnly",false):saved.getBoolean("federalOnly",false);FederalTv.sort(all);
        channelKeys=ChannelPins.unique(all);
        java.util.List<CatalogSnapshot.Item> selection=new ArrayList<>(all);
        if(favoritesOnly){
            java.util.Set<String> pins=ChannelPins.ids(channelKeys,ChannelPreferences.favorites(this));
            selection.removeIf(item->!pins.contains(item.id));
            if(ChannelNavigation.index(selection,id)<0){favoritesOnly=false;selection=new ArrayList<>(all);}
        }
        if(federalOnly){selection.removeIf(item->FederalTv.rank(item.title)<0);if(ChannelNavigation.index(selection,id)<0){federalOnly=false;selection=new ArrayList<>(all);}}
        channels=ChannelNavigation.select(selection,group,query,id);
        root=new FrameLayout(this);root.setBackgroundColor(Color.BLACK);
        surface=new PlayerView(this);surface.setUseController(false);
        surface.setResizeMode(zoom?AspectRatioFrameLayout.RESIZE_MODE_ZOOM:AspectRatioFrameLayout.RESIZE_MODE_FIT);
        surface.setFocusable(true);surface.setFocusableInTouchMode(true);
        surface.setOnClickListener(v->{if(drawerOpen)closeDrawer();else if(chrome.getVisibility()==View.VISIBLE)hideControls();else showControls(true);});
        root.addView(surface,new FrameLayout.LayoutParams(-1,-1));

        busy=TvUi.label(this,"Подключение…",16,Color.WHITE);
        busy.setGravity(Gravity.CENTER);busy.setPadding(dp(16),dp(10),dp(16),dp(10));
        busy.setBackground(TvUi.shape(this,0xe5232c35,Color.TRANSPARENT));
        FrameLayout.LayoutParams bp=new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER);
        bp.setMargins(dp(24),dp(12),dp(24),dp(12));root.addView(busy,bp);

        chrome=new FrameLayout(this);root.addView(chrome,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout top=new LinearLayout(this);top.setOrientation(LinearLayout.VERTICAL);
        top.setPadding(dp(16),dp(10),dp(16),dp(10));top.setBackgroundColor(0xe611171d);
        LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);
        title=TvUi.label(this,"Телеканал",21,Color.WHITE);title.setSingleLine(true);title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        title.setTypeface(android.graphics.Typeface.DEFAULT,android.graphics.Typeface.BOLD);
        header.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        Button back=TvUi.button(this,"Закрыть");back.setOnClickListener(v->finishViewing());
        header.addView(back,new LinearLayout.LayoutParams(dp(96),dp(38)));
        top.addView(header);
        detail=TvUi.label(this,"Эфир",13,TvUi.MUTED);top.addView(detail);
        guide=TvUi.label(this,"",14,Color.WHITE);guide.setMaxLines(3);guide.setVisibility(View.GONE);top.addView(guide);
        chrome.addView(top,new FrameLayout.LayoutParams(-1,-2,Gravity.TOP));

        LinearLayout bottom=new LinearLayout(this);bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setPadding(dp(12),dp(8),dp(12),dp(8));bottom.setBackgroundColor(0xe611171d);
        LinearLayout buttons=new LinearLayout(this);
        button(buttons,"‹ Канал",()->step(false));
        pauseButton=button(buttons,"Пауза",()->{if(player!=null)player.togglePause();showControls(false);});
        button(buttons,"Канал ›",()->step(true));
        channelButton=button(buttons,"Список",this::openDrawer);
        button(buttons,"Программа",this::showGuide);
        button(buttons,"Настройки",this::options);
        bottom.addView(buttons,new LinearLayout.LayoutParams(-1,dp(46)));
        TextView hint=TvUi.label(this,"← / →  Каналы     ↑  Список     OK  Управление",12,TvUi.MUTED);
        hint.setGravity(Gravity.CENTER);bottom.addView(hint);
        chrome.addView(bottom,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
        SafeInsets.apply(chrome);

        drawerLayer=new FrameLayout(this);drawerLayer.setVisibility(View.GONE);
        root.addView(drawerLayer,new FrameLayout.LayoutParams(-1,-1));
        View shade=new View(this);shade.setBackgroundColor(0x60000000);shade.setOnClickListener(v->closeDrawer());
        drawerLayer.addView(shade,new FrameLayout.LayoutParams(-1,-1));
        drawer=new LinearLayout(this);drawer.setOrientation(LinearLayout.VERTICAL);
        drawer.setBackgroundColor(TvUi.BG);drawer.setPadding(dp(12),dp(10),dp(12),dp(10));drawer.setClickable(true);
        int width=Math.min(dp(380),Math.max(dp(240),getResources().getDisplayMetrics().widthPixels*2/3));
        drawerLayer.addView(drawer,new FrameLayout.LayoutParams(width,-1,Gravity.END));
        TextView drawerTitle=TvUi.label(this,"Телеканалы",20,Color.WHITE);drawer.addView(drawerTitle);
        LinearLayout drawerActions=new LinearLayout(this);
        Button done=button(drawerActions,"Назад",this::closeDrawer);
        button(drawerActions,"Все каналы",()->{group=null;query="";favoritesOnly=false;federalOnly=false;channels=new ArrayList<>(all);updateChannel();refreshDrawer();});
        drawer.addView(drawerActions,new LinearLayout.LayoutParams(-1,dp(42)));
        channelList=new ListView(this);channelList.setItemsCanFocus(false);channelList.setChoiceMode(ListView.CHOICE_MODE_SINGLE);
        channelList.setSelector(TvUi.shape(this,0xff26483f,TvUi.ACCENT));
        channelList.setOnItemClickListener((parent,v,pos,rowId)->{if(pos>=0&&pos<channels.size()){select(channels.get(pos).id);closeDrawer();}});
        drawer.addView(channelList,new LinearLayout.LayoutParams(-1,0,1));SafeInsets.apply(drawerLayer);
        setContentView(root);updateChannel();surface.requestFocus();immersive();
    }
    private int dp(int value){return TvUi.dp(this,value);}
    private Button button(LinearLayout bar,String label,Runnable action){
        Button b=TvUi.button(this,label);b.setSingleLine(true);b.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);lp.setMargins(dp(2),0,dp(2),0);
        bar.addView(b,lp);b.setOnClickListener(v->{action.run();scheduleHide();});return b;
    }
    private void immersive(){
        if(Build.VERSION.SDK_INT>=30){
            WindowInsetsController c=getWindow().getInsetsController();
            if(c!=null){c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);c.hide(WindowInsets.Type.systemBars());}
        }else getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }
    @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);if(focus)immersive();}
    @Override protected void onResume(){super.onResume();started=true;immersive();if(player==null)open();}
    private void scheduleHide(){
        ui.removeCallbacks(hide);
        if(started&&chrome.getVisibility()==View.VISIBLE&&!drawerOpen&&modal==null&&player!=null&&player.isPlaying()&&!failed&&guide.getVisibility()!=View.VISIBLE)ui.postDelayed(hide,4000);
    }
    private void showControls(boolean focus){
        if(drawerOpen)return;chrome.setVisibility(View.VISIBLE);
        if(focus)pauseButton.requestFocus();scheduleHide();
    }
    private void hideControls(){
        ui.removeCallbacks(hide);cancelGuide();chrome.setVisibility(View.GONE);surface.requestFocus();
    }
    private void updateChannel(){
        int index=ChannelNavigation.index(channels,id);
        CatalogSnapshot.Item item=index>=0?channels.get(index):null;
        title.setText(item==null?"Телеканал":(index+1)+"  "+item.title);
        detail.setText(item==null?"Эфир":"Эфир  •  "+(item.group.isEmpty()?"Телеканалы":item.group)+"  •  "+(index+1)+"/"+channels.size());
        Intent result=new Intent().putExtra("channel_id",id);setResult(RESULT_OK,result);
    }
    private void select(String next){
        if(next==null){displayStatus("Список изменился. Вернитесь к каналам.",true);return;}
        if(next.equals(id)&&player!=null&&!failed){showControls(false);return;}
        cancelGuide();id=next;forceHls=false;updateChannel();open();
    }
    private void step(boolean forward){
        String next=ChannelNavigation.adjacent(channels,id,forward);
        if(next==null)next=NativeCore.adjacent(id,forward);
        select(next);
    }
    private void refreshDrawer(){
        channelList.setAdapter(TvUi.channels(this,new ArrayList<>(channels),ChannelPins.ids(channelKeys,ChannelPreferences.favorites(this))));
        int i=ChannelNavigation.index(channels,id);channelList.requestFocus();
        if(i>=0){channelList.setItemChecked(i,true);channelList.setSelection(i);}
    }
    private void openDrawer(){
        ui.removeCallbacks(hide);drawerOpen=true;chrome.setVisibility(View.GONE);drawerLayer.setVisibility(View.VISIBLE);refreshDrawer();
    }
    private void closeDrawer(){
        drawerOpen=false;drawerLayer.setVisibility(View.GONE);showControls(false);channelButton.requestFocus();
    }
    private void displayStatus(String message,boolean error){
        failed=error;busy.setText(message);busy.setVisibility(View.VISIBLE);
        if(error){showControls(true);busy.setText(message+"\nНастройки → переподключиться или веб-эфир");}
    }
    private void open(){
        failed=false;String url=NativeCore.stream(id);
        if(url==null){release();displayStatus("Канал недоступен. Вернитесь к списку.",true);return;}
        try{
            if(player==null)player=new SinglePlayer(this,surface,new SinglePlayer.Events(){
                @Override public void status(String text){
                    if(text.startsWith("Первый кадр")){failed=false;busy.setVisibility(View.GONE);ChannelPreferences.remember(IptvActivity.this,channelKeys.get(id));scheduleHide();}
                    else displayStatus(text,text.startsWith("Ошибка"));
                }
                @Override public void ended(){displayStatus("Трансляция завершилась. Переподключитесь.",true);}
                @Override public void state(int state,boolean playing){
                    if(!started)return;
                    pauseButton.setText(player!=null&&player.wantsToPlay()?"Пауза":"Продолжить");
                    if(state==Player.STATE_BUFFERING&&!failed){busy.setText("Буферизация…");busy.setVisibility(View.VISIBLE);}
                    if(state==Player.STATE_READY&&!failed)busy.setVisibility(View.GONE);
                    if(playing)scheduleHide();else if(state==Player.STATE_READY&&!drawerOpen)showControls(false);
                }
            });
            player.setQuality(quality==0?Integer.MAX_VALUE:quality==480?854:quality==720?1280:1920,quality==0?Integer.MAX_VALUE:quality);
            MediaItem.Builder item=new MediaItem.Builder().setMediaId(id).setUri(url);
            if(forceHls)item.setMimeType(androidx.media3.common.MimeTypes.APPLICATION_M3U8);
            displayStatus("Подключение…",false);player.open(item.build(),0);showControls(false);
        }catch(RuntimeException e){release();displayStatus("Не удалось запустить канал",true);}
    }
    private void cancelGuide(){
        ++guideGeneration;if(guideTask!=null){guideTask.cancel(true);guideTask=null;}guideWorker.purge();guide.setVisibility(View.GONE);
    }
    private void showGuide(){
        if(guide.getVisibility()==View.VISIBLE){cancelGuide();return;}
        cancelGuide();int request=guideGeneration;String selected=id;
        guide.setVisibility(View.VISIBLE);guide.setText("Загрузка программы…");
        guideTask=guideWorker.submit(()->{
            String result=XmltvSource.describe(getApplicationContext(),selected);
            runOnUiThread(()->{if(started&&!isDestroyed()&&request==guideGeneration)guide.setText(result);});
        });
        ui.removeCallbacks(hide);
    }
    private void showDialog(Dialog d){
        ui.removeCallbacks(hide);modal=d;
        d.setOnDismissListener(v->{if(modal==d)modal=null;if(started){immersive();scheduleHide();}});
        d.show();
    }
    private void options(){
        int at=ChannelNavigation.index(channels,id);CatalogSnapshot.Item current=at>=0?channels.get(at):null;
        String website=current==null?null:OfficialLivePages.website(current.title);
        String[] items={"Качество: "+(quality==0?"авто":quality+"p"),"Масштаб: "+(zoom?"заполнение":"по размеру экрана"),
            "Аудиодорожка","Субтитры","Переподключиться","Формат: "+(forceHls?"HLS":"авто"),"Веб-эфир канала"};
        AlertDialog d=new AlertDialog.Builder(this).setTitle("Настройки воспроизведения").setItems(items,(dialog,i)->{
            if(i==0)qualityMenu();
            else if(i==1){zoom=!zoom;getPreferences(MODE_PRIVATE).edit().putBoolean("zoom",zoom).apply();surface.setResizeMode(zoom?AspectRatioFrameLayout.RESIZE_MODE_ZOOM:AspectRatioFrameLayout.RESIZE_MODE_FIT);}
            else if(i==2||i==3)trackMenu(i==2?C.TRACK_TYPE_AUDIO:C.TRACK_TYPE_TEXT);
            else if(i==4)open();
            else if(i==5){forceHls=!forceHls;open();}
            else if(website!=null)OfficialLivePages.openPage(this,current.title,website);
            else android.widget.Toast.makeText(this,"Нет проверенной веб-страницы этого канала",android.widget.Toast.LENGTH_SHORT).show();
        }).create();showDialog(d);
    }
    private void qualityMenu(){
        int[] values={480,720,1080,0};int selected=0;for(int i=0;i<values.length;i++)if(quality==values[i])selected=i;
        AlertDialog d=new AlertDialog.Builder(this).setTitle("Максимальное качество").setSingleChoiceItems(
            new String[]{"До 480p","До 720p (экономный режим)","До 1080p","Авто, без ограничения"},selected,(dialog,i)->{
                quality=values[i];getPreferences(MODE_PRIVATE).edit().putInt("quality",quality).apply();
                if(player!=null)player.setQuality(quality==0?Integer.MAX_VALUE:quality==480?854:quality==720?1280:1920,quality==0?Integer.MAX_VALUE:quality);
                dialog.dismiss();
            }).setNegativeButton("Отмена",null).create();showDialog(d);
    }
    private void trackMenu(int type){
        if(player==null)return;
        try{
            Dialog d=new TrackSelectionDialogBuilder(this,type==C.TRACK_TYPE_AUDIO?"Аудиодорожка":"Субтитры",player.tracksPlayer(),type)
                .setShowDisableOption(type==C.TRACK_TYPE_TEXT).build();
            showDialog(d);
        }catch(RuntimeException e){android.widget.Toast.makeText(this,"Дорожки пока недоступны",android.widget.Toast.LENGTH_SHORT).show();}
    }
    @Override public boolean dispatchKeyEvent(KeyEvent event){
        int k=event.getKeyCode();
        if(k==KeyEvent.KEYCODE_CHANNEL_UP||k==KeyEvent.KEYCODE_CHANNEL_DOWN){
            if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0)step(k==KeyEvent.KEYCODE_CHANNEL_UP);return true;
        }
        if(!drawerOpen&&modal==null&&(chrome.getVisibility()!=View.VISIBLE||surface.hasFocus())){
            if(k==KeyEvent.KEYCODE_DPAD_LEFT||k==KeyEvent.KEYCODE_DPAD_RIGHT||k==KeyEvent.KEYCODE_DPAD_UP||k==KeyEvent.KEYCODE_DPAD_DOWN||
               k==KeyEvent.KEYCODE_DPAD_CENTER||k==KeyEvent.KEYCODE_ENTER){
                if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0){
                    if(k==KeyEvent.KEYCODE_DPAD_LEFT||k==KeyEvent.KEYCODE_DPAD_RIGHT)step(k==KeyEvent.KEYCODE_DPAD_RIGHT);
                    else if(k==KeyEvent.KEYCODE_DPAD_UP)openDrawer();else showControls(true);
                }return true;
            }
        }
        if(!drawerOpen&&modal==null&&(k==KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE||k==KeyEvent.KEYCODE_MEDIA_PLAY||k==KeyEvent.KEYCODE_MEDIA_PAUSE)){
            if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0&&player!=null){
                if(k==KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)player.togglePause();else player.setPlaying(k==KeyEvent.KEYCODE_MEDIA_PLAY);
                showControls(false);
            }return true;
        }
        if(event.getAction()==KeyEvent.ACTION_DOWN&&chrome.getVisibility()==View.VISIBLE)scheduleHide();
        return super.dispatchKeyEvent(event);
    }
    private void finishViewing(){updateChannel();finish();}
    @Override public void onBackPressed(){
        if(drawerOpen){closeDrawer();return;}
        if(guide.getVisibility()==View.VISIBLE){cancelGuide();scheduleHide();return;}
        if(chrome.getVisibility()==View.VISIBLE&&!failed){hideControls();return;}
        finishViewing();
    }
    @Override protected void onSaveInstanceState(Bundle out){
        out.putString("channel_id",id);out.putString("channel_group",group);out.putString("channel_query",query);
        out.putBoolean("favoritesOnly",favoritesOnly);out.putBoolean("federalOnly",federalOnly);out.putBoolean("force_hls",forceHls);out.putBoolean("zoom",zoom);out.putInt("quality",quality);super.onSaveInstanceState(out);
    }
    private void release(){ui.removeCallbacks(hide);if(player!=null){SinglePlayer old=player;player=null;old.close();}}
    @Override protected void onPause(){
        started=false;try{if(modal!=null){Dialog d=modal;modal=null;d.dismiss();}cancelGuide();release();}
        finally{super.onPause();}
    }
    @Override protected void onStop(){try{release();}finally{super.onStop();}}
    @Override protected void onDestroy(){ui.removeCallbacksAndMessages(null);guideWorker.shutdownNow();super.onDestroy();}
}
