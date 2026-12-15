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
import java.util.*;

/** Offline-first launch surface. Only explicit clicks open a provider or start a player. */
public final class StartActivity extends Activity {
    private LinearLayout recentRow,openRow,recentShelf;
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
            .setItems(new String[]{"Фильмы","Сериалы"},(d,i)->media(i==1,true)).setNegativeButton("Назад",null).show());LinearLayout.LayoutParams favParams=new LinearLayout.LayoutParams(dp(110),dp(40));favParams.setMargins(dp(8),0,0,0);header.addView(favorites,favParams);
        root.addView(header);
        TextView heading=TvUi.label(this,"Смотреть",28,Color.WHITE);heading.setTypeface(Typeface.DEFAULT,Typeface.BOLD);heading.setPadding(0,dp(8),0,dp(2));root.addView(heading);
        TextView sub=TvUi.label(this,"Телевидение, кино и ваши файлы",15,TvUi.MUTED);root.addView(sub);
        LinearLayout nav=new LinearLayout(this);nav.setPadding(0,dp(10),0,dp(10));
        tv=navCard(nav,"Телевидение","Эфир и программа",()->startActivity(new Intent(this,HomeActivity.class)));
        navCard(nav,"Фильмы","Русскоязычное видео",()->russian(false));
        navCard(nav,"Сериалы","Русскоязычные серии",()->russian(true));root.addView(nav);
        recentShelf=new LinearLayout(this);recentShelf.setOrientation(LinearLayout.VERTICAL);root.addView(recentShelf);
        recentNote=shelfHeading(recentShelf,"Продолжить просмотр","");
        recentRow=new LinearLayout(this);recentShelf.addView(recentRow);recentShelf.setVisibility(View.GONE);
        openNote=shelfHeading(root,"Русское кино","Официальные публикации");
        openRow=new LinearLayout(this);root.addView(openRow);
        LinearLayout more=new LinearLayout(this);Button browse=TvUi.button(this,"Каталог фильмов");browse.setOnClickListener(v->media(false,false));more.addView(browse,new LinearLayout.LayoutParams(dp(166),dp(42)));Button releases=TvUi.button(this,"Каталоги раздач");releases.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Каталоги раздач").setItems(new String[]{"Фильмы","Сериалы"},(d,i)->library(i==1,false)).setNegativeButton("Назад",null).show());LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(dp(180),dp(42));rp.setMargins(dp(8),0,0,0);more.addView(releases,rp);root.addView(more);
        scroll.addView(root);SafeInsets.apply(root);setContentView(scroll);
        if(state==null)tv.requestFocus();
    }
    private int dp(int value){return TvUi.dp(this,value);}
    private void russian(boolean series){startActivity(new Intent(this,RussianCinemaActivity.class).putExtra("series",series));}
    private void media(boolean series,boolean saved){startActivity(new Intent(this,MediaLibraryActivity.class).putExtra("series",series).putExtra("saved",saved));}
    private void cinema(boolean series){startActivity(new Intent(this,CinemaActivity.class).putExtra("series",series));}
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
    private void previewCard(LinearLayout parent,OpenCinema.Entry item){
        LinearLayout tile=new LinearLayout(this);tile.setOrientation(LinearLayout.VERTICAL);
        tile.setPadding(dp(6),dp(6),dp(6),dp(8));tile.setFocusable(true);tile.setClickable(true);
        tile.setDescendantFocusability(android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        tile.setBackground(TvUi.focus(this));
        FrameLayout art=new FrameLayout(this);art.setBackgroundColor(TvUi.SURFACE);
        TextView fallback=TvUi.label(this,"▶",26,TvUi.MUTED);fallback.setGravity(Gravity.CENTER);
        art.addView(fallback,new FrameLayout.LayoutParams(-1,-1));
        ImageView image=new ImageView(this);image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        art.addView(image,new FrameLayout.LayoutParams(-1,-1));ArtworkLoader.bind(image,item.poster);
        tile.addView(art,new LinearLayout.LayoutParams(-1,dp(90)));
        TextView title=TvUi.label(this,item.title,16,Color.WHITE);title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        title.setMaxLines(1);title.setEllipsize(TextUtils.TruncateAt.END);title.setPadding(dp(4),dp(6),dp(4),0);tile.addView(title);
        TextView detail=TvUi.label(this,item.year+" • Открытое кино",12,TvUi.MUTED);detail.setPadding(dp(4),dp(2),dp(4),0);tile.addView(detail);
        tile.setContentDescription(item.title+", "+item.year);
        tile.setOnClickListener(v->startActivity(new Intent(this,CinemaActivity.class).putExtra("series",false).putExtra("open_entry",item.id)));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(0,0,dp(8),dp(8));parent.addView(tile,lp);
    }
    private void fill(){
        List<ArchiveRecent.Entry> entries=ArchiveRecent.decode(getSharedPreferences("archive_recent",MODE_PRIVATE).getString("entries","")).entries();
        recentRow.removeAllViews();recentShelf.setVisibility(entries.isEmpty()?View.GONE:View.VISIBLE);recentNote.setText("Возобновление после проверки источника");
        for(ArchiveRecent.Entry e:entries.subList(0,Math.min(3,entries.size())))card(recentRow,e.title,HomeShelf.time(e.position),()->startActivity(new Intent(this,TorrentActivity.class).putExtra("archive_id",e.id).putExtra("recent_digest",e.digest).putExtra("recent_index",e.index)));
        openRow.removeAllViews();openNote.setText("Мосфильм • плеер RUTUBE");List<RussianVideoCatalog.Work> films=RussianVideoCatalog.list(false,"");for(RussianVideoCatalog.Work item:films.subList(0,Math.min(3,films.size())))card(openRow,item.title,item.year+" • "+item.publisher,()->startActivity(new Intent(this,PublisherPlayerActivity.class).putExtra("work",item.key).putExtra("index",0)));
    }
    @Override protected void onResume(){super.onResume();fill();}
}
