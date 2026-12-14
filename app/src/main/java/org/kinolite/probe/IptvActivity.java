package org.kinolite.probe;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.AtomicFile;
import android.view.WindowManager;
import android.widget.*;
import android.graphics.Color;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.ui.PlayerView;
import org.json.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.charset.CodingErrorAction;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.time.ZoneId;
import java.util.concurrent.*;

@androidx.annotation.OptIn(markerClass = androidx.media3.common.util.UnstableApi.class)
public final class IptvActivity extends Activity {
    private static final int PICK=20,PICK_GUIDE=21;
    private static final Object STORE_LOCK=new Object();
    private static final class Channel {
        final String title,url,kind,guideId;
        Channel(String t,String u,String k,String id){title=t;url=u;kind=k;guideId=id;}
    }
    private static final class Playlist {
        final ArrayList<Channel> rows=new ArrayList<>();
        int rejected;
    }
    private final ThreadPoolExecutor worker=new ThreadPoolExecutor(1,1,10,TimeUnit.SECONDS,new LinkedBlockingQueue<>());
    private AtomicFile storage,guideStorage;
    private XmlGuide guide=XmlGuide.empty();
    private Playlist playlist=new Playlist();
    private ListView list;
    private TextView status,guideText;
    private Button importButton,guideButton;
    private PlayerView surface;
    private SinglePlayer player;
    private volatile boolean destroyed;
    private boolean busy,guideLoading,resumed;
    private final Handler guideHandler=new Handler(Looper.getMainLooper());
    private final Runnable guideRefresh=this::refreshGuide;
    private int selected=-1;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        worker.allowCoreThreadTimeOut(true);
        storage=new AtomicFile(new File(getFilesDir(),"iptv-source.m3u"));
        guideStorage=new AtomicFile(new File(getFilesDir(),"iptv-guide.xml"));
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(16,12,16,12);root.setBackgroundColor(Color.rgb(17,23,29));
        LinearLayout bar=new LinearLayout(this);
        importButton=button("Источник M3U",this::chooseSource);
        guideButton=button("Телепрограмма",this::chooseGuide);
        Button stop=button("Стоп",()->{release();status.setText("Остановлено");});
        Button next=button("Следующий канал",()->{if(!playlist.rows.isEmpty())play((selected+1)%playlist.rows.size());});
        Button back=button("Назад",this::finish);
        for(Button b:new Button[]{importButton,guideButton,stop,next,back})bar.addView(b,new LinearLayout.LayoutParams(0,-2,1));
        root.addView(bar);
        status=new TextView(this);status.setTextColor(Color.WHITE);status.setTextSize(15);root.addView(status);
        guideText=new TextView(this);guideText.setTextColor(Color.LTGRAY);guideText.setTextSize(14);guideText.setMaxLines(2);root.addView(guideText);
        LinearLayout body=new LinearLayout(this);
        list=new ListView(this);list.setChoiceMode(ListView.CHOICE_MODE_SINGLE);
        list.setOnItemClickListener((p,v,pos,id)->play(pos));
        body.addView(list,new LinearLayout.LayoutParams(0,-1,1));
        surface=new PlayerView(this);surface.setUseController(true);surface.setFocusable(true);
        body.addView(surface,new LinearLayout.LayoutParams(0,-1,2));
        root.addView(body,new LinearLayout.LayoutParams(-1,0,1));
        SafeInsets.apply(root);setContentView(root);root.requestApplyInsets();
        importButton.requestFocus();load(null,null);
    }
    private Button button(String text,Runnable action){
        Button b=new Button(this);b.setText(text);b.setAllCaps(false);b.setFocusable(true);
        b.setOnClickListener(v->action.run());return b;
    }
    private void chooseSource(){
        if(busy)return;
        new AlertDialog.Builder(this).setTitle("Источник телеканалов")
            .setItems(new String[]{"M3U-файл","HTTPS-ссылка"},(d,i)->{if(i==0)choose();else enterUrl();}).show();
    }
    private void enterUrl(){
        EditText field=new EditText(this);
        field.setSingleLine(true);field.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);
        field.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(4096)});
        field.setHint("https://…");
        new AlertDialog.Builder(this).setTitle("Ссылка на ваш M3U").setView(field)
            .setNegativeButton("Отмена",null).setPositiveButton("Загрузить",(d,w)->{
                String url=field.getText().toString().trim();
                try{SourcePolicy.https(url);release();load(null,url);}
                catch(IOException e){status.setText("Нужна корректная HTTPS-ссылка.");}
            }).show();
    }
    private void choose(){
        if(busy)return;
        release();
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.setType("*/*");intent.addCategory(Intent.CATEGORY_OPENABLE);
        try{startActivityForResult(intent,PICK);}
        catch(android.content.ActivityNotFoundException e){status.setText("На устройстве нет выбора файлов.");}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(result!=RESULT_OK||data==null||data.getData()==null)return;
        if(request==PICK)load(data.getData(),null);
        else if(request==PICK_GUIDE)loadGuide(data.getData(),null);
    }
    private static Playlist decode(byte[] bytes)throws Exception{
        String raw=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
        String parsed=NativeCore.parsePlaylist(raw);
        if(parsed==null)throw new IOException("native");
        JSONObject obj=new JSONObject(parsed);
        if(!"ok".equals(obj.optString("status")))throw new IOException("invalid");
        JSONArray items=obj.getJSONArray("items");
        if(items.length()==0||items.length()>512)throw new IOException("limit");
        Playlist result=new Playlist();result.rejected=obj.optInt("rejected",0);
        for(int i=0;i<items.length();i++){
            JSONObject row=items.getJSONObject(i);
            String u=row.getString("url"),k=row.getString("kind"),t=row.getString("title");
            try{SourcePolicy.https(u);}catch(IOException e){result.rejected++;continue;}
            if(t.isEmpty()||t.length()>1024||
                !(k.equals("hls")||k.equals("dash")||k.equals("progressive"))){result.rejected++;continue;}
            String guideId=row.optString("tvg_id","");
            if(guideId.length()>256)guideId="";
            result.rows.add(new Channel(t,u,k,guideId));
        }
        if(result.rows.isEmpty())throw new IOException("empty");
        return result;
    }
    private static long now(){return System.currentTimeMillis()/1000;}
    private static Set<String> guideIds(Playlist list){
        Set<String> ids=new HashSet<>();
        for(Channel c:list.rows)if(!c.guideId.isEmpty())ids.add(c.guideId);
        return ids;
    }
    private void refreshGuide(){
        if(!resumed||destroyed)return;
        if(!busy)showGuide();else scheduleGuideRefresh();
    }
    private void scheduleGuideRefresh(){
        guideHandler.removeCallbacks(guideRefresh);
        if(resumed&&!destroyed&&selected>=0&&guide.count()>0)guideHandler.postDelayed(guideRefresh,30000);
    }
    private void showGuide(){
        if(guideLoading){scheduleGuideRefresh();return;}
        if(selected>=0&&selected<playlist.rows.size())guideText.setText(guide.describe(playlist.rows.get(selected).guideId,now(),ZoneId.systemDefault()));
        else guideText.setText(guide.count()==0?"Телепрограмма не подключена":"Телепрограмма загружена");
        scheduleGuideRefresh();
    }
    private void setBusy(boolean value){busy=value;importButton.setEnabled(!value);guideButton.setEnabled(!value);}
    private byte[] readStored(AtomicFile file,int limit)throws IOException {
        synchronized(STORE_LOCK){return SourcePolicy.read(file.openRead(),SourcePolicy.deadline(),limit);}
    }
    private void save(AtomicFile file,byte[] bytes)throws IOException{
        synchronized(STORE_LOCK){
            if(destroyed||Thread.currentThread().isInterrupted())throw new IOException("cancelled");
            FileOutputStream out=file.startWrite();
            try{out.write(bytes);file.finishWrite(out);}
            catch(IOException|RuntimeException e){file.failWrite(out);throw e;}
        }
    }
    private XmlGuide savedGuide(Playlist loaded){
        try{return XmlGuide.parse(readStored(guideStorage,XmlGuide.FILE_LIMIT),guideIds(loaded),now());}
        catch(Exception e){return XmlGuide.empty();}
    }
    private void chooseGuide(){
        if(busy)return;
        if(guideIds(playlist).isEmpty()){status.setText("Сначала нужен M3U с tvg-id.");return;}
        new AlertDialog.Builder(this).setTitle("Телепрограмма XMLTV")
            .setItems(new String[]{"Обновить отображение","XML / GZ файл","HTTPS-ссылка"},(d,i)->{
                if(i==0){showGuide();return;}
                if(i==1){
                    release();
                    Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    intent.setType("*/*");intent.addCategory(Intent.CATEGORY_OPENABLE);
                    try{startActivityForResult(intent,PICK_GUIDE);}
                    catch(android.content.ActivityNotFoundException e){status.setText("На устройстве нет выбора файлов.");}
                }else{
                    EditText field=new EditText(this);
                    field.setSingleLine(true);field.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);
                    field.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(4096)});
                    field.setHint("https://…");
                    new AlertDialog.Builder(this).setTitle("HTTPS-ссылка XMLTV").setView(field)
                        .setNegativeButton("Отмена",null).setPositiveButton("Загрузить",(x,w)->{
                            String url=field.getText().toString().trim();
                            try{SourcePolicy.https(url);loadGuide(null,url);}
                            catch(IOException e){status.setText("Нужна корректная HTTPS-ссылка.");}
                        }).show();
                }
            }).show();
    }
    private void loadGuide(Uri incoming,String url){
        if(busy||destroyed)return;
        final Set<String> ids=guideIds(playlist);
        if(ids.isEmpty()){status.setText("В M3U нет tvg-id.");return;}
        guideLoading=true;setBusy(true);guideText.setText("Загрузка программы передач…");
        worker.execute(()->{
            XmlGuide loaded=null;
            try{
                byte[] bytes=url!=null?SourcePolicy.fetch(url,XmlGuide.FILE_LIMIT):SourcePolicy.read(getContentResolver().openInputStream(incoming),SourcePolicy.deadline(),XmlGuide.FILE_LIMIT);
                XmlGuide parsed=XmlGuide.parse(bytes,ids,now());
                if(parsed.count()==0)throw new IOException("no matching programmes");
                save(guideStorage,bytes);
                loaded=parsed;
            }catch(Exception e){/* keep last valid guide */}
            final XmlGuide result=loaded;
            runOnUiThread(()->{
                if(destroyed)return;
                guideLoading=false;setBusy(false);
                if(result!=null){guide=result;showGuide();}
                else{showGuide();status.setText("XMLTV не обновлён. Старые данные сохранены.");}
            });
        });
    }
    private void load(Uri incoming,String url){
        if(busy||destroyed)return;
        setBusy(true);status.setText("Загрузка плейлиста…");
        worker.execute(()->{
            Playlist loaded=null;XmlGuide loadedGuide=XmlGuide.empty();String error=null;
            try{
                byte[] bytes=url!=null?SourcePolicy.fetch(url):incoming==null?readStored(storage,SourcePolicy.LIMIT):SourcePolicy.read(getContentResolver().openInputStream(incoming),SourcePolicy.deadline());
                loaded=decode(bytes);
                if(incoming!=null||url!=null)save(storage,bytes);
                loadedGuide=savedGuide(loaded);
            }catch(FileNotFoundException e){error=incoming==null&&url==null?"Импортируйте M3U-файл или ссылку.":"Источник недоступен.";}
            catch(Exception e){error="Не удалось загрузить M3U. Нужен UTF-8, HTTPS и поддерживаемый формат. Старый список сохранён.";}
            final Playlist result=loaded;final XmlGuide newGuide=loadedGuide;final String message=error;
            runOnUiThread(()->{
                if(destroyed)return;
                setBusy(false);
                if(message!=null){status.setText(message);return;}
                release();playlist=result;guide=newGuide;selected=-1;showGuide();
                ArrayList<String> titles=new ArrayList<>(result.rows.size());
                for(Channel c:result.rows)titles.add(c.title);
                list.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_list_item_activated_1,titles));
                status.setText("Каналов: "+titles.size()+" · Пропущено: "+result.rejected);
            });
        });
    }
    private void play(int index){
        if((busy&&!guideLoading)||destroyed||index<0||index>=playlist.rows.size())return;
        Channel channel=playlist.rows.get(index);
        selected=index;list.setItemChecked(index,true);showGuide();
        try{
            if(player==null)player=new SinglePlayer(this,surface,new SinglePlayer.Events(){
                public void status(String message){status.setText(playlist.rows.get(selected).title+" · "+message);}
                public void ended(){status.setText("Поток завершён. Выберите канал.");}
            });
            MediaItem.Builder item=new MediaItem.Builder().setUri(channel.url);
            if(channel.kind.equals("hls"))item.setMimeType(MimeTypes.APPLICATION_M3U8);
            else if(channel.kind.equals("dash"))item.setMimeType(MimeTypes.APPLICATION_MPD);
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            player.open(item.build(),0);
        }catch(RuntimeException e){release();status.setText("Не удалось запустить канал.");}
    }
    private void release(){
        try{if(player!=null){SinglePlayer old=player;player=null;old.close();}}
        finally{getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);}
    }
    @Override protected void onResume(){super.onResume();resumed=true;if(!busy)showGuide();else scheduleGuideRefresh();}
    @Override protected void onPause(){resumed=false;guideHandler.removeCallbacks(guideRefresh);release();super.onPause();}
    @Override protected void onDestroy(){destroyed=true;guideHandler.removeCallbacks(guideRefresh);worker.shutdownNow();release();super.onDestroy();}
}
