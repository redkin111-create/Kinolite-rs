package org.kinolite.probe;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

/** Independent media index. A poster is not a promise of video availability. */
public final class MediaLibraryActivity extends Activity {
    private final ThreadPoolExecutor worker=new ThreadPoolExecutor(2,2,10,TimeUnit.SECONDS,new ArrayBlockingQueue<>(4));
    private final List<MediaCatalogPolicy.Entry> rows=new ArrayList<>();
    private final Map<String,CinemetaCatalog.Detail> details=new LinkedHashMap<String,CinemetaCatalog.Detail>(16,.75f,true){
        @Override protected boolean removeEldestEntry(Map.Entry<String,CinemetaCatalog.Detail> e){return size()>3;}
    };
    private boolean series,active,loading,savedOnly,detailLoading,resumeReload;
    private int generation,detailGeneration,next=-1;
    private Future<?> pending,detailJob;
    private String q="",genre="";
    private EditText search;private GridView grid;private TextView status;private Button more,filter,refresh;
    private LinkedHashMap<String,MediaCatalogPolicy.Entry> favorites;
    private final String[] genres={"","Action","Adventure","Animation","Comedy","Crime","Documentary","Drama","Family","Fantasy","Horror","Mystery","Romance","Sci-Fi","Thriller","War","Western"};
    private final String[] genreNames={"Все жанры","Боевик","Приключения","Мультфильмы","Комедия","Криминал","Документальное","Драма","Семейное","Фэнтези","Ужасы","Детектив","Мелодрама","Фантастика","Триллер","Военное","Вестерн"};
    @Override public void onCreate(Bundle state){
        super.onCreate(state);series=getIntent().getBooleanExtra("series",false);savedOnly=getIntent().getBooleanExtra("saved",false);
        if(state!=null){q=state.getString("q","");genre=state.getString("genre","");savedOnly=state.getBoolean("saved",savedOnly);}
        worker.allowCoreThreadTimeOut(true);
        favorites=MediaFavorites.load(this);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(TvUi.BG);root.setPadding(dp(18),dp(10),dp(18),dp(8));
        LinearLayout bar=new LinearLayout(this);bar.setGravity(Gravity.CENTER_VERTICAL);
        Button back=TvUi.button(this,"Назад");back.setOnClickListener(v->finish());add(bar,back,76);
        TextView heading=TvUi.label(this,series?"Сериалы":"Фильмы",25,Color.WHITE);heading.setTypeface(Typeface.DEFAULT,Typeface.BOLD);heading.setPadding(dp(12),0,0,0);bar.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
        filter=TvUi.button(this,"Жанры");filter.setOnClickListener(v->chooseGenre());add(bar,filter,110);
        Button menu=TvUi.button(this,"Меню");menu.setOnClickListener(v->menu());add(bar,menu,86);root.addView(bar);
        LinearLayout find=new LinearLayout(this);find.setGravity(Gravity.CENTER_VERTICAL);find.setPadding(0,dp(8),0,dp(8));
        search=new EditText(this);search.setSingleLine(true);search.setTextColor(Color.WHITE);search.setTextSize(15);search.setHintTextColor(TvUi.MUTED);search.setHint("Название фильма или сериала");search.setText(q);
        search.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(128)});
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);search.setOnEditorActionListener((v,a,e)->{if(a!=EditorInfo.IME_ACTION_SEARCH)return false;searchNow();return true;});
        find.addView(search,new LinearLayout.LayoutParams(0,dp(40),1));
        Button button=TvUi.button(this,"Найти");button.setOnClickListener(v->searchNow());add(find,button,82);
        refresh=TvUi.button(this,"Обновить");refresh.setOnClickListener(v->reload());add(find,refresh,102);root.addView(find);
        status=TvUi.label(this,"",13,TvUi.MUTED);status.setMaxLines(3);status.setPadding(0,0,0,dp(6));root.addView(status);
        grid=new GridView(this);grid.setNumColumns(GridView.AUTO_FIT);grid.setColumnWidth(dp(146));grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);grid.setHorizontalSpacing(dp(12));grid.setVerticalSpacing(dp(12));grid.setClipToPadding(false);
        grid.setPadding(dp(2),dp(4),dp(2),dp(6));grid.setSelector(TvUi.shape(this,Color.TRANSPARENT,TvUi.ACCENT));grid.setDrawSelectorOnTop(true);
        grid.setOnItemClickListener((parent,v,pos,id)->{if(pos>=0&&pos<rows.size())open(rows.get(pos));});
        root.addView(grid,new LinearLayout.LayoutParams(-1,0,1));
        more=TvUi.button(this,"Загрузить ещё");more.setOnClickListener(v->{if(next>=0&&!loading)request(next,false);});more.setVisibility(View.GONE);
        root.addView(more,new LinearLayout.LayoutParams(-1,dp(38)));
        SafeInsets.apply(root);setContentView(root);active=true;reload();
    }
    private int dp(int n){return TvUi.dp(this,n);}
    private void add(LinearLayout parent,Button b,int width){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(width),dp(40));lp.setMargins(dp(8),0,0,0);parent.addView(b,lp);}
    private void searchNow(){q=MediaCatalogPolicy.query(search.getText().toString());if(!q.isEmpty()){genre="";filter.setText("Жанры");}reload();}
    private void chooseGenre(){new AlertDialog.Builder(this).setTitle("Жанры").setItems(genreNames,(d,i)->{genre=genres[i];filter.setText(i==0?"Жанры":genreNames[i]);savedOnly=false;q="";search.setText("");reload();}).setNegativeButton("Назад",null).show();}
    private void menu(){new AlertDialog.Builder(this).setTitle("Каталог").setItems(new String[]{savedOnly?"Все произведения":"Избранное","Открытое кино • доступные видео","Каталоги раздач • отдельные источники","Мои файлы","О каталоге"},(d,i)->{
        switch(i){
            case 0:savedOnly=!savedOnly;q="";genre="";search.setText("");filter.setText("Жанры");reload();break;
            case 1:startActivity(new Intent(this,CinemaActivity.class).putExtra("series",series));break;
            case 2:startActivity(new Intent(this,TrackerLibraryActivity.class).putExtra("series",series).putExtra("query",q));break;
            case 3:startActivity(new Intent(this,SavedSourcesActivity.class));break;
            case 4:new AlertDialog.Builder(this).setTitle("Источники метаданных").setMessage("Cinemeta (Stremio) • IMDb ID. Встроенный список названий и локальный кэш. Каталог не является видеосервисом: доступность, права и язык видео зависят от выбранного источника. У части записей описание на английском.").setPositiveButton("Закрыть",null).show();break;
        }
    }).setNegativeButton("Назад",null).show();}
    private void cancel(){generation++;if(pending!=null){pending.cancel(true);pending=null;}worker.purge();loading=false;}
    private List<MediaCatalogPolicy.Entry> visible(List<MediaCatalogPolicy.Entry> items){
        if(!savedOnly)return items;
        List<MediaCatalogPolicy.Entry> out=new ArrayList<>();
        for(MediaCatalogPolicy.Entry e:items)if(favorites.containsKey(MediaCatalogPolicy.key(e.series,e.id)))out.add(e);
        return out;
    }
    private void reload(){
        cancel();next=-1;refresh.setEnabled(true);
        if(savedOnly){List<MediaCatalogPolicy.Entry> own=new ArrayList<>();for(MediaCatalogPolicy.Entry e:favorites.values())if(e.series==series)own.add(e);
            show(MediaCatalogPolicy.filter(own,q,genre),own.isEmpty()?"Избранное пока пусто":"Избранное • сохранено на устройстве");return;}
        List<MediaCatalogPolicy.Entry> seed=MediaCatalogPolicy.filter(MediaSeeds.list(series),q,genre);
        show(visible(seed),"Встроенный каталог • обновляем метаданные…");request(0,true);
    }
    private void request(int skip,boolean first){
        if(!active||loading)return;
        loading=true;refresh.setEnabled(false);more.setEnabled(false);
        final int token=generation;final String query=q,g=genre;
        final boolean kind=series;
        pending=worker.submit(()->{
            List<MediaCatalogPolicy.Entry> seed=MediaCatalogPolicy.filter(MediaSeeds.list(kind),query,g);
            if(first){
                List<MediaCatalogPolicy.Entry> cache=MediaCatalogPolicy.filter(CinemetaCatalog.cached(this,kind),query,g);
                List<MediaCatalogPolicy.Entry> local=MediaCatalogPolicy.merge(cache,seed,180);
                runOnUiThread(()->{if(active&&token==generation&&!cache.isEmpty())show(visible(local),"Сохранённый каталог • обновляем…");});
            }
            try{
                CinemetaCatalog.Page page=CinemetaCatalog.load(this,kind,query,g,skip);
                runOnUiThread(()->{
                    if(!active||token!=generation||isDestroyed())return;loading=false;pending=null;next=page.next;
                    List<MediaCatalogPolicy.Entry> result=first?MediaCatalogPolicy.merge(page.rows,seed,180):MediaCatalogPolicy.merge(new ArrayList<>(rows),page.rows,400);
                    if(first&&query.isEmpty()&&g.isEmpty()&&page.rows.isEmpty()&&!rows.isEmpty())result=new ArrayList<>(rows);
                    if(!first&&(result.size()==rows.size()||result.size()>=400))next=-1;
                    show(visible(result),"Cinemeta • "+(query.isEmpty()?"каталог":"поиск")+" • наличие видео отдельно");
                    refresh.setEnabled(true);more.setEnabled(true);
                });
            }catch(Exception e){
                if(Thread.currentThread().isInterrupted())return;
                String error=CatalogFailure.describe(e);
                runOnUiThread(()->{if(active&&token==generation&&!isDestroyed()){loading=false;pending=null;status.setText("Каталог: "+error+" • показано "+rows.size()+" • локальные данные");refresh.setEnabled(true);more.setEnabled(true);}});
            }
        });
    }
    private void show(List<MediaCatalogPolicy.Entry> items,String label){
        int pos=grid.getSelectedItemPosition();String selected=pos>=0&&pos<rows.size()?rows.get(pos).id:null;
        rows.clear();rows.addAll(items);
        status.setText(label+" • "+rows.size()+(savedOnly?" • избранное":""));
        more.setVisibility(!savedOnly&&next>=0?View.VISIBLE:View.GONE);
        grid.setAdapter(new ArrayAdapter<MediaCatalogPolicy.Entry>(this,0,new ArrayList<>(rows)){
            @Override public View getView(int pos,View recycled,ViewGroup parent){
                LinearLayout card;ImageView image;TextView fallback,title,subtitle;
                if(recycled instanceof LinearLayout&&recycled.getTag() instanceof View[]){card=(LinearLayout)recycled;View[] a=(View[])card.getTag();image=(ImageView)a[0];fallback=(TextView)a[1];title=(TextView)a[2];subtitle=(TextView)a[3];}
                else{
                    card=new LinearLayout(MediaLibraryActivity.this);card.setOrientation(LinearLayout.VERTICAL);card.setPadding(dp(6),dp(6),dp(6),dp(8));card.setBackground(TvUi.shape(MediaLibraryActivity.this,TvUi.PANEL,Color.TRANSPARENT));
                    FrameLayout art=new FrameLayout(MediaLibraryActivity.this);art.setBackgroundColor(TvUi.SURFACE);
                    fallback=TvUi.label(MediaLibraryActivity.this,"",17,Color.WHITE);fallback.setGravity(Gravity.CENTER);fallback.setPadding(dp(8),0,dp(8),0);fallback.setMaxLines(5);art.addView(fallback,new FrameLayout.LayoutParams(-1,-1));
                    image=new ImageView(MediaLibraryActivity.this);image.setScaleType(ImageView.ScaleType.CENTER_CROP);art.addView(image,new FrameLayout.LayoutParams(-1,-1));
                    card.addView(art,new LinearLayout.LayoutParams(-1,dp(174)));
                    title=TvUi.label(MediaLibraryActivity.this,"",15,Color.WHITE);title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.END);title.setPadding(dp(4),dp(5),dp(4),0);card.addView(title,new LinearLayout.LayoutParams(-1,dp(42)));
                    subtitle=TvUi.label(MediaLibraryActivity.this,"",12,TvUi.MUTED);subtitle.setPadding(dp(4),0,dp(4),0);card.addView(subtitle);
                    card.setTag(new View[]{image,fallback,title,subtitle});
                }
                MediaCatalogPolicy.Entry e=getItem(pos);fallback.setText(e.title);title.setText((favorites.containsKey(MediaCatalogPolicy.key(e.series,e.id))?"★ ":"")+e.title);
                subtitle.setText(e.year+(e.rating.isEmpty()?"":"  •  IMDb "+e.rating));ArtworkLoader.bind(image,e.poster);return card;
            }
        });
        if(selected!=null)for(int i=0;i<rows.size();i++)if(selected.equals(rows.get(i).id)){grid.setSelection(i);break;}
    }
    private void open(MediaCatalogPolicy.Entry e){
        if(!active||detailLoading)return;
        CinemetaCatalog.Detail cached=details.get(e.id);
        if(cached!=null){detailDialog(cached.entry,cached.episodes,"");return;}
        detailLoading=true;int token=++detailGeneration;
        AlertDialog preview=detailDialog(e,Collections.emptyList(),"Загрузка подробностей…");
        detailJob=worker.submit(()->{
            try{CinemetaCatalog.Detail result=CinemetaCatalog.detail(e);
                runOnUiThread(()->{if(active&&token==detailGeneration&&!isDestroyed()){detailLoading=false;detailJob=null;details.put(e.id,result);if(preview.isShowing()){preview.dismiss();detailDialog(result.entry,result.episodes,"");}}});
            }catch(Exception ex){if(Thread.currentThread().isInterrupted())return;
                runOnUiThread(()->{if(active&&token==detailGeneration&&!isDestroyed()){detailLoading=false;detailJob=null;if(preview.isShowing()){preview.dismiss();detailDialog(e,Collections.emptyList(),CatalogFailure.describe(ex));}}});
            }
        });
    }
    private AlertDialog detailDialog(MediaCatalogPolicy.Entry e,List<MediaCatalogPolicy.Episode> episodes,String error){
        String key=MediaCatalogPolicy.key(e.series,e.id),slot=SavedTorrentKey.slot(key);
        boolean linked=SavedDescriptor.exists(this,slot);
        LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(dp(16),dp(8),dp(16),dp(8));
        LinearLayout head=new LinearLayout(this);
        ImageView art=new ImageView(this);art.setScaleType(ImageView.ScaleType.CENTER_CROP);head.addView(art,new LinearLayout.LayoutParams(dp(108),dp(158)));ArtworkLoader.bind(art,e.poster);
        LinearLayout text=new LinearLayout(this);text.setOrientation(LinearLayout.VERTICAL);text.setPadding(dp(14),0,0,0);
        TextView title=TvUi.label(this,e.title,23,Color.WHITE);title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);text.addView(title);
        if(!e.original.equals(e.title))text.addView(TvUi.label(this,e.original,14,TvUi.MUTED));
        text.addView(TvUi.label(this,e.year+(e.rating.isEmpty()?"":" • IMDb "+e.rating),14,TvUi.ACCENT));
        text.addView(TvUi.label(this,e.genre,13,TvUi.MUTED));
        head.addView(text,new LinearLayout.LayoutParams(0,-2,1));body.addView(head);
        TextView overview=TvUi.label(this,e.description.isEmpty()?"Описание пока не загружено.":e.description,15,Color.WHITE);overview.setPadding(0,dp(10),0,dp(8));body.addView(overview);
        if(!error.isEmpty())body.addView(TvUi.label(this,"Метаданные: "+error,13,TvUi.MUTED));
        body.addView(TvUi.label(this,linked?"Есть ваш сохранённый источник.":"Наличие видео не подтверждено. Выберите доступный вам источник.",14,TvUi.MUTED));
        ScrollView scroll=new ScrollView(this);scroll.addView(body);
        AlertDialog dialog=new AlertDialog.Builder(this).setView(scroll).setNegativeButton("Назад",null).create();
        action(body,linked?"Смотреть мой файл":"Привязать свой файл",()->{dialog.dismiss();source(e,key,e.title,linked);});
        if(e.series)action(body,episodes.isEmpty()?"Загрузить сезоны":"Сезоны и серии",()->{if(episodes.isEmpty()){if(detailLoading)return;dialog.dismiss();details.remove(e.id);open(e);}else{dialog.dismiss();seasonDialog(e,episodes);}});
        action(body,favorites.containsKey(key)?"Убрать из избранного":"В избранное",()->{toggle(e);dialog.dismiss();if(savedOnly)reload();else show(new ArrayList<>(rows),"Каталог");});
        action(body,"Открытое кино / поиск названия",()->{dialog.dismiss();startActivity(new Intent(this,CinemaActivity.class).putExtra("series",false).putExtra("initial_query",e.title));});
        action(body,"Информация IMDb",()->{try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://www.imdb.com/title/"+e.id+"/")));}catch(android.content.ActivityNotFoundException ignored){}});
        dialog.show();return dialog;
    }
    private void action(LinearLayout body,String title,Runnable run){Button b=TvUi.button(this,title);b.setOnClickListener(v->run.run());LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(42));lp.setMargins(0,dp(6),0,0);body.addView(b,lp);}
    private void source(MediaCatalogPolicy.Entry e,String key,String title,boolean play){
        startActivity(new Intent(this,TorrentActivity.class).putExtra("saved_torrent_key",SavedTorrentKey.slot(key)).putExtra("saved_torrent_label",title).putExtra("saved_torrent_play",play));
    }
    private void seasonDialog(MediaCatalogPolicy.Entry e,List<MediaCatalogPolicy.Episode> episodes){
        Map<Integer,List<MediaCatalogPolicy.Episode>> map=MediaCatalogPolicy.seasons(episodes);
        if(map.isEmpty())return;
        List<Integer> keys=new ArrayList<>(map.keySet());String[] labels=new String[keys.size()];
        for(int i=0;i<labels.length;i++){int s=keys.get(i);labels[i]=(s==0?"Спецвыпуски":"Сезон "+s)+" • "+map.get(s).size();}
        new AlertDialog.Builder(this).setTitle(e.title).setItems(labels,(d,i)->episodeDialog(e,map.get(keys.get(i)))).setNegativeButton("Назад",(d,i)->detailDialog(e,episodes,"")).show();
    }
    private void episodeDialog(MediaCatalogPolicy.Entry e,List<MediaCatalogPolicy.Episode> entries){
        String[] labels=new String[entries.size()];for(int i=0;i<labels.length;i++){MediaCatalogPolicy.Episode v=entries.get(i);labels[i]=v.number+". "+v.title+(v.date.isEmpty()?"":" • "+v.date);}
        new AlertDialog.Builder(this).setTitle(e.title+" • сезон "+entries.get(0).season).setItems(labels,(d,i)->{
            MediaCatalogPolicy.Episode v=entries.get(i);String key=MediaCatalogPolicy.episodeKey(e.id,v.season,v.number);
            boolean linked=SavedDescriptor.exists(this,SavedTorrentKey.slot(key));
            new AlertDialog.Builder(this).setTitle(v.title).setMessage(v.description+"\n\nИсточник видео выбирается отдельно.")
                .setPositiveButton(linked?"Смотреть мой файл":"Привязать файл",(a,b)->source(e,key,e.title+" S"+v.season+"E"+v.number,linked))
                .setNegativeButton("Назад",(a,b)->episodeDialog(e,entries)).show();
        }).setNegativeButton("Назад",null).show();
    }
    private void toggle(MediaCatalogPolicy.Entry e){
        String key=MediaCatalogPolicy.key(e.series,e.id);
        if(favorites.remove(key)==null){
            if(favorites.size()>=MediaFavorites.LIMIT){Toast.makeText(this,"Лимит избранного: "+MediaFavorites.LIMIT,Toast.LENGTH_LONG).show();return;}
            favorites.put(key,e);
        }
        MediaFavorites.save(this,favorites);
    }
    @Override protected void onResume(){super.onResume();if(!active){active=true;if(rows.isEmpty()||resumeReload||savedOnly){resumeReload=false;reload();}else show(visible(new ArrayList<>(rows)),"Каталог");}}
    @Override protected void onPause(){active=false;resumeReload=loading&&next<0;cancel();detailGeneration++;if(detailJob!=null){detailJob.cancel(true);detailJob=null;}detailLoading=false;super.onPause();}
    @Override protected void onDestroy(){cancel();worker.shutdownNow();super.onDestroy();}
    @Override protected void onSaveInstanceState(Bundle out){out.putString("q",q);out.putString("genre",genre);out.putBoolean("saved",savedOnly);super.onSaveInstanceState(out);}
}
