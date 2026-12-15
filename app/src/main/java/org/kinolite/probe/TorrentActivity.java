package org.kinolite.probe;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.media3.ui.PlayerView;
import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.json.JSONArray;
import org.json.JSONObject;

/** Explicit foreground-only torrent playback; never starts a download on launch. */
@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
public final class TorrentActivity extends Activity {
    private static final int PICK=720,PICK_ARCHIVE=721,PICK_LINK=722,MAX_META=1024*1024;
    private static final long MAX_SIZE=2L*1024*1024*1024;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private Future<?> input;
    private long session;
    private int generation;
    private boolean active,choosing,playing,launchConsumed,ended,switching,autoNext;
    private byte[] currentDescriptor;
    private MagnetInput currentMagnet;
    private java.util.List<TorrentFileOrder.Entry> currentFiles=java.util.Collections.emptyList();
    private int requestedNext=-1;
    private Runnable pendingSwitch,deferredInput;
    private AlertDialog nextDialog;
    private String nativeDetail="";
    private String descriptorId,historyId,fileKey,activeArchiveId,linkedSlot,linkedLabel;
    private int selectedFile=-1;
    private long lastSaved=-1;
    private static final long SAVE_INTERVAL_MS=30000L;
    private SinglePlayer player;
    private VodOptions options;private TextView playbackStatus;
    private PlayerView surface;
    private LinearLayout panel,top;
    private android.widget.ScrollView panelScroll;
    private TextView status,title;
    private Button pick,catalog,magnetButton,cancelLoad,linkedButton;
    private AlertDialog choice;
    private final Runnable poll=new Runnable(){public void run(){pollStatus();}};
    private final Runnable saveTick=new Runnable(){public void run(){if(active&&playing&&player!=null){try{saveProgress();}catch(RuntimeException ignored){}ui.postDelayed(this,SAVE_INTERVAL_MS);}}};
    @Override public void onCreate(Bundle state){
        super.onCreate(state);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        FrameLayout root=new FrameLayout(this);root.setBackgroundColor(Color.BLACK);
        surface=new PlayerView(this);surface.setUseController(true);surface.setControllerShowTimeoutMs(4000);
        surface.setFocusable(true);surface.setFocusableInTouchMode(true);surface.setVisibility(View.GONE);
        root.addView(surface,new FrameLayout.LayoutParams(-1,-1));
        options=new VodOptions(this,surface,()->player);
        playbackStatus=TvUi.label(this,"Подключение…",16,Color.WHITE);playbackStatus.setGravity(Gravity.CENTER);playbackStatus.setPadding(dp(14),dp(10),dp(14),dp(10));playbackStatus.setBackground(TvUi.shape(this,0xe5232c35,Color.TRANSPARENT));playbackStatus.setVisibility(View.GONE);root.addView(playbackStatus,new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER));
        panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setGravity(Gravity.CENTER);
        panel.setPadding(dp(20),dp(12),dp(20),dp(12));panel.setBackgroundColor(TvUi.BG);
        TextView heading=TvUi.label(this,"Торрент-воспроизведение",22,TvUi.ACCENT);heading.setGravity(Gravity.CENTER);panel.addView(heading);
        status=TvUi.label(this,"Выберите .torrent с видео, которое вы вправе распространять.\nДо 2 ГиБ на видео; большие сезоны — выбор отдельного файла. BitTorrent может отдавать фрагменты другим участникам.",15,Color.WHITE);
        status.setGravity(Gravity.CENTER);status.setPadding(0,dp(10),0,dp(10));panel.addView(status,new LinearLayout.LayoutParams(-1,-2));
        pick=TvUi.button(this,"Открыть .torrent");pick.setOnClickListener(v->chooseDescriptor());panel.addView(pick,new LinearLayout.LayoutParams(dp(220),dp(48)));
        linkedSlot=getIntent().getStringExtra("saved_torrent_key");linkedLabel=SavedTorrentKey.label(getIntent().getStringExtra("saved_torrent_label"));
        if(!SavedTorrentKey.valid(linkedSlot))linkedSlot=null;
        if(linkedSlot!=null){
            linkedButton=TvUi.button(this,"Мой источник");linkedButton.setOnClickListener(v->linkedMenu());
            panel.addView(linkedButton,new LinearLayout.LayoutParams(dp(220),dp(44)));
        }
        catalog=TvUi.button(this,"Поиск раздач");catalog.setOnClickListener(v->{if(session==0&&input==null&&!switching)startActivityForResult(new Intent(this,TorrentCatalogActivity.class),PICK_ARCHIVE);});
        panel.addView(catalog,new LinearLayout.LayoutParams(dp(220),dp(44)));
        magnetButton=TvUi.button(this,"Открыть magnet");magnetButton.setOnClickListener(v->chooseMagnet());
        panel.addView(magnetButton,new LinearLayout.LayoutParams(dp(220),dp(44)));
        cancelLoad=TvUi.button(this,"Отменить загрузку");cancelLoad.setVisibility(View.GONE);cancelLoad.setOnClickListener(v->fail("Загрузка отменена."));panel.addView(cancelLoad,new LinearLayout.LayoutParams(dp(220),dp(44)));
        autoNext=getPreferences(MODE_PRIVATE).getBoolean("autoNext",false);
        android.widget.CheckBox advance=new android.widget.CheckBox(this);advance.setText("Автопереход к следующей серии");advance.setTextColor(Color.WHITE);advance.setChecked(autoNext);
        advance.setOnCheckedChangeListener((b,on)->{autoNext=on;getPreferences(MODE_PRIVATE).edit().putBoolean("autoNext",on).apply();});panel.addView(advance);
        Button back=TvUi.button(this,"Назад");back.setOnClickListener(v->finish());panel.addView(back,new LinearLayout.LayoutParams(dp(220),dp(44)));
        panelScroll=new android.widget.ScrollView(this);panelScroll.setFillViewport(true);panelScroll.addView(panel,new android.widget.ScrollView.LayoutParams(-1,-2));
        root.addView(panelScroll,new FrameLayout.LayoutParams(-1,-1));SafeInsets.apply(panel);
        top=new LinearLayout(this);top.setGravity(Gravity.CENTER_VERTICAL);top.setBackgroundColor(0xe611171d);top.setPadding(dp(10),0,dp(10),0);
        title=TvUi.label(this,"Торрент",16,Color.WHITE);title.setSingleLine(true);title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        top.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        Button settings=TvUi.button(this,"Настройки");settings.setOnClickListener(v->options.open());top.addView(settings,new LinearLayout.LayoutParams(dp(116),dp(42)));
        Button close=TvUi.button(this,"Остановить");close.setOnClickListener(v->finish());top.addView(close,new LinearLayout.LayoutParams(dp(124),dp(42)));
        root.addView(top,new FrameLayout.LayoutParams(-1,dp(48),Gravity.TOP));SafeInsets.apply(top);top.setVisibility(View.GONE);
        surface.setControllerVisibilityListener((PlayerView.ControllerVisibilityListener)v->{if(playing)top.setVisibility(v);});
        setContentView(root);pick.requestFocus();
        launchConsumed=state!=null;
    }
    private void confirmArchive(String id){
        if(!active||isFinishing()||session!=0||input!=null)return;
        new AlertDialog.Builder(this).setTitle("Смотреть через торрент")
            .setMessage("Лицензия будет повторно проверена. BitTorrent может передавать фрагменты другим участникам; они могут видеть ваш IP. До 2 ГиБ на видео; большие сезоны — выбор отдельного файла.")
            .setNegativeButton("Отмена",null).setPositiveButton("Смотреть",(d,w)->readDescriptor(()->ArchiveTorrentIndex.descriptor(id),"Проверка открытой лицензии и загрузка .torrent…",id)).show();
    }
    private int dp(int value){return TvUi.dp(this,value);}
    private void linkedMenu(){
        if(!active||linkedSlot==null||session!=0||input!=null||switching)return;
        boolean present=SavedDescriptor.exists(this,linkedSlot);
        String[] choices=present?new String[]{"Смотреть сохранённый .torrent","Заменить файл","Удалить связь"}:new String[]{"Привязать свой .torrent"};
        new AlertDialog.Builder(this).setTitle("Мой разрешённый источник").setItems(choices,(d,i)->{
            if(present&&i==0){confirmLinked();return;}
            if(present&&i==2){
                new AlertDialog.Builder(this).setTitle("Удалить сохранённый файл?")
                    .setMessage("Удаляется только локальная связь с карточкой. Исходный файл пользователя не изменяется.")
                    .setNegativeButton("Отмена",null).setPositiveButton("Удалить",(a,b)->{
                        final int token=++generation;setSourceEnabled(false);status.setText("Удаление…");
                        input=worker.submit(()->{boolean ok=false;try{SavedDescriptor.clear(this,linkedSlot);ok=true;}catch(Exception ignored){}
                            final boolean success=ok;runOnUiThread(()->{
                                if(token!=generation||!active||isDestroyed())return;input=null;setSourceEnabled(true);
                                status.setText(success?"Связь удалена.":"Не удалось удалить сохранённый файл.");
                            });
                        });
                    }).show();return;
            }
            new AlertDialog.Builder(this).setTitle("Привязать разрешённый .torrent")
                .setMessage("Файл до 1 МиБ будет сохранён зашифрованным в приложении и связан с этой карточкой. До 24 карточек. Содержимое должно соответствовать выбранному произведению; приложение не подтверждает это автоматически. Вы должны иметь право использовать и распространять материал. После выбора начнётся P2P-сеанс, участники могут видеть ваш IP.")
                .setNegativeButton("Отмена",null).setPositiveButton("Выбрать файл",(a,b)->{
                    try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE),PICK_LINK);}
                    catch(android.content.ActivityNotFoundException e){status.setText("Нет системного выбора файлов.");}
                }).show();
        }).setNegativeButton("Назад",null).show();
    }
    private void confirmLinked(){
        if(!active||linkedSlot==null||session!=0||input!=null||switching)return;
        new AlertDialog.Builder(this).setTitle("Смотреть сохранённый источник?")
            .setMessage("Будет открыт ранее выбранный вами .torrent. BitTorrent может отдавать фрагменты другим участникам; они могут видеть ваш IP. Используйте только разрешённые материалы.")
            .setNegativeButton("Отмена",null).setPositiveButton("Смотреть",(d,w)->readDescriptor(()->SavedDescriptor.load(this,linkedSlot),"Проверка сохранённого файла…",null)).show();
    }
    private void chooseDescriptor(){
        if(session!=0||input!=null||switching)return;
        new AlertDialog.Builder(this).setTitle("Потоковый просмотр")
            .setMessage("Видео загружается по частям. Участники раздачи могут видеть ваш IP, а приложение может отправлять им фрагменты. Используйте только разрешённые раздачи. После остановки временные файлы удаляются; после аварии очистка выполняется при следующем запуске торрент-сеанса.")
            .setNegativeButton("Отмена",null).setNeutralButton("HTTPS-ссылка",(d,w)->chooseDescriptorUrl()).setPositiveButton("Выбрать файл",(d,w)->{
                Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE);
                try{startActivityForResult(intent,PICK);}
                catch(android.content.ActivityNotFoundException e){status.setText("На устройстве нет системного выбора файлов.");}
            }).show();
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(result!=RESULT_OK||data==null||session!=0||input!=null||switching)return;
        if(request==PICK_ARCHIVE){
            String id=data.getStringExtra("archive_id");if(ArchiveTorrentIndex.idValid(id))acceptInput(()->readDescriptor(()->ArchiveTorrentIndex.descriptor(id),"Проверка источника и загрузка .torrent…",id));return;
        }
        if((request!=PICK&&request!=PICK_LINK)||data.getData()==null)return;
        Uri uri=data.getData();if(!"content".equals(uri.getScheme()))return;
        if(request==PICK_LINK&&linkedSlot==null)return;
        acceptInput(()->readDescriptor(()->{
            byte[] bytes;try(InputStream in=getContentResolver().openInputStream(uri)){bytes=PlaylistInput.read(in,MAX_META,0);}
            if(request==PICK_LINK)SavedDescriptor.save(this,linkedSlot,bytes,linkedLabel);
            return bytes;
        },request==PICK_LINK?"Сохранение разрешённого файла…":"Чтение файла…",null));
    }
    private void chooseDescriptorUrl(){
        if(!active||session!=0||input!=null||switching)return;
        android.widget.EditText uri=new android.widget.EditText(this);uri.setSingleLine(true);
        uri.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        uri.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(4096)});
        uri.setHint("https://…/video.torrent");
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Открыть разрешённый .torrent по HTTPS")
            .setMessage("Введите адрес файла, который вы вправе использовать и распространять. Без авторизации и переадресации, до 1 МиБ. P2P может передавать фрагменты другим участникам; они могут видеть ваш IP. Адрес не сохраняется.")
            .setView(uri).setNegativeButton("Отмена",null).setPositiveButton("Открыть",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String address=uri.getText().toString().trim();
            try{PlaylistInput.sourceUri(address);}catch(IllegalArgumentException e){uri.setError("Нужна корректная HTTPS-ссылка");return;}
            uri.setText("");dialog.dismiss();
            readDescriptor(()->DescriptorHttp.fetch(address),"Загрузка разрешённого .torrent…",null);
        }));
        dialog.setOnDismissListener(d->uri.setText(""));dialog.show();
    }
    private void chooseMagnet(){
        if(!active||session!=0||input!=null||switching)return;
        android.widget.EditText uri=new android.widget.EditText(this);uri.setSingleLine(true);
        uri.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        uri.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(MagnetInput.MAX_LENGTH)});
        uri.setHint("magnet:?xt=urn:btih:…");
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Открыть разрешённую magnet-ссылку")
            .setMessage("BitTorrent v1 с HTTPS/UDP-трекером. Только материалы, которые вы вправе распространять. Пиры видят ваш IP; приложение может отдавать фрагменты. Лимит одного видео 2 ГиБ. Экспериментальный режим.")
            .setView(uri).setNegativeButton("Отмена",null).setPositiveButton("Открыть",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            MagnetInput parsed;
            try{parsed=MagnetInput.parse(uri.getText().toString().trim());}catch(IllegalArgumentException e){uri.setError("Нужен корректный v1 magnet с HTTPS/UDP-трекером");return;}
            uri.setText("");dialog.dismiss();beginMagnet(parsed);
        }));
        dialog.setOnDismissListener(d->uri.setText(""));dialog.show();
    }
    private void beginMagnet(MagnetInput magnet){
        if(!active||session!=0||input!=null||switching)return;
        ++generation;setSourceEnabled(false);status.setText("Получение метаданных от пиров…");
        try{session=TorrentNative.beginMagnet(magnet,new File(getCacheDir(),"torrent-v1").getAbsolutePath());}
        catch(LinkageError|RuntimeException e){session=0;}
        if(session<=0){fail("Не удалось запустить magnet. Проверьте ссылку и состояние движка.");return;}
        descriptorId=TorrentResume.identity(magnet.uri().getBytes(java.nio.charset.StandardCharsets.UTF_8));historyId="btih:"+magnet.hash;
        currentMagnet=magnet;currentDescriptor=null;activeArchiveId=null;fileKey=null;selectedFile=-1;requestedNext=-1;lastSaved=-1;ended=false;choosing=false;
        ui.post(poll);
    }
    private void setSourceEnabled(boolean enabled){
        pick.setEnabled(enabled);catalog.setEnabled(enabled);magnetButton.setEnabled(enabled);if(linkedButton!=null)linkedButton.setEnabled(enabled);
        cancelLoad.setVisibility(enabled?View.GONE:View.VISIBLE);
        if(!enabled)cancelLoad.requestFocus();
    }
    private void acceptInput(Runnable action){if(isFinishing()||isDestroyed())return;if(active)action.run();else deferredInput=action;}
    private interface DescriptorInput{byte[] read()throws Exception;}
    private void readDescriptor(DescriptorInput source,String message,String archiveId){
        if(!active||isFinishing()||isDestroyed()||session!=0||input!=null||switching)return;
        int token=++generation;setSourceEnabled(false);status.setText(message);
        input=worker.submit(()->{
            byte[] bytes=null;boolean full=false;
            try{bytes=source.read();}catch(SavedDescriptor.Full e){full=true;}catch(Exception ignored){}
            final boolean savedLimit=full;byte[] descriptor=bytes;
            String identity=TorrentResume.identity(descriptor);
            String infoHash=TorrentIdentity.infoHash(descriptor);
            runOnUiThread(()->{
                if(token!=generation||isDestroyed()||isFinishing()||!active)return;
                input=null;
                if(savedLimit){fail("Достигнут лимит 24 сохранённых файлов. Удалите лишний источник в разделе «Мои файлы».");return;}
                if(identity==null||infoHash==null){fail("Не удалось получить корректный разрешённый .torrent. Проверьте источник. Максимум 1 МиБ.");return;}
                try{session=TorrentNative.begin(descriptor,new File(getCacheDir(),"torrent-v1").getAbsolutePath());}
                catch(LinkageError|RuntimeException e){session=0;}
                if(session<=0){fail("Движок недоступен или предыдущая сессия ещё очищается.");return;}
                descriptorId=identity;historyId=infoHash==null?identity:"btih:"+infoHash;fileKey=null;lastSaved=-1;ended=false;activeArchiveId=archiveId;selectedFile=-1;
                currentDescriptor=descriptor;currentMagnet=null;requestedNext=-1;
                choosing=false;status.setText("Проверка раздачи…");ui.post(poll);
            });
        });
    }
    private void pollStatus(){
        if(session<=0||isFinishing()||isDestroyed()||!active)return;
        try{
            String raw=TorrentNative.status(session);
            if(raw==null||raw.length()>256*1024){fail("Сессия недоступна.");return;}
            JSONObject data=new JSONObject(raw);String state=data.optString("state");
            if("metadata".equals(state)){status.setText("Получение метаданных от пиров…");}
            else if("choose".equals(state)&&!choosing){
                choosing=true;JSONArray files=data.getJSONArray("files");
                if(files.length()==0||files.length()>128){fail("Видеофайлы не найдены.");return;}
                ArrayList<String> labels=new ArrayList<>();ArrayList<String> names=new ArrayList<>();ArrayList<Integer> indices=new ArrayList<>();ArrayList<Integer> seasons=new ArrayList<>();
                ResumeHistory history=history();
                ArrayList<TorrentFileOrder.Entry> entries=new ArrayList<>();
                java.util.HashSet<Integer> seen=new java.util.HashSet<>();
                for(int i=0;i<files.length();i++){
                    JSONObject file=files.getJSONObject(i);
                    long size=file.getLong("size");int index=file.getInt("index");
                    String name=file.getString("name");
                    if(index<0||size<=1||size>MAX_SIZE||name.isEmpty()||name.length()>1024||!seen.add(index))continue;
                    entries.add(new TorrentFileOrder.Entry(index,name,size));
                }
                currentFiles=java.util.Collections.unmodifiableList(new ArrayList<>(entries));
                for(TorrentFileOrder.Entry entry:TorrentFileOrder.sorted(entries)){
                    String name=entry.name;int index=entry.index;long size=entry.size;
                    long position=positionFor(history,TorrentResume.fileKey(index));
                    String episode=TorrentFileOrder.episodeLabel(name);
                    labels.add((episode.isEmpty()?"":episode+"\n")+name+"  /  "+String.format(Locale.ROOT,"%.1f МиБ",size/1048576.0)+(position>0?"\nПродолжить с "+formatTime(position):""));names.add(name);indices.add(index);seasons.add(entry.season);
                }
                if(indices.isEmpty()){fail("Подходящие видеофайлы отсутствуют.");return;}
                if(requestedNext>=0){
                    int at=indices.indexOf(requestedNext);requestedNext=-1;
                    if(at<0){fail("Следующая серия больше недоступна.");return;}
                    if(selectFile(indices.get(at),names.get(at)))ui.postDelayed(poll,300);return;
                }
                String requestedDigest=getIntent().getStringExtra("recent_digest");
                int requestedIndex=getIntent().getIntExtra("recent_index",-1);
                if(activeArchiveId!=null&&activeArchiveId.equals(getIntent().getStringExtra("archive_id"))&&descriptorId.equals(requestedDigest)&&indices.contains(requestedIndex)){
                    int at=indices.indexOf(requestedIndex);if(selectFile(requestedIndex,names.get(at)))ui.postDelayed(poll,300);return;
                }
                if(indices.size()==1){if(selectFile(indices.get(0),names.get(0)))ui.postDelayed(poll,300);return;}
                showSeasonPicker(labels,names,indices,seasons);
            }else if("ready".equals(state)&&!playing){
                long size=data.getLong("size");if(size<=0||size>MAX_SIZE){fail("Недопустимый размер видео.");return;}
                nativeDetail=describeTorrent(data);startPlayer(size);if(playing)ui.postDelayed(poll,1000);return;
            }else if("ready".equals(state)&&playing){
                nativeDetail=describeTorrent(data);
                if(player!=null&&player.tracksPlayer().getPlaybackState()==androidx.media3.common.Player.STATE_BUFFERING){
                    playbackStatus.setText("Буферизация…"+nativeDetail);
                    playbackStatus.setVisibility(View.VISIBLE);
                }
            }else if("error".equals(state)||"stopped".equals(state)){
                String message;
                switch(data.optString("code")){
                    case "too_large":message="Видеофайлы превышают лимит 2 ГиБ.";break;
                    case "layout_too_large":message="Общий размер раздачи превышает 32 ГиБ.";break;
                    case "disk":message="Недостаточно свободного места для видео.";break;
                    case "metadata_limit":message="Метаданные раздачи превышают лимит.";break;
                    case "no_video":message="В раздаче нет поддерживаемого видео.";break;
                    case "invalid_layout":message="Небезопасная структура файлов.";break;
                    case "timeout":message="Тайм-аут подготовки раздачи.";break;
                    default:message="Не удалось открыть торрент или сеанс остановлен.";
                }
                fail(message);return;
            }
            ui.postDelayed(poll,playing?1000:300);
        }catch(Exception|LinkageError e){fail("Ошибка торрент-движка.");}
    }
    private void showSeasonPicker(ArrayList<String> labels,ArrayList<String> names,ArrayList<Integer> indices,ArrayList<Integer> seasons){
        java.util.Map<Integer,java.util.List<Integer>> groups=EpisodeLayout.groups(seasons);
        if(groups.size()<=1){
            ArrayList<Integer> all=new ArrayList<>();for(int i=0;i<indices.size();i++)all.add(i);
            showFilePicker("Выберите видео",labels,names,indices,all,null);return;
        }
        ArrayList<Integer> keys=new ArrayList<>(groups.keySet());
        String[] titles=new String[keys.size()];
        for(int i=0;i<keys.size();i++){int key=keys.get(i);titles[i]=(key<0?"Другие видео":"Сезон "+key)+" ("+groups.get(key).size()+")";}
        int request=generation;
        choice=new AlertDialog.Builder(this).setTitle("Выберите сезон")
            .setItems(titles,(d,w)->{
                choice=null;if(!active||request!=generation||session<=0)return;
                showFilePicker(titles[w],labels,names,indices,groups.get(keys.get(w)),()->showSeasonPicker(labels,names,indices,seasons));
            }).setNegativeButton("Отмена",(d,w)->fail("Просмотр отменён.")).create();
        choice.setOnCancelListener(d->fail("Просмотр отменён."));choice.show();
    }
    private void showFilePicker(String heading,ArrayList<String> labels,ArrayList<String> names,ArrayList<Integer> indices,java.util.List<Integer> positions,Runnable back){
        String[] visible=new String[positions.size()];
        for(int i=0;i<positions.size();i++)visible[i]=labels.get(positions.get(i));
        int request=generation;
        choice=new AlertDialog.Builder(this).setTitle(heading)
            .setItems(visible,(d,w)->{
                choice=null;if(!active||request!=generation||session<=0)return;
                int index=positions.get(w);selectFile(indices.get(index),names.get(index));
            }).setNegativeButton(back==null?"Отмена":"К сезонам",(d,w)->{
                choice=null;if(!active||request!=generation||session<=0)return;
                if(back==null)fail("Просмотр отменён.");else back.run();
            }).create();
        choice.setOnCancelListener(d->fail("Просмотр отменён."));choice.show();
    }
    private static String describeTorrent(JSONObject state){
        long peers=state.optLong("peers",-1),seeders=state.optLong("seeders",-1),speed=state.optLong("bytes_per_second",-1);
        StringBuilder text=new StringBuilder();
        if(peers>=0){text.append("\nПиров: ").append(peers);if(seeders>=0)text.append("  ·  Сиды: ").append(seeders);}
        if(speed>=0)text.append("\n").append(String.format(Locale.ROOT,"%.2f МиБ/с",speed/1048576.0));
        if(state.optBoolean("read_error",false))text.append("\nОжидание данных или ошибка чтения");
        return text.toString();
    }
    private boolean selectFile(int index,String name){
        if(session<=0||TorrentNative.select(session,index)!=1){fail("Не удалось выбрать видео.");return false;}
        fileKey=TorrentResume.fileKey(index);selectedFile=index;title.setText(name);
        status.setText("Подключение к раздаче…");
        return true;
    }
    private ResumeHistory history(){
        return ResumeHistory.decode(getSharedPreferences("torrent_history",MODE_PRIVATE).getString("positions",""));
    }
    private long positionFor(ResumeHistory history,String key){
        long current=history.get(historyId,key);return current>0?current:history.get(descriptorId,key);
    }
    private static String formatTime(long ms){
        long seconds=ms/1000;
        return String.format(Locale.ROOT,"%d:%02d:%02d",seconds/3600,(seconds/60)%60,seconds%60);
    }
    private void saveProgress(){
        if(descriptorId==null||fileKey==null||player==null)return;
        if(!TorrentResume.shouldSave(player.hasRenderedFrame(),ended))return;
        long position=ended?0:player.position();
        boolean changed=position!=lastSaved||ended;
        if(changed||(!historyId.equals(descriptorId)&&history().get(descriptorId,fileKey)>0)){
            ResumeHistory h=history();h.save(historyId,fileKey,position,-1,ended,false);
            if(!historyId.equals(descriptorId))h.save(descriptorId,fileKey,0,-1,true,false);
            getSharedPreferences("torrent_history",MODE_PRIVATE).edit().putString("positions",h.encode()).apply();
            lastSaved=position;
        }
        if(changed&&activeArchiveId!=null&&selectedFile>=0){
            android.content.SharedPreferences prefs=getSharedPreferences("archive_recent",MODE_PRIVATE);
            ArchiveRecent recent=ArchiveRecent.decode(prefs.getString("entries",""));
            recent.save(activeArchiveId,descriptorId,selectedFile,title.getText().toString(),position,System.currentTimeMillis());
            prefs.edit().putString("entries",recent.encode()).apply();
        }
    }
    private void immersive(){
        if(Build.VERSION.SDK_INT>=30){
            getWindow().setDecorFitsSystemWindows(false);
            WindowInsetsController c=getWindow().getInsetsController();
            if(c!=null){c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);c.hide(WindowInsets.Type.systemBars());}
        }else getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }
    private void startPlayer(long size){
        playing=true;panelScroll.setVisibility(View.GONE);surface.setVisibility(View.VISIBLE);top.setVisibility(View.VISIBLE);playbackStatus.setText("Подготовка видео…");playbackStatus.setVisibility(View.VISIBLE);immersive();surface.requestFocus();
        try{
            final int playbackGeneration=generation;
            player=new SinglePlayer(this,surface,new SinglePlayer.Events(){
                public void status(String msg){
                    if(generation!=playbackGeneration||!playing)return;
                    if(msg.startsWith("Ошибка"))ui.post(()->{if(playing&&generation==playbackGeneration)fail("Не удалось воспроизвести видео. Проверьте раздающих и формат файла.");});
                    else if(msg.startsWith("Первый кадр")){playbackStatus.setVisibility(View.GONE);}
                    else{playbackStatus.setText(msg);playbackStatus.setVisibility(View.VISIBLE);}
                }
                public void state(int state,boolean isPlaying){if(generation!=playbackGeneration||!playing)return;if(state==androidx.media3.common.Player.STATE_BUFFERING){playbackStatus.setText("Буферизация…"+nativeDetail);playbackStatus.setVisibility(View.VISIBLE);}else if(state==androidx.media3.common.Player.STATE_READY&&player!=null&&player.hasRenderedFrame())playbackStatus.setVisibility(View.GONE);}
                public void ended(){if(generation!=playbackGeneration||!playing)return;ended=true;try{saveProgress();}catch(RuntimeException ignored){}ui.post(()->{if(playing&&generation==playbackGeneration)episodeEnded();});}
            });
            long resume=positionFor(history(),fileKey);
            if(resume==0&&activeArchiveId!=null&&descriptorId.equals(getIntent().getStringExtra("recent_digest"))&&selectedFile==getIntent().getIntExtra("recent_index",-1)){
                ArchiveRecent recent=ArchiveRecent.decode(getSharedPreferences("archive_recent",MODE_PRIVATE).getString("entries",""));
                for(ArchiveRecent.Entry e:recent.entries())if(e.matches(activeArchiveId,descriptorId,selectedFile)){resume=e.position;break;}
            }
            lastSaved=resume;
            options.apply();
            player.openTorrent(TorrentDataSource.source(Uri.parse("kinolite-torrent://session/"+session),TorrentNative.reader(session,size)),resume);
            ui.removeCallbacks(saveTick);ui.postDelayed(saveTick,SAVE_INTERVAL_MS);
        }catch(RuntimeException e){fail("Не удалось запустить плеер.");}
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
    private void episodeEnded(){
        int next=EpisodeNext.choose(currentFiles,selectedFile);
        if(next<0||(currentDescriptor==null&&currentMagnet==null)){fail("Просмотр завершён. Сеанс остановлен.");return;}
        byte[] descriptor=currentDescriptor;MagnetInput magnet=currentMagnet;String full=descriptorId,stable=historyId,archive=activeArchiveId;
        // Stop immediately, even while the viewer considers the next episode.
        fail("Серия завершена.");
        if(autoNext){switchEpisode(next,descriptor,magnet,full,stable,archive);return;}
        nextDialog=new AlertDialog.Builder(this).setTitle("Серия завершена")
            .setMessage("Перейти к следующей серии этой же раздачи?")
            .setPositiveButton("Следующая",(d,w)->{nextDialog=null;switchEpisode(next,descriptor,magnet,full,stable,archive);})
            .setNegativeButton("Остановить",(d,w)->nextDialog=null).create();
        nextDialog.setOnCancelListener(d->nextDialog=null);nextDialog.show();
    }
    private void switchEpisode(int next,byte[] descriptor,MagnetInput magnet,String full,String stable,String archive){
        if(!active||isFinishing()||isDestroyed()||session!=0||input!=null||switching||(descriptor==null&&magnet==null)||next<0)return;
        switching=true;setSourceEnabled(false);
        int request=generation;long deadline=android.os.SystemClock.elapsedRealtime()+15000L;
        pendingSwitch=new Runnable(){public void run(){
            if(!active||isFinishing()||isDestroyed()||generation!=request||!switching){pendingSwitch=null;return;}
            if(android.os.SystemClock.elapsedRealtime()>=deadline){pendingSwitch=null;fail("Предыдущий сеанс не успел очиститься. Откройте файл повторно.");return;}
            long newId=0;
            try{String root=new File(getCacheDir(),"torrent-v1").getAbsolutePath();newId=magnet==null?TorrentNative.begin(descriptor,root):TorrentNative.beginMagnet(magnet,root);}catch(RuntimeException|LinkageError ignored){}
            if(newId<=0){ui.postDelayed(this,250);return;}
            pendingSwitch=null;switching=false;session=newId;descriptorId=full;historyId=stable;activeArchiveId=archive;currentDescriptor=descriptor;currentMagnet=magnet;requestedNext=next;
            status.setText("Подготовка следующей серии…");ui.post(poll);
        }};
        ui.post(pendingSwitch);
    }
    private void stop(){
        ui.removeCallbacks(poll);ui.removeCallbacks(saveTick);++generation;deferredInput=null;
        if(pendingSwitch!=null){ui.removeCallbacks(pendingSwitch);pendingSwitch=null;}switching=false;
        if(nextDialog!=null){AlertDialog old=nextDialog;nextDialog=null;old.dismiss();}
        if(options!=null)options.close();
        // Save before releasing the player, but a storage failure must never block session cleanup.
        try{saveProgress();}catch(RuntimeException ignored){}
        if(input!=null){input.cancel(true);input=null;}
        if(choice!=null){AlertDialog old=choice;choice=null;old.dismiss();}
        long id=session;session=0;
        // Signal cancellation BEFORE releasing Media3 loaders, never wait on a worker on the UI thread.
        if(id>0)try{TorrentNative.stop(id);}catch(LinkageError ignored){}
        playing=false;choosing=false;
        if(player!=null){SinglePlayer old=player;player=null;try{old.close();}catch(RuntimeException ignored){}}
        descriptorId=null;historyId=null;fileKey=null;lastSaved=-1;ended=false;activeArchiveId=null;selectedFile=-1;
        currentDescriptor=null;currentMagnet=null;currentFiles=java.util.Collections.emptyList();requestedNext=-1;nativeDetail="";
    }
    private void fail(String msg){
        stop();surface.setVisibility(View.GONE);top.setVisibility(View.GONE);playbackStatus.setVisibility(View.GONE);panelScroll.setVisibility(View.VISIBLE);
        if(Build.VERSION.SDK_INT>=30){
            getWindow().setDecorFitsSystemWindows(true);WindowInsetsController c=getWindow().getInsetsController();if(c!=null)c.show(WindowInsets.Type.systemBars());
        }else getWindow().getDecorView().setSystemUiVisibility(0);
        status.setText(msg);setSourceEnabled(true);pick.requestFocus();
    }
    @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);if(focus&&playing)immersive();}
    @Override protected void onResume(){
        super.onResume();active=true;
        Runnable action=deferredInput;deferredInput=null;if(action!=null){launchConsumed=true;action.run();}
        if(!launchConsumed){
            launchConsumed=true;String id=getIntent().getStringExtra("archive_id"),q=getIntent().getStringExtra("archive_query");
            if(linkedSlot!=null&&getIntent().getBooleanExtra("saved_torrent_play",false))ui.post(()->confirmLinked());
            else if(linkedSlot!=null)ui.post(()->linkedMenu());
            else if(ArchiveTorrentIndex.idValid(id))ui.post(()->confirmArchive(id));
            else if(q!=null&&!q.isEmpty())ui.post(()->{if(active&&!isFinishing())startActivityForResult(new Intent(this,TorrentCatalogActivity.class).putExtra("query",q.substring(0,Math.min(128,q.length()))),PICK_ARCHIVE);});
        }
    }
    @Override protected void onPause(){
        active=false;
        try{if(session!=0||playing||input!=null||switching||nextDialog!=null)fail("Сеанс остановлен. Выберите торрент повторно.");}finally{super.onPause();}
    }
    @Override protected void onDestroy(){stop();worker.shutdownNow();ui.removeCallbacksAndMessages(null);super.onDestroy();}
}
