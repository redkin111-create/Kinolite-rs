package org.kinolite.probe;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

/** Native TV library. Metadata requests begin on entering a section, never video downloads. */
public final class TrackerLibraryActivity extends Activity {
    private final ExecutorService pool=Executors.newFixedThreadPool(2);
    private final List<Future<?>> tasks=new ArrayList<>();
    private final List<TrackerLibrary.Release> rows=new ArrayList<>();
    private List<TrackerLibrary.Work> works=new ArrayList<>();
    private final Map<String,String> states=new LinkedHashMap<>();
    private boolean series,active,popular=true;private int generation;
    private GridView grid;private TextView status;private EditText query;private Button sort;
    @Override public void onCreate(Bundle state){
        super.onCreate(state);series=getIntent().getBooleanExtra("series",false);
        if(state!=null)popular=state.getBoolean("popular",true);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(TvUi.BG);root.setPadding(dp(12),dp(8),dp(12),dp(8));
        LinearLayout bar=new LinearLayout(this);bar.setGravity(Gravity.CENTER_VERTICAL);
        Button back=TvUi.button(this,"Назад");back.setOnClickListener(v->finish());bar.addView(back,new LinearLayout.LayoutParams(dp(75),dp(42)));
        TextView heading=TvUi.label(this,series?"Сериалы":"Фильмы",20,TvUi.ACCENT);heading.setPadding(dp(8),0,0,0);bar.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
        Button refresh=TvUi.button(this,"Обновить");refresh.setOnClickListener(v->load());bar.addView(refresh,new LinearLayout.LayoutParams(dp(105),dp(42)));
        sort=TvUi.button(this,popular?"Популярное":"Порядок источника");sort.setOnClickListener(v->{popular=!popular;sort.setText(popular?"Популярное":"Порядок источника");render();});bar.addView(sort,new LinearLayout.LayoutParams(dp(150),dp(42)));
        root.addView(bar);
        LinearLayout controls=new LinearLayout(this);query=new EditText(this);query.setSingleLine(true);query.setTextColor(Color.WHITE);query.setTextSize(15);query.setHint("Фильтр загруженного каталога");
        query.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(128)});
        if(state!=null)query.setText(state.getString("query",""));
        query.setImeOptions(EditorInfo.IME_ACTION_SEARCH);query.setOnEditorActionListener((v,a,e)->{if(a!=EditorInfo.IME_ACTION_SEARCH)return false;render();return true;});
        controls.addView(query,new LinearLayout.LayoutParams(0,dp(42),1));
        Button find=TvUi.button(this,"Найти");find.setOnClickListener(v->render());controls.addView(find,new LinearLayout.LayoutParams(dp(76),dp(42)));
        Button open=TvUi.button(this,"Открытое кино");open.setOnClickListener(v->startActivity(new Intent(this,CinemaActivity.class).putExtra("series",series)));controls.addView(open,new LinearLayout.LayoutParams(dp(140),dp(42)));
        Button file=TvUi.button(this,"Свой .torrent");file.setOnClickListener(v->startActivity(new Intent(this,TorrentActivity.class)));controls.addView(file,new LinearLayout.LayoutParams(dp(120),dp(42)));root.addView(controls);
        status=TvUi.label(this,"",13,TvUi.MUTED);root.addView(status);
        grid=new GridView(this);grid.setNumColumns(GridView.AUTO_FIT);grid.setColumnWidth(dp(160));grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);grid.setHorizontalSpacing(dp(7));grid.setVerticalSpacing(dp(7));
        grid.setSelector(TvUi.shape(this,Color.TRANSPARENT,TvUi.ACCENT));grid.setDrawSelectorOnTop(true);
        grid.setOnItemClickListener((parent,v,pos,id)->{if(pos>=0&&pos<works.size())details(works.get(pos));});
        root.addView(grid,new LinearLayout.LayoutParams(-1,0,1));SafeInsets.apply(root);setContentView(root);
    }
    private int dp(int x){return TvUi.dp(this,x);}
    private void cancel(){generation++;for(Future<?> f:tasks)f.cancel(true);tasks.clear();}
    private void load(){
        cancel();int token=generation;rows.clear();states.clear();states.put(TrackerBrowse.RUTOR,"загрузка");states.put(TrackerBrowse.RT,"загрузка");render();
        submit(TrackerBrowse.RUTOR,token,()->TrackerBrowse.rutor(series));
        submit(TrackerBrowse.RT,token,()->TrackerBrowse.rutracker(series));
    }
    private interface Load{List<TrackerLibrary.Release> get()throws Exception;}
    private void submit(String name,int token,Load load){
        tasks.add(pool.submit(()->{
            List<TrackerLibrary.Release> items;String message;
            try{items=load.get();message=items.isEmpty()?"нет записей":items.size()+" записей";}
            catch(Exception e){items=Collections.emptyList();message="недоступен / требуется доступ";}
            List<TrackerLibrary.Release> result=items;String msg=message;
            runOnUiThread(()->{if(!active||token!=generation||isDestroyed())return;states.put(name,msg);rows.addAll(result);render();});
        }));
    }
    private void render(){
        works=TrackerLibrary.group(rows,query.getText().toString(),popular);
        int selected=grid.getSelectedItemPosition();
        status.setText("Rutor: "+states.getOrDefault(TrackerBrowse.RUTOR,"—")+" • RuTracker: "+states.getOrDefault(TrackerBrowse.RT,"—")+" • "+works.size()+" карточек • только сведения каталога");
        grid.setAdapter(new ArrayAdapter<TrackerLibrary.Work>(this,0,new ArrayList<>(works)){
            @Override public View getView(int pos,View recycled,ViewGroup parent){
                TextView card=recycled instanceof TextView?(TextView)recycled:TvUi.label(TrackerLibraryActivity.this,"",16,Color.WHITE);
                card.setPadding(dp(10),dp(8),dp(10),dp(8));card.setMinHeight(dp(102));card.setGravity(Gravity.CENTER_VERTICAL);card.setBackground(TvUi.focus(TrackerLibraryActivity.this));card.setMaxLines(5);
                TrackerLibrary.Work w=getItem(pos);
                card.setText(w.first.title+(w.first.year.isEmpty()?"":" ("+w.first.year+")")+"\n"+w.sources()+"\nВариантов: "+w.releases.size()+(w.seedCount()<0?"":" • сиды: "+w.seedCount()));
                return card;
            }
        });
        if(selected>=0&&selected<works.size())grid.setSelection(selected);
    }
    private void details(TrackerLibrary.Work work){
        String[] labels=new String[work.releases.size()];
        for(int i=0;i<labels.length;i++){TrackerLibrary.Release r=work.releases.get(i);labels[i]=r.source+" • "+r.raw+(r.seeds<0?"":" • сиды: "+r.seeds);}
        new AlertDialog.Builder(this).setTitle(work.first.title).setItems(labels,(d,w)->{
            TrackerLibrary.Release r=work.releases.get(w);
            new AlertDialog.Builder(this).setTitle("Сведения источника")
                .setMessage("Доступность видео и права на распространение не подтверждены. Можно открыть исходную страницу или воспроизвести свой разрешённый .torrent.")
                .setNegativeButton("Назад",null)
                .setNeutralButton("Свой .torrent",(a,b)->startActivity(new Intent(this,TorrentActivity.class)))
                .setPositiveButton("Страница источника",(a,b)->{
                    try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(TrackerBrowse.topic(r))));}
                    catch(android.content.ActivityNotFoundException e){Toast.makeText(this,"Нет браузера на устройстве",Toast.LENGTH_LONG).show();}
                }).show();
        }).setNegativeButton("Назад",null).show();
    }
    @Override protected void onResume(){super.onResume();active=true;if(rows.isEmpty()||states.containsValue("загрузка"))load();else render();}
    @Override protected void onPause(){active=false;cancel();super.onPause();}
    @Override protected void onDestroy(){cancel();pool.shutdownNow();super.onDestroy();}
    @Override protected void onSaveInstanceState(Bundle b){b.putBoolean("popular",popular);b.putString("query",query.getText().toString());super.onSaveInstanceState(b);}
}
