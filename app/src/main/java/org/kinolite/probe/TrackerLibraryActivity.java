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
import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;

public final class TrackerLibraryActivity extends Activity {
    private static final String ARCHIVE="Internet Archive";
    private final ThreadPoolExecutor pool=new ThreadPoolExecutor(3,3,10,TimeUnit.SECONDS,new ArrayBlockingQueue<>(3));
    private final Map<String,Long> fetchedAt=new HashMap<>(),failedAt=new HashMap<>();
    private File cacheDir,metadataDir; private boolean refreshing;
    private final ThreadPoolExecutor metaPool=new ThreadPoolExecutor(2,2,10,TimeUnit.SECONDS,new ArrayBlockingQueue<>(20));
    private final List<Future<?>> tasks=new ArrayList<>();
    private final List<TrackerLibrary.Release> rows=new ArrayList<>();
    private List<TrackerLibrary.Work> works=new ArrayList<>();
    private final Map<String,String> states=new LinkedHashMap<>();
    private final Map<String,MovieMetadata.Entry> metadata=new LinkedHashMap<String,MovieMetadata.Entry>(32,.75f,true){
        @Override protected boolean removeEldestEntry(Map.Entry<String,MovieMetadata.Entry> e){return size()>160;}
    };
    private final Set<String> loading=new HashSet<>();
    private final Set<String> favorites=new HashSet<>();
    private boolean series,active,popular=true,savedOnly=false;
    private int generation,metaGeneration,quality;
    private String sourceFilter="";
    private GridView grid; private TextView status,section,empty; private EditText query; private Button sort,saved,art;
    private ArrayAdapter<TrackerLibrary.Work> adapter;
    @Override public void onCreate(Bundle state){
        super.onCreate(state);series=getIntent().getBooleanExtra("series",false);
        savedOnly=getIntent().getBooleanExtra("saved",false);
        if(state!=null){popular=state.getBoolean("popular",true);savedOnly=state.getBoolean("saved",false);quality=state.getInt("quality",0);sourceFilter=state.getString("sourceFilter","");}
        favorites.addAll(getPreferences(MODE_PRIVATE).getStringSet("favorites",Collections.emptySet()));
        metaPool.allowCoreThreadTimeOut(true);pool.allowCoreThreadTimeOut(true);
        cacheDir=new File(getCacheDir(),"catalog-v1");metadataDir=new File(getCacheDir(),"metadata-v1");
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(TvUi.BG);root.setPadding(dp(18),dp(10),dp(18),dp(8));
        LinearLayout bar=new LinearLayout(this);bar.setGravity(Gravity.CENTER_VERTICAL);
        Button back=TvUi.button(this,"Назад");back.setOnClickListener(v->finish());bar.addView(back,new LinearLayout.LayoutParams(dp(78),dp(42)));
        TextView heading=TvUi.label(this,series?"Сериалы":"Фильмы",26,Color.WHITE);heading.setTypeface(Typeface.DEFAULT,Typeface.BOLD);heading.setPadding(dp(12),0,0,0);bar.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
        Button refresh=TvUi.button(this,"Обновить");refresh.setOnClickListener(v->load(true));bar.addView(refresh,new LinearLayout.LayoutParams(dp(102),dp(42)));
        art=TvUi.button(this,"TMDB");art.setOnClickListener(v->credentials());bar.addView(art,new LinearLayout.LayoutParams(dp(82),dp(42)));
        Button recent=TvUi.button(this,"Продолжить");recent.setOnClickListener(v->recent());bar.addView(recent,new LinearLayout.LayoutParams(dp(112),dp(42)));
        root.addView(bar);
        LinearLayout controls=new LinearLayout(this);controls.setGravity(Gravity.CENTER_VERTICAL);query=new EditText(this);query.setSingleLine(true);query.setTextColor(Color.WHITE);query.setTextSize(15);query.setHint("Название в каталоге");query.setHintTextColor(TvUi.MUTED);
        query.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(128)});
        if(state!=null)query.setText(state.getString("query",""));
        query.setImeOptions(EditorInfo.IME_ACTION_SEARCH);query.setOnEditorActionListener((v,a,e)->{if(a!=EditorInfo.IME_ACTION_SEARCH)return false;render();return true;});
        controls.addView(query,new LinearLayout.LayoutParams(0,dp(42),1));
        Button find=TvUi.button(this,"Найти");find.setOnClickListener(v->render());controls.addView(find,new LinearLayout.LayoutParams(dp(76),dp(42)));
        Button open=TvUi.button(this,"Открытое кино");open.setOnClickListener(v->startActivity(new Intent(this,CinemaActivity.class).putExtra("series",series)));controls.addView(open,new LinearLayout.LayoutParams(dp(138),dp(42)));
        Button file=TvUi.button(this,"Свой файл");file.setOnClickListener(v->startActivity(new Intent(this,TorrentActivity.class)));controls.addView(file,new LinearLayout.LayoutParams(dp(105),dp(42)));root.addView(controls);
        LinearLayout tabs=new LinearLayout(this);tabs.setGravity(Gravity.CENTER_VERTICAL);
        section=TvUi.label(this,"Каталог",19,Color.WHITE);section.setTypeface(Typeface.DEFAULT,Typeface.BOLD);section.setSingleLine(true);section.setEllipsize(TextUtils.TruncateAt.END);
        tabs.addView(section,new LinearLayout.LayoutParams(0,dp(42),1));
        sort=TvUi.button(this,popular?"По сидам":"По источникам");sort.setOnClickListener(v->{popular=!popular;sort.setText(popular?"По сидам":"По источникам");render();});tabs.addView(sort,new LinearLayout.LayoutParams(dp(130),dp(38)));
        Button qualities=TvUi.button(this,quality==0?"Качество":quality+"p");qualities.setOnClickListener(v->{
            String[] names={"Любое","480p","576p","720p","1080p","2160p"};int[] values={0,480,576,720,1080,2160};
            new AlertDialog.Builder(this).setTitle("Качество по названию раздачи").setItems(names,(d,i)->{quality=values[i];qualities.setText(quality==0?"Качество":quality+"p");render();}).setNegativeButton("Назад",null).show();
        });tabs.addView(qualities,new LinearLayout.LayoutParams(dp(100),dp(38)));
        saved=TvUi.button(this,savedOnly?"Все":"Избранное");saved.setOnClickListener(v->{savedOnly=!savedOnly;saved.setText(savedOnly?"Все":"Избранное");render();});tabs.addView(saved,new LinearLayout.LayoutParams(dp(112),dp(38)));
        Button similar=TvUi.button(this,"Похожие");similar.setOnClickListener(v->similar());tabs.addView(similar,new LinearLayout.LayoutParams(dp(95),dp(38)));
        Button source=TvUi.button(this,sourceFilter.isEmpty()?"Источники":sourceFilter);source.setSingleLine(true);source.setEllipsize(TextUtils.TruncateAt.END);
        source.setOnClickListener(v->{
            String[] options=series?new String[]{"Все источники","Rutor","RuTracker"}:new String[]{"Все источники","Rutor","RuTracker","Internet Archive"};
            new AlertDialog.Builder(this).setTitle("Источник каталога").setItems(options,(d,n)->{sourceFilter=n==0?"":options[n];source.setText(n==0?"Источники":options[n]);render();}).setNegativeButton("Назад",null).show();
        });
        tabs.addView(source,new LinearLayout.LayoutParams(dp(106),dp(38)));root.addView(tabs);
        status=TvUi.label(this,"",12,TvUi.MUTED);status.setMaxLines(2);root.addView(status);
        FrameLayout content=new FrameLayout(this);
        grid=new GridView(this);grid.setNumColumns(GridView.AUTO_FIT);grid.setColumnWidth(dp(145));grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);grid.setHorizontalSpacing(dp(10));grid.setVerticalSpacing(dp(10));grid.setPadding(dp(2),dp(8),dp(2),dp(8));grid.setClipToPadding(false);
        grid.setSelector(TvUi.shape(this,Color.TRANSPARENT,TvUi.ACCENT));grid.setDrawSelectorOnTop(true);
        grid.setOnItemClickListener((parent,v,pos,id)->{if(pos>=0&&pos<works.size())details(works.get(pos));});
        grid.setOnItemLongClickListener((parent,v,pos,id)->{if(pos>=0&&pos<works.size()){toggle(works.get(pos));return true;}return false;});
        content.addView(grid,new FrameLayout.LayoutParams(-1,-1));
        empty=TvUi.label(this,"Загрузка каталога…",18,TvUi.MUTED);empty.setGravity(Gravity.CENTER);content.addView(empty,new FrameLayout.LayoutParams(-1,-1));grid.setEmptyView(empty);
        root.addView(content,new LinearLayout.LayoutParams(-1,0,1));SafeInsets.apply(root);setContentView(root);
    }
    private int dp(int x){return TvUi.dp(this,x);}
    private void cancel(){generation++;for(Future<?> f:tasks)f.cancel(true);tasks.clear();pool.purge();refreshing=false;}
    private boolean retryDue(String source){
        long now=System.currentTimeMillis(),elapsed=android.os.SystemClock.elapsedRealtime();
        return CatalogRetry.due(fetchedAt.getOrDefault(source,0L),now,failedAt.containsKey(source),failedAt.getOrDefault(source,-1L),elapsed);
    }
    private boolean failedRetryDue(String source){return failedAt.containsKey(source)&&retryDue(source);}
    private void load(boolean force){
        if(force&&refreshing)return;
        if(force)metadata.entrySet().removeIf(e->e.getValue()==null);
        cancel();int token=generation;refreshing=true;
        long now=System.currentTimeMillis();
        fetchedAt.entrySet().removeIf(e->!CatalogCache.usable(e.getValue(),now));
        rows.removeIf(r->!fetchedAt.containsKey(r.source));
        states.clear();states.put(TrackerBrowse.RUTOR,"загрузка");states.put(TrackerBrowse.RT,"загрузка");
        if(!series)states.put(ARCHIVE,"загрузка");render();
        submit(TrackerBrowse.RUTOR,token,force||failedRetryDue(TrackerBrowse.RUTOR),()->TrackerBrowse.rutor(series));
        submit(TrackerBrowse.RT,token,force||failedRetryDue(TrackerBrowse.RT),()->TrackerBrowse.rutracker(series));
        if(!series)submit(ARCHIVE,token,force||failedRetryDue(ARCHIVE),()->{
            boolean russian=true,partial=false;
            ArchiveTorrentIndex.Page page=ArchiveTorrentIndex.search("",true,1);
            if(page.rows.isEmpty()){russian=false;page=ArchiveTorrentIndex.search("",false,1);}
            List<TrackerLibrary.Release> result=new ArrayList<>();
            Set<String> seen=new HashSet<>();
            for(int n=1;n<=3;n++){
                for(ArchiveTorrentIndex.Entry e:page.rows)if(seen.add(e.id))result.add(new TrackerLibrary.Release(ARCHIVE,e.id,e.title,-1,false));
                if(!page.more||n==3||Thread.currentThread().isInterrupted())break;
                try{page=ArchiveTorrentIndex.search("",russian,n+1);}catch(Exception e){partial=true;break;}
            }
            return new TrackerBrowse.Result(result,partial);
        });
    }
    private interface Load{TrackerBrowse.Result get()throws Exception;}
    private void submit(String name,int token,boolean force,Load load){
        if(!force&&failedAt.containsKey(name)&&!retryDue(name)){
            publish(name,token,null,"пауза перед повтором",true,0);return;
        }
        try{tasks.add(pool.submit(()->{
            long now=System.currentTimeMillis();
            CatalogCache.Snapshot cached=CatalogCache.read(cacheDir,name,series,now);
            if(Thread.currentThread().isInterrupted())return;
            if(cached!=null){
                List<TrackerLibrary.Release> previous=new ArrayList<>();
                for(CatalogCache.Row row:cached.rows)previous.add(new TrackerLibrary.Release(name,row.id,row.title,row.seeds,series));
                boolean fresh=!force&&cached.fresh(now);
                publish(name,token,previous,fresh?"кэш "+previous.size():"обновление (кэш)",fresh,cached.savedAt);
                if(fresh)return;
            }
            try{
                TrackerBrowse.Result response=load.get();
                List<TrackerLibrary.Release> items=response.rows;
                if(Thread.currentThread().isInterrupted())return;
                List<TrackerLibrary.Release> result=new ArrayList<>();
                List<CatalogCache.Row> stored=new ArrayList<>();
                Set<String> ids=new HashSet<>();
                for(TrackerLibrary.Release row:items){
                    if(result.size()>=CatalogCache.MAX_ROWS)break;
                    if(!name.equals(row.source)||row.series!=series||!ids.add(row.id))continue;
                    result.add(row);stored.add(new CatalogCache.Row(row.id,row.raw,row.seeds));
                }
                long saved=System.currentTimeMillis();String note="";
                // An empty page may indicate markup changes rather than an empty catalogue.
                // Keep the previous non-empty snapshot until provider fixtures establish that distinction.
                if(result.isEmpty()){
                    publish(name,token,null,"нет новых записей",true,0);return;
                }
                if(response.partial){publishPartial(name,token,result,saved);return;}
                try{CatalogCache.write(cacheDir,name,series,saved,stored);}catch(IOException e){note=" (без кэша)";}
                if(Thread.currentThread().isInterrupted())return;
                publish(name,token,result,result.size()+" записей"+note,true,saved);
            }catch(Exception e){
                if(!Thread.currentThread().isInterrupted())publish(name,token,null,"недоступен",true,0);
            }
        }));}catch(RejectedExecutionException e){publish(name,token,null,"занят, повторите обновление",true,0);}
    }
    private void publishPartial(String name,int token,List<TrackerLibrary.Release> incoming,long saved){
        runOnUiThread(()->{
            if(!active||token!=generation||isDestroyed())return;
            List<TrackerLibrary.Release> previous=new ArrayList<>();
            for(TrackerLibrary.Release row:rows)if(name.equals(row.source))previous.add(row);
            List<TrackerLibrary.Release> merged=CatalogRefresh.merge(previous,incoming,true,CatalogCache.MAX_ROWS,r->r.id);
            rows.removeIf(r->name.equals(r.source));rows.addAll(merged);
            // Do not renew the age of stale data or overwrite the last full disk snapshot.
            fetchedAt.putIfAbsent(name,saved);
            failedAt.put(name,android.os.SystemClock.elapsedRealtime());
            states.put(name,"частично: "+incoming.size()+" новых / "+merged.size()+" всего");
            refreshing=states.values().stream().anyMatch(v->v.equals("загрузка")||v.startsWith("обновление"));
            render();
        });
    }
    private void publish(String name,int token,List<TrackerLibrary.Release> result,String message,boolean done,long saved){
        runOnUiThread(()->{
            if(!active||token!=generation||isDestroyed())return;
            if(result!=null){
                if(saved>=fetchedAt.getOrDefault(name,0L)){
                    rows.removeIf(r->name.equals(r.source));rows.addAll(result);
                    if(saved>0)fetchedAt.put(name,saved);
                }
            }else if(rows.stream().anyMatch(r->name.equals(r.source)))messageWithCache(name,message);
            if(result!=null||rows.stream().noneMatch(r->name.equals(r.source)))states.put(name,message);
            if(done){if(result==null&&!message.equals("пауза перед повтором"))failedAt.put(name,android.os.SystemClock.elapsedRealtime());else if(result!=null&&!message.startsWith("кэш "))failedAt.remove(name);refreshing=states.values().stream().anyMatch(v->v.equals("загрузка")||v.startsWith("обновление"));}
            render();
        });
    }
    private void messageWithCache(String name,String message){states.put(name,message+" (старые данные)");}
    private void recent(){
        android.content.SharedPreferences prefs=getSharedPreferences("archive_recent",MODE_PRIVATE);
        ArchiveRecent h=ArchiveRecent.decode(prefs.getString("entries",""));
        List<ArchiveRecent.Entry> entries=h.entries();
        if(entries.isEmpty()){new AlertDialog.Builder(this).setTitle("Продолжить просмотр").setMessage("Здесь появятся незавершённые открытые раздачи Internet Archive. Свои .torrent можно открыть повторно.").setPositiveButton("Закрыть",null).show();return;}
        String[] labels=new String[entries.size()];
        for(int i=0;i<labels.length;i++){
            ArchiveRecent.Entry e=entries.get(i);long sec=e.position/1000;
            labels[i]=e.title+"\n"+String.format(Locale.ROOT,"%d:%02d:%02d",sec/3600,(sec/60)%60,sec%60);
        }
        new AlertDialog.Builder(this).setTitle("Продолжить просмотр").setItems(labels,(d,i)->{
            ArchiveRecent.Entry e=entries.get(i);
            startActivity(new Intent(this,TorrentActivity.class).putExtra("archive_id",e.id).putExtra("recent_digest",e.digest).putExtra("recent_index",e.index));
        }).setNegativeButton("Назад",null).setNeutralButton("Очистить список",(d,w)->new AlertDialog.Builder(this).setTitle("Очистить список?")
            .setMessage("Удалятся только записи из списка продолжения открытых раздач. Позиции для своих .torrent сохранятся.")
            .setNegativeButton("Отмена",null).setPositiveButton("Очистить",(a,b)->prefs.edit().remove("entries").apply()).show()).show();
    }
    private void credentials(){
        EditText token=new EditText(this);token.setSingleLine(true);token.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        token.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(2048)});
        new AlertDialog.Builder(this).setTitle("Постеры и описания TMDB")
            .setMessage("Необязательно. Введите собственный API Read Access Token. Он хранится только до завершения процесса приложения. Публичные метаданные кэшируются до 7 суток, токен не сохраняется. Данные и постеры предоставлены TMDB; проект не связан с TMDB.")
            .setView(token).setNegativeButton("Отмена",null).setNeutralButton("Отключить запросы",(d,w)->setCredential(""))
            .setPositiveButton("Применить",(d,w)->{
                String v=token.getText().toString().trim();token.setText("");
                if(!v.matches("[A-Za-z0-9._~-]{20,2048}")){Toast.makeText(this,"Некорректный токен",Toast.LENGTH_SHORT).show();return;}
                setCredential(v);
            }).show();
    }
    private void setCredential(String token){
        MovieMetadata.token=token;metaGeneration++;metaPool.getQueue().clear();metadata.clear();loading.clear();render();
    }
    private void requestMeta(TrackerLibrary.Work w){
        String credential=MovieMetadata.token,k=w.first.key();
        if(w.first.year.isEmpty()||metadata.containsKey(k)||!loading.add(k))return;
        int epoch=metaGeneration;
        try{metaPool.execute(()->{
            MovieMetadata.Entry data=null;
            MetadataDisk.Entry cached=MetadataDisk.read(metadataDir,k,System.currentTimeMillis());
            if(cached!=null)data=new MovieMetadata.Entry(cached.id,cached.poster,cached.overview,cached.genres);
            else if(!credential.isEmpty())try{
                data=MovieMetadata.fetch(w.first,credential);
                if(data!=null)try{MetadataDisk.write(metadataDir,k,new MetadataDisk.Entry(data.id,data.poster,data.overview,data.genres),System.currentTimeMillis());}catch(IOException ignored){}
            }catch(Exception ignored){}
            MovieMetadata.Entry result=data;
            runOnUiThread(()->{
                if(isDestroyed()||epoch!=metaGeneration)return;loading.remove(k);metadata.put(k,result);
                // Only update matching visible cells; no grid rebuild or focus movement.
                if(!active)return;
                for(int i=0;i<grid.getChildCount();i++){
                    View child=grid.getChildAt(i);
                    if(child.getTag() instanceof Object[]&&((Object[])child.getTag()).length==5&&k.equals(((Object[])child.getTag())[4])){
                        ImageView image=(ImageView)((Object[])child.getTag())[0];
                        ArtworkLoader.bind(image,result==null?"":result.poster);
                    }
                }
            });
        });}catch(RejectedExecutionException e){loading.remove(k);}
    }
    private void render(){
        String oldKey=null;int selected=grid.getSelectedItemPosition();
        if(selected>=0&&selected<works.size())oldKey=works.get(selected).first.key();
        List<TrackerLibrary.Release> filtered=new ArrayList<>();
        for(TrackerLibrary.Release r:rows)if((sourceFilter.isEmpty()||sourceFilter.equals(r.source))&&ReleaseFacts.matches(r.raw,quality))filtered.add(r);
        works=TrackerLibrary.group(filtered,query.getText().toString(),popular);
        if(savedOnly)works.removeIf(w->!favorites.contains(w.first.key()));
        section.setText(savedOnly?"Избранное":popular?"Популярные раздачи":"Каталог источников");
        StringBuilder text=new StringBuilder();for(Map.Entry<String,String> s:states.entrySet()){if(text.length()>0)text.append("   ");text.append(s.getKey()).append(": ").append(s.getValue());}
        text.append("   |   ").append(works.size()).append(" произведений");if(!MovieMetadata.token.isEmpty())text.append("   |   TMDB");
        status.setText(text);
        empty.setText(refreshing?"Загрузка каталога…":savedOnly?"Здесь появятся сохранённые произведения":query.length()>0?"Ничего не найдено в загруженных записях":"Нет доступных записей. Обновите каталог или откройте свой файл.");
        adapter=new ArrayAdapter<TrackerLibrary.Work>(this,0,new ArrayList<>(works)){
            @Override public View getView(int pos,View recycled,ViewGroup parent){
                LinearLayout card;ImageView image;TextView fallback,title,meta;
                if(recycled instanceof LinearLayout&&recycled.getTag() instanceof Object[]){
                    card=(LinearLayout)recycled;Object[] a=(Object[])card.getTag();image=(ImageView)a[0];fallback=(TextView)a[1];title=(TextView)a[2];meta=(TextView)a[3];
                }else{
                    card=new LinearLayout(TrackerLibraryActivity.this);card.setOrientation(LinearLayout.VERTICAL);card.setPadding(dp(5),dp(5),dp(5),dp(5));card.setBackground(TvUi.shape(TrackerLibraryActivity.this,TvUi.PANEL,Color.TRANSPARENT));card.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
                    FrameLayout cover=new FrameLayout(TrackerLibraryActivity.this);cover.setBackground(TvUi.shape(TrackerLibraryActivity.this,TvUi.SURFACE,Color.TRANSPARENT));cover.setClipToOutline(true);
                    fallback=TvUi.label(TrackerLibraryActivity.this,"",20,TvUi.MUTED);fallback.setTypeface(Typeface.DEFAULT,Typeface.BOLD);fallback.setGravity(Gravity.CENTER);fallback.setMaxLines(3);fallback.setPadding(dp(10),dp(8),dp(10),dp(8));cover.addView(fallback,new FrameLayout.LayoutParams(-1,-1));
                    image=new ImageView(TrackerLibraryActivity.this);image.setScaleType(ImageView.ScaleType.CENTER_CROP);cover.addView(image,new FrameLayout.LayoutParams(-1,-1));
                    card.addView(cover,new LinearLayout.LayoutParams(-1,dp(164)));
                    title=TvUi.label(TrackerLibraryActivity.this,"",15,Color.WHITE);title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.END);title.setPadding(dp(4),dp(6),dp(4),0);card.addView(title,new LinearLayout.LayoutParams(-1,dp(46)));
                    meta=TvUi.label(TrackerLibraryActivity.this,"",12,TvUi.MUTED);meta.setMaxLines(2);meta.setPadding(dp(4),0,dp(4),dp(3));card.addView(meta,new LinearLayout.LayoutParams(-1,dp(36)));card.setTag(new Object[]{image,fallback,title,meta,null});
                }
                TrackerLibrary.Work w=getItem(pos);String key=w.first.key();((Object[])card.getTag())[4]=key;
                fallback.setText(w.first.title);title.setText((favorites.contains(key)?"★ ":"")+w.first.title+(w.first.year.isEmpty()?"":" ("+w.first.year+")"));
                meta.setText(archive(w)!=null?"Открытая раздача":w.sources()+"\n"+w.releases.size()+" вар. "+(w.seedCount()<0?"":" / "+w.seedCount()+" сидов"));
                MovieMetadata.Entry m=metadata.get(key);ArtworkLoader.bind(image,m==null?"":m.poster);requestMeta(w);return card;
            }
        };
        grid.setAdapter(adapter);
        if(oldKey!=null){for(int i=0;i<works.size();i++)if(oldKey.equals(works.get(i).first.key())){grid.setSelection(i);break;}}
    }
    private TrackerLibrary.Release archive(TrackerLibrary.Work w){for(TrackerLibrary.Release r:w.releases)if(ARCHIVE.equals(r.source))return r;return null;}
    private void toggle(TrackerLibrary.Work w){
        String k=w.first.key();
        if(!favorites.remove(k)){if(favorites.size()>=300){Toast.makeText(this,"Избранное заполнено",Toast.LENGTH_SHORT).show();return;}favorites.add(k);}
        getPreferences(MODE_PRIVATE).edit().putStringSet("favorites",new HashSet<>(favorites)).apply();render();
    }
    private void similar(){
        Map<String,Set<Integer>> genres=new HashMap<>();
        for(Map.Entry<String,MovieMetadata.Entry> e:metadata.entrySet())if(e.getValue()!=null&&!e.getValue().genres.isEmpty())genres.put(e.getKey(),e.getValue().genres);
        Map<String,TrackerLibrary.Work> byKey=new LinkedHashMap<>();
        List<TrackerLibrary.Release> candidates=new ArrayList<>();
        for(TrackerLibrary.Release r:rows)if((sourceFilter.isEmpty()||sourceFilter.equals(r.source))&&ReleaseFacts.matches(r.raw,quality))candidates.add(r);
        for(TrackerLibrary.Work w:TrackerLibrary.group(candidates,"",true))byKey.put(w.first.key(),w);
        List<String> ranked=GenreTaste.rank(new ArrayList<>(byKey.keySet()),favorites,genres,12);
        if(ranked.isEmpty()){
            new AlertDialog.Builder(this).setTitle("Похожие на избранное").setMessage("Для подборки нужны известные жанры TMDB. Добавьте произведения с загруженными метаданными в избранное и откройте другие карточки. Если совпадений пока нет, ничего не подставляем автоматически.").setPositiveButton("Закрыть",null).show();return;
        }
        String[] labels=new String[ranked.size()];
        for(int i=0;i<labels.length;i++){TrackerLibrary.Release r=byKey.get(ranked.get(i)).first;labels[i]=r.title+(r.year.isEmpty()?"":" ("+r.year+")");}
        new AlertDialog.Builder(this).setTitle("Похожие на избранное").setItems(labels,(d,i)->details(byKey.get(ranked.get(i)))).setNegativeButton("Назад",null).show();
    }
    private void details(TrackerLibrary.Work work){
        MovieMetadata.Entry m=metadata.get(work.first.key());TrackerLibrary.Release a=archive(work);
        String slot=SavedTorrentKey.slot(work.first.key());boolean linked=SavedDescriptor.exists(this,slot);
        ScrollView scroll=new ScrollView(this);LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.HORIZONTAL);body.setPadding(dp(16),dp(8),dp(16),dp(8));
        FrameLayout cover=new FrameLayout(this);cover.setBackground(TvUi.shape(this,TvUi.SURFACE,Color.TRANSPARENT));cover.setClipToOutline(true);
        TextView fallback=TvUi.label(this,work.first.title,18,TvUi.MUTED);fallback.setGravity(Gravity.CENTER);fallback.setMaxLines(5);fallback.setPadding(dp(8),dp(8),dp(8),dp(8));cover.addView(fallback,new FrameLayout.LayoutParams(-1,-1));
        ImageView poster=new ImageView(this);poster.setScaleType(ImageView.ScaleType.CENTER_CROP);cover.addView(poster,new FrameLayout.LayoutParams(-1,-1));ArtworkLoader.bind(poster,m==null?"":m.poster);
        body.addView(cover,new LinearLayout.LayoutParams(dp(124),dp(180)));
        LinearLayout info=new LinearLayout(this);info.setOrientation(LinearLayout.VERTICAL);info.setPadding(dp(14),0,0,0);
        TextView name=TvUi.label(this,work.first.title,22,Color.WHITE);name.setTypeface(Typeface.DEFAULT,Typeface.BOLD);info.addView(name);
        TextView facts=TvUi.label(this,(work.first.year.isEmpty()?"":work.first.year+"  /  ")+(work.first.series?"Сериал":"Фильм")+"  /  "+work.sources(),14,TvUi.MUTED);info.addView(facts);
        TextView availability=TvUi.label(this,linked?"Есть ваш сохранённый источник.":a!=null?"Открытая раздача: источник проверяется перед запуском.":"Сведения каталога. Возможность просмотра не подтверждена.",14,TvUi.MUTED);availability.setPadding(0,dp(8),0,dp(6));info.addView(availability);
        TextView description=TvUi.label(this,m==null||m.overview.isEmpty()?"Описание пока отсутствует.":m.overview+"\n\nДанные: TMDB",15,Color.WHITE);info.addView(description);
        body.addView(info,new LinearLayout.LayoutParams(0,-2,1));scroll.addView(body);
        AlertDialog d=new AlertDialog.Builder(this).setView(scroll)
            .setPositiveButton(linked||a!=null?"Смотреть":"Варианты",(dialog,w)->{if(linked)startActivity(new Intent(this,TorrentActivity.class).putExtra("saved_torrent_key",slot).putExtra("saved_torrent_label",work.first.title).putExtra("saved_torrent_play",true));else if(a!=null)startActivity(new Intent(this,TorrentActivity.class).putExtra("archive_id",a.id));else variants(work);})
            .setNeutralButton(favorites.contains(work.first.key())?"Убрать":"В избранное",(dialog,w)->toggle(work))
            .setNegativeButton("Назад",null).create();
        if(slot!=null){
            Button own=TvUi.button(this,linked?"Управлять своим источником":"Привязать свой .torrent");
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(42));lp.setMargins(0,dp(10),0,0);info.addView(own,lp);
            own.setOnClickListener(v->{d.dismiss();startActivity(new Intent(this,TorrentActivity.class).putExtra("saved_torrent_key",slot).putExtra("saved_torrent_label",work.first.title));});
        }
        if(a==null){
            Button searchOpen=TvUi.button(this,"Найти открытое видео");
            LinearLayout.LayoutParams action=new LinearLayout.LayoutParams(-1,dp(42));action.setMargins(0,dp(10),0,0);info.addView(searchOpen,action);
            searchOpen.setOnClickListener(v->{d.dismiss();startActivity(new Intent(this,TorrentActivity.class).putExtra("archive_query",work.first.title));});
        }
        d.show();
    }
    private android.content.SharedPreferences variantPrefs(){return getSharedPreferences("release_preferences_v1",MODE_PRIVATE);}
    private void variantPreferences(TrackerLibrary.Work work){
        final android.content.SharedPreferences prefs=variantPrefs();
        int audio=ReleaseRank.audioPreference(prefs.getInt("audio",0)),cap=ReleaseRank.qualityPreference(prefs.getInt("cap",0));
        String[] choices={"Язык: "+(audio==0?"любой":audio==1?"русский":"английский"),"Качество: "+(cap==0?"любое":cap+"p")};
        new AlertDialog.Builder(this).setTitle("Приоритеты вариантов").setItems(choices,(d,i)->{
            if(i==0)new AlertDialog.Builder(this).setTitle("Язык по явным отметкам в названии")
                .setItems(new String[]{"Любой","Русский","Английский"},(a,b)->{prefs.edit().putInt("audio",b).apply();variants(work);}).setNegativeButton("Назад",(a,b)->variantPreferences(work)).show();
            else{
                int[] heights={0,480,576,720,1080,2160};
                new AlertDialog.Builder(this).setTitle("Предпочтительное разрешение")
                    .setItems(new String[]{"Любое","480p","576p","720p","1080p","2160p"},(a,b)->{prefs.edit().putInt("cap",heights[b]).apply();variants(work);}).setNegativeButton("Назад",(a,b)->variantPreferences(work)).show();
            }
        }).setNegativeButton("К вариантам",(d,i)->variants(work)).show();
    }
    private void variants(TrackerLibrary.Work work){
        final int audio=ReleaseRank.audioPreference(variantPrefs().getInt("audio",0)),cap=ReleaseRank.qualityPreference(variantPrefs().getInt("cap",0));
        List<TrackerLibrary.Release> ordered=new ArrayList<>(work.releases);
        ordered.sort((a,b)->ReleaseRank.compare(ReleaseRank.language(a.raw),ReleaseFacts.height(a.raw),a.seeds,ReleaseRank.language(b.raw),ReleaseFacts.height(b.raw),b.seeds,audio,cap));
        String[] labels=new String[ordered.size()];
        for(int i=0;i<labels.length;i++){
            TrackerLibrary.Release r=ordered.get(i);String lang=ReleaseRank.label(ReleaseRank.language(r.raw)),height=ReleaseFacts.label(r.raw);
            labels[i]=r.source+(height.isEmpty()?"":" • "+height)+(lang.isEmpty()?"":" • "+lang)+(r.seeds<0?"":" • сиды: "+r.seeds)+"\n"+r.raw;
        }
        new AlertDialog.Builder(this).setTitle(work.first.title).setItems(labels,(d,w)->{
            TrackerLibrary.Release r=ordered.get(w);
            if(ARCHIVE.equals(r.source)){startActivity(new Intent(this,TorrentActivity.class).putExtra("archive_id",r.id));return;}
            new AlertDialog.Builder(this).setTitle("Сведения источника")
                .setMessage("Язык, качество и сиды взяты из сведений каталога. Доступность видео и права на распространение не подтверждены. Откройте страницу или воспроизведите свой разрешённый .torrent.")
                .setNegativeButton("Назад",(a,b)->variants(work))
                .setNeutralButton("Свой .torrent",(a,b)->startActivity(new Intent(this,TorrentActivity.class)))
                .setPositiveButton("Страница источника",(a,b)->{
                    try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(TrackerBrowse.topic(r))));}
                    catch(android.content.ActivityNotFoundException e){Toast.makeText(this,"Нет браузера на устройстве",Toast.LENGTH_LONG).show();}
                }).show();
        }).setNeutralButton("Приоритеты",(d,w)->variantPreferences(work)).setNegativeButton("Назад",null).show();
    }
    @Override protected void onResume(){super.onResume();active=true;if(states.isEmpty()||states.values().stream().anyMatch(v->v.equals("загрузка")||v.startsWith("обновление"))||retryDue(TrackerBrowse.RUTOR)||retryDue(TrackerBrowse.RT)||(!series&&retryDue(ARCHIVE)))load(false);else render();}
    @Override protected void onPause(){active=false;cancel();metaGeneration++;metaPool.getQueue().clear();loading.clear();super.onPause();}
    @Override protected void onDestroy(){cancel();pool.shutdownNow();metaPool.shutdownNow();super.onDestroy();}
    @Override protected void onSaveInstanceState(Bundle b){b.putBoolean("popular",popular);b.putBoolean("saved",savedOnly);b.putInt("quality",quality);b.putString("sourceFilter",sourceFilter);b.putString("query",query.getText().toString());super.onSaveInstanceState(b);}
}
