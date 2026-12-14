package org.kinolite.probe;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public final class TorrentCatalogActivity extends Activity {
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private Future<?> pending;private int generation,page=1;private boolean russian=true,more,active;
    private EditText search;private TextView status;private Button filter,prev,next;private ListView list;
    private String query="";
    private final ArrayList<ArchiveTorrentIndex.Entry> rows=new ArrayList<>();
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        String initial=getIntent().getStringExtra("query");if(initial!=null)query=initial.substring(0,Math.min(initial.length(),128));
        if(state!=null){query=state.getString("query","");russian=state.getBoolean("russian",true);page=state.getInt("page",1);}
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(12),dp(8),dp(12),dp(8));root.setBackgroundColor(TvUi.BG);
        LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);
        Button back=TvUi.button(this,"Назад");back.setOnClickListener(v->finish());header.addView(back,new LinearLayout.LayoutParams(dp(80),dp(42)));
        TextView heading=TvUi.label(this,"Открытые раздачи",18,TvUi.ACCENT);heading.setPadding(dp(8),0,0,0);header.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
        filter=TvUi.button(this,russian?"Русский":"Все языки");filter.setOnClickListener(v->{russian=!russian;filter.setText(russian?"Русский":"Все языки");page=1;load();});
        header.addView(filter,new LinearLayout.LayoutParams(dp(112),dp(42)));root.addView(header);
        LinearLayout bar=new LinearLayout(this);search=new EditText(this);search.setSingleLine(true);search.setText(query);
        search.setTextColor(Color.WHITE);search.setTextSize(15);search.setHint("Название фильма или видео");
        search.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(128)});
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);search.setOnEditorActionListener((v,a,e)->{if(a!=EditorInfo.IME_ACTION_SEARCH)return false;searchNow();return true;});
        bar.addView(search,new LinearLayout.LayoutParams(0,dp(42),1));Button find=TvUi.button(this,"Найти");find.setOnClickListener(v->searchNow());bar.addView(find,new LinearLayout.LayoutParams(dp(80),dp(42)));root.addView(bar);
        status=TvUi.label(this,"Internet Archive • язык и лицензия по метаданным автора",13,TvUi.MUTED);root.addView(status);
        list=new ListView(this);list.setSelector(TvUi.shape(this,0xff26483f,TvUi.ACCENT));list.setOnItemClickListener((parent,v,pos,id)->{
            if(pos>=0&&pos<rows.size())choose(rows.get(pos));
        });root.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout pages=new LinearLayout(this);prev=TvUi.button(this,"Предыдущая");next=TvUi.button(this,"Следующая");
        prev.setOnClickListener(v->{if(page>1){page--;load();}});next.setOnClickListener(v->{if(more&&page<100){page++;load();}});
        pages.addView(prev,new LinearLayout.LayoutParams(0,dp(36),1));pages.addView(next,new LinearLayout.LayoutParams(0,dp(36),1));root.addView(pages);
        SafeInsets.apply(root);setContentView(root);
    }
    private int dp(int v){return TvUi.dp(this,v);}
    private void searchNow(){query=search.getText().toString();page=1;load();}
    private void cancel(){generation++;if(pending!=null){pending.cancel(true);pending=null;}}
    private void load(){
        cancel();int token=generation;String q=query;boolean ru=russian;int pg=page;
        rows.clear();list.setAdapter(null);status.setText("Поиск открытых раздач…");prev.setEnabled(false);next.setEnabled(false);
        pending=worker.submit(()->{
            try{
                ArchiveTorrentIndex.Page result=ArchiveTorrentIndex.search(q,ru,pg);
                runOnUiThread(()->{
                    if(!active||token!=generation||isDestroyed())return;
                    rows.addAll(result.rows);more=result.more;
                    ArrayList<String> labels=new ArrayList<>();
                    for(ArchiveTorrentIndex.Entry e:rows)labels.add(e.title+"\n"+(e.language.isEmpty()?"Язык не указан":e.language)+" • "+e.license);
                    list.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_list_item_1,labels));
                    status.setText(rows.isEmpty()?"На этой странице нет подходящих записей. Измените язык или запрос.":"Internet Archive • наличие пиров не проверено • стр. "+pg);
                    prev.setEnabled(pg>1);next.setEnabled(more&&pg<100);if(!rows.isEmpty())list.requestFocus();
                });
            }catch(Exception e){runOnUiThread(()->{if(active&&token==generation&&!isDestroyed()){status.setText("Каталог недоступен. Попробуйте позже или откройте свой .torrent.");prev.setEnabled(pg>1);}});}
        });
    }
    private void choose(ArchiveTorrentIndex.Entry e){
        new AlertDialog.Builder(this).setTitle(e.title).setMessage("Лицензия, указанная загрузившим материал:\n"+e.license+
            "\n\nhttps://archive.org/details/"+e.id+"\n\nПеред загрузкой лицензия будет перепроверена. Наличие раздающих не гарантируется. P2P может передавать фрагменты другим участникам.")
            .setNegativeButton("Назад",null).setPositiveButton("Открыть раздачу",(d,w)->{
                setResult(RESULT_OK,new Intent().putExtra("archive_id",e.id));finish();
            }).show();
    }
    @Override protected void onResume(){super.onResume();active=true;if(rows.isEmpty())load();}
    @Override protected void onPause(){active=false;cancel();super.onPause();}
    @Override protected void onDestroy(){cancel();worker.shutdownNow();super.onDestroy();}
    @Override protected void onSaveInstanceState(Bundle b){b.putString("query",query);b.putBoolean("russian",russian);b.putInt("page",page);super.onSaveInstanceState(b);}
}
