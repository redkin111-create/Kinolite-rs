package org.kinolite.probe;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

/** Private library: readable and broken records can be removed even when their catalogue card vanished. */
public final class SavedSourcesActivity extends Activity {
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private Future<?> pending;private int generation;private boolean active,busy;
    private List<SavedDescriptor.Item> rows=Collections.emptyList();
    private ListView list;private TextView status;private Button refresh;
    @Override public void onCreate(Bundle state){
        super.onCreate(state);LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(TvUi.BG);root.setPadding(dp(18),dp(10),dp(18),dp(10));
        LinearLayout bar=new LinearLayout(this);Button back=TvUi.button(this,"Назад");back.setOnClickListener(v->finish());bar.addView(back,new LinearLayout.LayoutParams(dp(80),dp(42)));
        TextView title=TvUi.label(this,"Сохранённые источники",22,Color.WHITE);bar.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        refresh=TvUi.button(this,"Обновить");refresh.setOnClickListener(v->load());bar.addView(refresh,new LinearLayout.LayoutParams(dp(110),dp(42)));root.addView(bar);
        status=TvUi.label(this,"",14,TvUi.MUTED);root.addView(status);
        list=new ListView(this);list.setSelector(TvUi.shape(this,Color.TRANSPARENT,TvUi.ACCENT));root.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        list.setOnItemClickListener((parent,v,pos,id)->{if(!busy&&pos>=0&&pos<rows.size())actions(rows.get(pos));});
        SafeInsets.apply(root);setContentView(root);
    }
    private int dp(int n){return TvUi.dp(this,n);}
    private void cancel(){generation++;if(pending!=null){pending.cancel(true);pending=null;}busy=false;}
    private void load(){
        if(!active||busy)return;cancel();busy=true;refresh.setEnabled(false);list.setEnabled(false);status.setText("Чтение локальных файлов…");
        int token=generation;
        pending=worker.submit(()->{try{
            List<SavedDescriptor.Item> items=SavedDescriptor.list(this);
            runOnUiThread(()->{
                if(!active||token!=generation||isDestroyed())return;pending=null;busy=false;rows=items;
                List<String> labels=new ArrayList<>();for(SavedDescriptor.Item i:rows)labels.add(i.label);
                list.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_list_item_1,labels));list.setEnabled(true);refresh.setEnabled(true);
                status.setText(rows.isEmpty()?"Привяжите разрешённый .torrent в карточке произведения.":rows.size()+" / "+SavedTorrentKey.LIMIT+" • сохранены на устройстве");if(!rows.isEmpty())list.requestFocus();
            });
        }catch(Exception e){runOnUiThread(()->{if(active&&token==generation&&!isDestroyed()){pending=null;busy=false;refresh.setEnabled(true);list.setEnabled(false);status.setText("Не удалось прочитать список. Повторите.");}});}});
    }
    private void actions(SavedDescriptor.Item item){
        if(!active||busy)return;
        String[] choices=item.readable?new String[]{"Смотреть","Удалить"}:new String[]{"Удалить"};
        new AlertDialog.Builder(this).setTitle(item.label).setItems(choices,(d,i)->{
            if(item.readable&&i==0){startActivity(new Intent(this,TorrentActivity.class).putExtra("saved_torrent_key",item.slot).putExtra("saved_torrent_label",item.label).putExtra("saved_torrent_play",true));return;}
            new AlertDialog.Builder(this).setTitle("Удалить сохранённый источник?")
                .setMessage("Исходный файл пользователя не изменится.")
                .setNegativeButton("Отмена",null).setPositiveButton("Удалить",(a,b)->remove(item)).show();
        }).setNegativeButton("Назад",null).show();
    }
    private void remove(SavedDescriptor.Item item){
        if(!active||busy)return;cancel();busy=true;refresh.setEnabled(false);list.setEnabled(false);status.setText("Удаление…");int token=generation;
        pending=worker.submit(()->{boolean ok=false;try{SavedDescriptor.clear(this,item.slot);ok=true;}catch(Exception ignored){}
            final boolean success=ok;runOnUiThread(()->{
                if(!active||token!=generation||isDestroyed())return;pending=null;busy=false;
                if(success)load();else{refresh.setEnabled(true);list.setEnabled(true);status.setText("Не удалось удалить файл.");}
            });
        });
    }
    @Override protected void onResume(){super.onResume();active=true;load();}
    @Override protected void onPause(){active=false;cancel();super.onPause();}
    @Override protected void onDestroy(){cancel();worker.shutdownNow();super.onDestroy();}
}
