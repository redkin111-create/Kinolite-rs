package org.kinolite.probe;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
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
import java.util.concurrent.*;

@androidx.annotation.OptIn(markerClass = androidx.media3.common.util.UnstableApi.class)
public final class IptvActivity extends Activity {
    private static final int PICK=20;
    private static final class Channel {
        final String title,url,kind;
        Channel(String t,String u,String k){title=t;url=u;kind=k;}
    }
    private static final class Playlist {
        final ArrayList<Channel> rows=new ArrayList<>();
        int rejected;
    }
    private final ThreadPoolExecutor worker=new ThreadPoolExecutor(1,1,10,TimeUnit.SECONDS,new LinkedBlockingQueue<>());
    private AtomicFile storage;
    private Playlist playlist=new Playlist();
    private ListView list;
    private TextView status;
    private Button importButton;
    private PlayerView surface;
    private SinglePlayer player;
    private boolean destroyed,busy;
    private int selected=-1;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        worker.allowCoreThreadTimeOut(true);
        storage=new AtomicFile(new File(getFilesDir(),"iptv-source.m3u"));
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(16,12,16,12);root.setBackgroundColor(Color.rgb(17,23,29));
        LinearLayout bar=new LinearLayout(this);
        importButton=button("Источник M3U",this::chooseSource);
        Button stop=button("Стоп",()->{release();status.setText("Остановлено");});
        Button next=button("Следующий канал",()->{if(!playlist.rows.isEmpty())play((selected+1)%playlist.rows.size());});
        Button back=button("Назад",this::finish);
        for(Button b:new Button[]{importButton,stop,next,back})bar.addView(b,new LinearLayout.LayoutParams(0,-2,1));
        root.addView(bar);
        status=new TextView(this);status.setTextColor(Color.WHITE);status.setTextSize(15);root.addView(status);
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
        if(request==PICK&&result==RESULT_OK&&data!=null&&data.getData()!=null)load(data.getData(),null);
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
            result.rows.add(new Channel(t,u,k));
        }
        if(result.rows.isEmpty())throw new IOException("empty");
        return result;
    }
    private void load(Uri incoming,String url){
        if(busy||destroyed)return;
        busy=true;importButton.setEnabled(false);status.setText("Загрузка плейлиста…");
        worker.execute(()->{
            Playlist loaded=null;String error=null;
            try{
                byte[] bytes=url!=null?SourcePolicy.fetch(url):SourcePolicy.read(incoming==null?storage.openRead():getContentResolver().openInputStream(incoming),SourcePolicy.deadline());
                loaded=decode(bytes);
                if(incoming!=null||url!=null){
                    if(Thread.currentThread().isInterrupted())throw new IOException("cancelled");
                    FileOutputStream out=storage.startWrite();
                    try{out.write(bytes);storage.finishWrite(out);}
                    catch(IOException|RuntimeException e){storage.failWrite(out);throw e;}
                }
            }catch(FileNotFoundException e){error=incoming==null&&url==null?"Импортируйте M3U-файл или ссылку.":"Источник недоступен.";}
            catch(Exception e){error="Не удалось загрузить M3U. Нужен UTF-8, HTTPS и поддерживаемый формат. Старый список сохранён.";}
            final Playlist result=loaded;final String message=error;
            runOnUiThread(()->{
                if(destroyed)return;
                busy=false;importButton.setEnabled(true);
                if(message!=null){status.setText(message);return;}
                release();playlist=result;selected=-1;
                ArrayList<String> titles=new ArrayList<>(result.rows.size());
                for(Channel c:result.rows)titles.add(c.title);
                list.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_list_item_activated_1,titles));
                status.setText("Каналов: "+titles.size()+" · Пропущено: "+result.rejected);
            });
        });
    }
    private void play(int index){
        if(busy||destroyed||index<0||index>=playlist.rows.size())return;
        Channel channel=playlist.rows.get(index);
        selected=index;list.setItemChecked(index,true);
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
    @Override protected void onPause(){release();super.onPause();}
    @Override protected void onDestroy(){destroyed=true;worker.shutdownNow();release();super.onDestroy();}
}
