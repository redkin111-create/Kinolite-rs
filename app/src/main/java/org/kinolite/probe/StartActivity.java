package org.kinolite.probe;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.io.File;
import java.util.*;
import java.util.concurrent.*;

/** Offline-first launch surface. Only explicit clicks open a provider or start a player. */
public final class StartActivity extends Activity {
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private Future<?> pending;private int generation;private boolean active;
    private LinearLayout recentRow,openRow;
    private TextView recentNote,openNote;
    private Button tv;
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(TvUi.BG);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(20),dp(12),dp(20),dp(14));
        LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);
        TextView brand=TvUi.label(this,"KinoLite RS",20,TvUi.ACCENT);brand.setTypeface(Typeface.DEFAULT,Typeface.BOLD);header.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
        Button files=TvUi.button(this,"Мои файлы");files.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Мои файлы").setItems(new String[]{"Открыть файл или ссылку","Сохранённые источники"},(d,i)->startActivity(new Intent(this,i==0?TorrentActivity.class:SavedSourcesActivity.class))).setNegativeButton("Назад",null).show());header.addView(files,new LinearLayout.LayoutParams(dp(124),dp(40)));
        Button favorites=TvUi.button(this,"Избранное");favorites.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Избранное")
            .setItems(new String[]{"Фильмы","Сериалы"},(d,i)->library(i==1,true)).setNegativeButton("Назад",null).show());header.addView(favorites,new LinearLayout.LayoutParams(dp(110),dp(40)));
        root.addView(header);
        TextView heading=TvUi.label(this,"Что посмотрим?",28,Color.WHITE);heading.setTypeface(Typeface.DEFAULT,Typeface.BOLD);heading.setPadding(0,dp(8),0,dp(2));root.addView(heading);
        TextView sub=TvUi.label(this,"ТВ, фильмы и сериалы — в одном месте",15,TvUi.MUTED);root.addView(sub);
        LinearLayout nav=new LinearLayout(this);nav.setPadding(0,dp(10),0,dp(10));
        tv=navCard(nav,"Телевидение","Эфир и программа",()->startActivity(new Intent(this,HomeActivity.class)));
        navCard(nav,"Фильмы","Каталог и открытое кино",()->library(false,false));
        navCard(nav,"Сериалы","Каталог и серии",()->library(true,false));root.addView(nav);
        recentNote=shelfHeading(root,"Продолжить просмотр","Последние открытые раздачи");
        recentRow=new LinearLayout(this);root.addView(recentRow);
        openNote=shelfHeading(root,"Открытое кино","Подборка из сохранённого каталога");
        openRow=new LinearLayout(this);root.addView(openRow);
        Button browse=TvUi.button(this,"Все открытые фильмы");browse.setOnClickListener(v->startActivity(new Intent(this,CinemaActivity.class).putExtra("series",false)));root.addView(browse,new LinearLayout.LayoutParams(dp(212),dp(42)));
        scroll.addView(root);SafeInsets.apply(root);setContentView(scroll);
        if(state==null)tv.requestFocus();
    }
    private int dp(int value){return TvUi.dp(this,value);}
    private void library(boolean series,boolean saved){startActivity(new Intent(this,TrackerLibraryActivity.class).putExtra("series",series).putExtra("saved",saved));}
    private Button navCard(LinearLayout parent,String name,String hint,Runnable action){
        Button b=TvUi.button(this,name+"\n"+hint);b.setTextSize(17);b.setMaxLines(3);b.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);b.setPadding(dp(14),dp(6),dp(10),dp(6));b.setOnClickListener(v->action.run());
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(80),1);lp.setMargins(0,0,dp(8),0);parent.addView(b,lp);return b;
    }
    private TextView shelfHeading(LinearLayout root,String title,String note){
        TextView h=TvUi.label(this,title,20,Color.WHITE);h.setTypeface(Typeface.DEFAULT,Typeface.BOLD);h.setPadding(0,dp(8),0,dp(2));root.addView(h);
        TextView n=TvUi.label(this,note,13,TvUi.MUTED);n.setPadding(0,0,0,dp(6));root.addView(n);return n;
    }
    private void card(LinearLayout parent,String name,String hint,Runnable action){
        Button b=TvUi.button(this,name+"\n"+hint);b.setTextSize(15);b.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);b.setMaxLines(4);b.setEllipsize(TextUtils.TruncateAt.END);b.setPadding(dp(12),dp(6),dp(10),dp(6));b.setOnClickListener(v->action.run());
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(76),1);lp.setMargins(0,0,dp(8),dp(6));parent.addView(b,lp);
    }
    private void fill(){
        int request=++generation;if(pending!=null)pending.cancel(true);
        List<ArchiveRecent.Entry> entries=ArchiveRecent.decode(getSharedPreferences("archive_recent",MODE_PRIVATE).getString("entries","")).entries();
        recentRow.removeAllViews();recentNote.setText(entries.isEmpty()?"Пока нет незавершённых открытых раздач":"Возобновление после повторной проверки источника");
        for(ArchiveRecent.Entry e:entries.subList(0,Math.min(3,entries.size())))card(recentRow,e.title,HomeShelf.time(e.position),()->startActivity(new Intent(this,TorrentActivity.class).putExtra("archive_id",e.id).putExtra("recent_digest",e.digest).putExtra("recent_index",e.index)));
        Set<String> excluded=new HashSet<>();for(ArchiveRecent.Entry e:entries)excluded.add(e.id);
        openRow.removeAllViews();openNote.setText("Загрузка сохранённого списка…");
        pending=worker.submit(()->{
            CatalogCache.Snapshot snap=CatalogCache.read(new File(getCacheDir(),"catalog-v1"),"Internet Archive",false,System.currentTimeMillis());
            List<CatalogCache.Row> picks=snap==null?Collections.emptyList():HomeShelf.choose(snap.rows,excluded,r->r.id,3);
            runOnUiThread(()->{
                if(!active||isDestroyed()||request!=generation)return;
                openNote.setText(picks.isEmpty()?"Откройте каталог фильмов, чтобы получить подборку":"Из локального каталога • лицензия и доступ проверяются при открытии");
                for(CatalogCache.Row r:picks)card(openRow,r.title,"Проверить источник",()->startActivity(new Intent(this,TorrentActivity.class).putExtra("archive_id",r.id)));
            });
        });
    }
    @Override protected void onResume(){super.onResume();active=true;fill();}
    @Override protected void onPause(){active=false;generation++;if(pending!=null)pending.cancel(true);super.onPause();}
    @Override protected void onDestroy(){generation++;if(pending!=null)pending.cancel(true);worker.shutdownNow();super.onDestroy();}
}
