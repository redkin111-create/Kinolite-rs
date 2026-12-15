package org.kinolite.probe;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.widget.Toast;
import androidx.media3.common.C;
import androidx.media3.common.Player;
import androidx.media3.ui.AspectRatioFrameLayout;
import androidx.media3.ui.PlayerView;
import androidx.media3.ui.TrackSelectionDialogBuilder;
import java.util.function.Supplier;

/** Shared VOD options; the screen retains player ownership and its lifecycle. */
@androidx.media3.common.util.UnstableApi
final class VodOptions {
    private final Activity activity;private final PlayerView view;private final Supplier<SinglePlayer> current;
    private Dialog modal;private boolean zoom;private int quality=720;private String audio;
    private final android.content.SharedPreferences prefs;
    VodOptions(Activity activity,PlayerView view,Supplier<SinglePlayer> current){this.activity=activity;this.view=view;this.current=current;
        prefs=activity.getSharedPreferences("vod_preferences_v1",android.content.Context.MODE_PRIVATE);
        quality=VodPolicy.quality(prefs.getInt("quality",720));zoom=prefs.getBoolean("zoom",false);audio=prefs.getString("audio","ru");
        if(!"ru".equals(audio)&&!"en".equals(audio))audio="";
    }
    void apply(){
        SinglePlayer p=current.get();if(p==null)return;
        p.setQuality(VodPolicy.width(quality),VodPolicy.height(quality));p.setAudioPreference(audio);
        view.setResizeMode(zoom?AspectRatioFrameLayout.RESIZE_MODE_ZOOM:AspectRatioFrameLayout.RESIZE_MODE_FIT);
    }
    void close(){Dialog d=modal;modal=null;if(d!=null)d.dismiss();}
    private void show(Dialog d){
        if(activity.isFinishing()||activity.isDestroyed()||current.get()==null)return;
        close();modal=d;
        d.setOnDismissListener(x->{if(modal==d)modal=null;});
        d.show();
    }
    void open(){
        SinglePlayer p=current.get();if(p==null)return;
        String[] actions={"Качество: "+(quality==0?"авто":quality+"p"),"Масштаб: "+(zoom?"заполнение":"вписать"),
            "Аудиодорожка","Субтитры","Назад на 10 секунд","Вперёд на 10 секунд","С начала","Предпочитаемый язык: "+(audio.equals("ru")?"русский":audio.equals("en")?"английский":"любой")};
        show(new AlertDialog.Builder(activity).setTitle("Настройки видео").setItems(actions,(d,i)->{
            if(current.get()==null)return;
            switch(i){
                case 0:qualityMenu();break;
                case 1:zoom=!zoom;prefs.edit().putBoolean("zoom",zoom).apply();apply();break;
                case 2:tracks(C.TRACK_TYPE_AUDIO);break;
                case 3:tracks(C.TRACK_TYPE_TEXT);break;
                case 4:seek(-10000);break;
                case 5:seek(10000);break;
                case 6:show(new AlertDialog.Builder(activity).setTitle("Начать видео сначала?")
                    .setNegativeButton("Отмена",null).setPositiveButton("С начала",(a,b)->{
                        SinglePlayer q=current.get();if(q!=null&&q.tracksPlayer().isCurrentMediaItemSeekable())q.tracksPlayer().seekTo(0);
                    }).create());break;
                case 7:audioMenu();break;
            }
        }).setNegativeButton("Закрыть",null).create());
    }
    boolean isOpen(){return modal!=null&&modal.isShowing();}
    void seek(long delta){
        SinglePlayer q=current.get();if(q==null)return;Player p=q.tracksPlayer();
        if(p.isCurrentMediaItemSeekable()&&!p.isCurrentMediaItemLive())p.seekTo(VodPolicy.seek(p.getCurrentPosition(),p.getDuration(),delta));
        else Toast.makeText(activity,"Перемотка пока недоступна",Toast.LENGTH_SHORT).show();
    }
    private void qualityMenu(){
        int[] values={480,720,1080,2160,0};int selected=1;for(int i=0;i<values.length;i++)if(quality==values[i])selected=i;
        show(new AlertDialog.Builder(activity).setTitle("Максимальное качество дорожки")
            .setSingleChoiceItems(new String[]{"До 480p","До 720p","До 1080p","До 2160p","Авто"},selected,(d,i)->{quality=values[i];prefs.edit().putInt("quality",quality).apply();apply();d.dismiss();})
            .setNegativeButton("Отмена",null).create());
    }
    private void audioMenu(){
        String[] values={"","ru","en"};int selected=audio.equals("ru")?1:audio.equals("en")?2:0;
        show(new AlertDialog.Builder(activity).setTitle("Предпочитаемый язык дорожки")
            .setSingleChoiceItems(new String[]{"Любой","Русский","Английский"},selected,(d,i)->{
                audio=values[i];prefs.edit().putString("audio",audio).apply();SinglePlayer p=current.get();if(p!=null)p.setAudioPreference(audio);d.dismiss();
            }).setNegativeButton("Отмена",null).create());
    }
    private void tracks(int type){
        SinglePlayer p=current.get();if(p==null)return;
        try{show(new TrackSelectionDialogBuilder(activity,type==C.TRACK_TYPE_AUDIO?"Аудиодорожка":"Субтитры",p.tracksPlayer(),type)
            .setShowDisableOption(type==C.TRACK_TYPE_TEXT).build());}
        catch(RuntimeException e){Toast.makeText(activity,"Дорожки пока недоступны",Toast.LENGTH_SHORT).show();}
    }
}
