package org.kinolite.probe;
import android.app.*;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.util.*;

/** Source-first catalogue; each row has a publisher video rather than only metadata. */
public final class RussianCinemaActivity extends Activity {
    private boolean series;private EditText query;private ListView list;private TextView status;
    private List<RussianVideoCatalog.Work> rows=Collections.emptyList();
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);series=getIntent().getBooleanExtra("series",false);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(TvUi.BG);root.setPadding(dp(18),dp(10),dp(18),dp(10));
        LinearLayout bar=new LinearLayout(this);bar.setGravity(Gravity.CENTER_VERTICAL);
        Button back=TvUi.button(this,"Назад");back.setOnClickListener(v->finish());bar.addView(back,new LinearLayout.LayoutParams(dp(80),dp(42)));
        TextView title=TvUi.label(this,series?"Сериалы на русском":"Фильмы на русском",23,Color.WHITE);title.setPadding(dp(12),0,0,0);bar.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        Button all=TvUi.button(this,"Общий каталог");all.setOnClickListener(v->startActivity(new Intent(this,MediaLibraryActivity.class).putExtra("series",series)));bar.addView(all,new LinearLayout.LayoutParams(dp(150),dp(42)));root.addView(bar);
        LinearLayout search=new LinearLayout(this);query=new EditText(this);query.setSingleLine(true);query.setTextColor(Color.WHITE);query.setHintTextColor(TvUi.MUTED);query.setHint("Поиск по названию");
        query.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(128)});query.setImeOptions(EditorInfo.IME_ACTION_SEARCH);query.setOnEditorActionListener((v,a,e)->{if(a!=EditorInfo.IME_ACTION_SEARCH)return false;render();return true;});
        search.addView(query,new LinearLayout.LayoutParams(0,dp(42),1));Button find=TvUi.button(this,"Найти");find.setOnClickListener(v->render());search.addView(find,new LinearLayout.LayoutParams(dp(85),dp(42)));root.addView(search);
        status=TvUi.label(this,"",13,TvUi.MUTED);status.setPadding(0,dp(6),0,dp(6));root.addView(status);
        list=new ListView(this);list.setSelector(TvUi.shape(this,Color.TRANSPARENT,TvUi.ACCENT));list.setDrawSelectorOnTop(true);root.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        list.setOnItemClickListener((parent,v,pos,id)->{if(pos>=0&&pos<rows.size())choose(rows.get(pos));});
        Button more=TvUi.button(this,series?"Другие сериалы Star Media (сайт)":"Все фильмы Мосфильма (сайт)");more.setOnClickListener(v->external(series?"https://rutube.ru/u/starmedia/":"https://rutube.ru/u/mosfilmofficial/"));root.addView(more,new LinearLayout.LayoutParams(-1,dp(42)));
        SafeInsets.apply(root);setContentView(root);if(saved!=null)query.setText(saved.getString("q",""));render();list.requestFocus();
    }
    private int dp(int n){return TvUi.dp(this,n);}
    private void render(){
        rows=RussianVideoCatalog.list(series,query.getText().toString());
        status.setText(rows.size()+" • официальные публикации • доступность зависит от RUTUBE");
        List<String> labels=new ArrayList<>();for(RussianVideoCatalog.Work w:rows)labels.add(w.title+"\n"+w.year+" · "+w.publisher+" · "+(w.series?"Сезон 1 · "+w.videos.size()+" серий":w.videos.size()>1?"2 части":"Русский оригинал"));
        list.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_list_item_1,labels));
    }
    private void choose(RussianVideoCatalog.Work w){
        if(w.videos.size()==1){play(w,0);return;}
        String[] names=new String[w.videos.size()];for(int i=0;i<names.length;i++)names[i]=(w.series?"Серия ":"Часть ")+(i+1);
        new AlertDialog.Builder(this).setTitle(w.title+(w.series?" · сезон 1":"")).setItems(names,(d,i)->play(w,i)).setNegativeButton("Назад",null).show();
    }
    private void play(RussianVideoCatalog.Work w,int index){startActivity(new Intent(this,PublisherPlayerActivity.class).putExtra("work",w.key).putExtra("index",index));}
    private void external(String url){try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}catch(android.content.ActivityNotFoundException e){Toast.makeText(this,"Нет браузера",Toast.LENGTH_LONG).show();}}
    @Override protected void onSaveInstanceState(Bundle out){out.putString("q",query.getText().toString());super.onSaveInstanceState(out);}
}
