package org.kinolite.probe;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

public final class CinemaActivity extends Activity {
    private boolean series,episodes,more,active;
    private String query="",seriesId="";
    private int offset,generation;
    private GridView grid;private TextView status,title;
    private EditText search;private Button next,prev;
    private final ArrayList<OpenCinema.Entry> rows=new ArrayList<>();
    private final ThreadPoolExecutor worker=new ThreadPoolExecutor(1,1,5,TimeUnit.SECONDS,new LinkedBlockingQueue<>());
    private Future<?> pending;
    @Override public void onCreate(Bundle state){
        super.onCreate(state);series=getIntent().getBooleanExtra("series",false);worker.allowCoreThreadTimeOut(true);
        if(state==null)query=MediaCatalogPolicy.query(getIntent().getStringExtra("initial_query"));
        if(state!=null){query=state.getString("query","");offset=state.getInt("offset");episodes=state.getBoolean("episodes");seriesId=state.getString("series_id","");}
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(TvUi.BG);root.setPadding(dp(12),dp(6),dp(12),dp(6));
        LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);
        Button back=TvUi.button(this,"Назад");back.setOnClickListener(v->onBackPressed());header.addView(back,new LinearLayout.LayoutParams(dp(82),dp(40)));
        title=TvUi.label(this,series?"Сериалы":"Фильмы",24,Color.WHITE);title.setPadding(dp(10),0,dp(8),0);
        header.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        search=new EditText(this);search.setSingleLine(true);search.setTextSize(15);search.setHint("Поиск по названию");search.setText(query);
        search.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(128)});
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);search.setTextColor(Color.WHITE);
        search.setOnEditorActionListener((v,a,e)->{if(a!=EditorInfo.IME_ACTION_SEARCH)return false;searchNow();return true;});
        header.addView(search,new LinearLayout.LayoutParams(0,dp(42),2));
        Button find=TvUi.button(this,"Найти");find.setOnClickListener(v->searchNow());header.addView(find,new LinearLayout.LayoutParams(dp(72),dp(40)));
        Button torrent=TvUi.button(this,"Источники");torrent.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Источники").setItems(new String[]{"Каталоги раздач","Мой файл или ссылка","Сохранённые источники"},(d,i)->{Intent intent=new Intent(this,i==0?TrackerLibraryActivity.class:i==1?TorrentActivity.class:SavedSourcesActivity.class);intent.putExtra("series",series);startActivity(intent);}).setNegativeButton("Назад",null).show());LinearLayout.LayoutParams tp=new LinearLayout.LayoutParams(dp(110),dp(40));tp.setMargins(dp(8),0,0,0);header.addView(torrent,tp);
        root.addView(header,new LinearLayout.LayoutParams(-1,dp(46)));
        status=TvUi.label(this,"",13,TvUi.MUTED);status.setPadding(0,dp(4),0,dp(4));root.addView(status);
        grid=new GridView(this);grid.setNumColumns(GridView.AUTO_FIT);grid.setColumnWidth(dp(164));grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setHorizontalSpacing(dp(12));grid.setVerticalSpacing(dp(12));grid.setSelector(TvUi.shape(this,Color.TRANSPARENT,TvUi.ACCENT));grid.setDrawSelectorOnTop(true);
        grid.setOnItemClickListener((parent,v,pos,id)->{if(pos>=0&&pos<rows.size())choose(rows.get(pos));});
        root.addView(grid,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout pages=new LinearLayout(this);prev=TvUi.button(this,"Предыдущая");next=TvUi.button(this,"Следующая");
        prev.setOnClickListener(v->{offset=Math.max(0,offset-OpenCinema.PAGE);load();});next.setOnClickListener(v->{if(more){offset+=OpenCinema.PAGE;load();}});
        pages.addView(prev,new LinearLayout.LayoutParams(0,dp(36),1));pages.addView(next,new LinearLayout.LayoutParams(0,dp(36),1));root.addView(pages);
        SafeInsets.apply(root);setContentView(root);active=true;load();
        if(state==null){String wanted=getIntent().getStringExtra("open_entry");if(wanted!=null)for(OpenCinema.Entry item:OpenCinema.starters())if(item.id.equals(wanted)){grid.post(()->{if(active&&!isFinishing())choose(item);});break;}}
    }
    private int dp(int v){return TvUi.dp(this,v);}
    private void searchNow(){if(episodes)return;query=search.getText().toString();offset=0;load();}
    private void cancel(){generation++;if(pending!=null){pending.cancel(true);pending=null;}worker.purge();}
    private void load(){
        cancel();int token=generation;String q=query;int page=offset;
        title.setText(episodes?"Серии":series?"Сериалы":"Фильмы");
        search.setEnabled(!episodes);prev.setVisibility(View.GONE);next.setVisibility(View.GONE);
        rows.clear();grid.setAdapter(null);status.setText("Загрузка…");
        if(series){
            List<OpenCinema.Entry> data=episodes?OpenCinema.episodes(seriesId):OpenCinema.series();
            ArrayList<OpenCinema.Entry> found=new ArrayList<>();
            for(OpenCinema.Entry item:data)if(episodes||item.title.toLowerCase(Locale.ROOT).contains(q.trim().toLowerCase(Locale.ROOT)))found.add(item);
            display(found,false,episodes?"Доступные серии":"Открытый мини-сериал • без подписки");return;
        }
        if(page==0){ArrayList<OpenCinema.Entry> initial=new ArrayList<>();for(OpenCinema.Entry item:OpenCinema.starters())if(item.title.toLowerCase(Locale.ROOT).contains(q.trim().toLowerCase(Locale.ROOT)))initial.add(item);display(initial,false,"Встроенная подборка • обновляем каталог…");}
        pending=worker.submit(()->{
            List<OpenCinema.Entry> data;boolean hasMore=false;String message;
            try{
                OpenCinema.Page result=OpenCinema.films(q,page);data=new ArrayList<>(result.rows);hasMore=result.more;
                if(page==0){ArrayList<OpenCinema.Entry> featured=new ArrayList<>();for(OpenCinema.Entry item:OpenCinema.starters())if(item.title.toLowerCase(Locale.ROOT).contains(q.trim().toLowerCase(Locale.ROOT)))featured.add(item);data.addAll(0,featured);}
                message="WikiFlix • свободное кино • язык и источник проверяются при выборе";
            }catch(Exception e){
                data=new ArrayList<>();
                if(page==0)for(OpenCinema.Entry item:OpenCinema.starters())if(item.title.toLowerCase(Locale.ROOT).contains(q.trim().toLowerCase(Locale.ROOT)))data.add(item);
                message="WikiFlix: "+CatalogFailure.describe(e)+". Встроенная подборка.";
            }
            List<OpenCinema.Entry> result=data;boolean m=hasMore;String msg=message;
            runOnUiThread(()->{if(active&&token==generation&&!isDestroyed())display(result,m,msg);});
        });
    }
    private void display(List<OpenCinema.Entry> result,boolean m,String msg){
        int previous=grid.getSelectedItemPosition();
        String selected=previous>=0&&previous<rows.size()?rows.get(previous).id:null;
        boolean hadFocus=grid.hasFocus();
        rows.clear();rows.addAll(result);more=m;status.setText(msg+(rows.isEmpty()?" • Ничего не найдено":" • "+rows.size()+" поз."));
        prev.setVisibility(!series&&offset>0?View.VISIBLE:View.GONE);next.setVisibility(!series&&more?View.VISIBLE:View.GONE);
        grid.setAdapter(new ArrayAdapter<OpenCinema.Entry>(this,0,new ArrayList<>(rows)){
            @Override public View getView(int pos,View recycled,ViewGroup parent){
                LinearLayout card;ImageView art;TextView caption;
                if(recycled instanceof LinearLayout&&recycled.getTag() instanceof View[]){
                    card=(LinearLayout)recycled;View[] a=(View[])card.getTag();art=(ImageView)a[0];caption=(TextView)a[1];
                }else{
                    card=new LinearLayout(CinemaActivity.this);card.setOrientation(LinearLayout.VERTICAL);card.setPadding(dp(8),dp(8),dp(8),dp(8));card.setBackground(TvUi.shape(CinemaActivity.this,TvUi.PANEL,Color.TRANSPARENT));
                    FrameLayout frame=new FrameLayout(CinemaActivity.this);TextView fallback=TvUi.label(CinemaActivity.this,"КИНО",17,TvUi.MUTED);fallback.setGravity(Gravity.CENTER);
                    frame.setBackgroundColor(0xff293a40);frame.addView(fallback,new FrameLayout.LayoutParams(-1,-1));
                    art=new ImageView(CinemaActivity.this);art.setScaleType(ImageView.ScaleType.CENTER_CROP);frame.addView(art,new FrameLayout.LayoutParams(-1,-1));
                    card.addView(frame,new LinearLayout.LayoutParams(-1,dp(144)));
                    caption=TvUi.label(CinemaActivity.this,"",16,Color.WHITE);caption.setMaxLines(2);caption.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    card.addView(caption,new LinearLayout.LayoutParams(-1,dp(42)));card.setTag(new View[]{art,caption});
                }
                OpenCinema.Entry item=getItem(pos);caption.setText(item.title+(item.year>0?" • "+item.year:""));ArtworkLoader.bind(art,item.poster);return card;
            }
        });
        if(selected!=null)for(int i=0;i<rows.size();i++)if(selected.equals(rows.get(i).id)){grid.setSelection(i);break;}
        if(hadFocus&&!rows.isEmpty())grid.requestFocus();
    }
    private void choose(OpenCinema.Entry item){
        if(series&&!episodes){seriesId=item.id;episodes=true;load();return;}
        new AlertDialog.Builder(this).setTitle(item.title).setMessage(item.description+"\n\nИсточник и лицензия проверяются перед запуском. Русская озвучка не гарантируется.")
            .setNegativeButton("Назад",null).setPositiveButton("Найти видео",(d,w)->resolve(item)).show();
    }
    private void resolve(OpenCinema.Entry item){
        cancel();int token=generation;status.setText("Проверка видео и лицензии…");
        pending=worker.submit(()->{
            try{
                OpenCinema.Source src=OpenCinema.resolve(item);
                runOnUiThread(()->{if(active&&token==generation&&!isDestroyed()){
                    new AlertDialog.Builder(this).setTitle(item.title)
                        .setMessage(src.credit+"\n"+src.license+"\n"+src.licenseUrl+"\n\n"+src.page+"\n\nВидео с Wikimedia Commons.")
                        .setNegativeButton("Назад",null).setPositiveButton("Смотреть",(d,w)->{
                            Intent play=new Intent(this,CinemaPlayerActivity.class);play.putExtra("id",item.id);play.putExtra("title",item.title);play.putExtra("url",src.url);play.putExtra("credit",src.credit+" • "+src.license+"\n"+src.licenseUrl+"\n"+src.page);startActivity(play);
                        }).show();status.setText("Видео найдено");
                }});
            }catch(Exception e){runOnUiThread(()->{if(active&&token==generation&&!isDestroyed())status.setText("Видео: "+CatalogFailure.describe(e)+".");});}
        });
    }
    @Override public void onBackPressed(){if(episodes){episodes=false;seriesId="";load();return;}super.onBackPressed();}
    @Override protected void onResume(){super.onResume();if(!active){active=true;if(rows.isEmpty())load();}}
    @Override protected void onPause(){active=false;cancel();super.onPause();}
    @Override protected void onDestroy(){cancel();worker.shutdownNow();super.onDestroy();}
    @Override protected void onSaveInstanceState(Bundle out){out.putString("query",query);out.putInt("offset",offset);out.putBoolean("episodes",episodes);out.putString("series_id",seriesId);super.onSaveInstanceState(out);}
}
