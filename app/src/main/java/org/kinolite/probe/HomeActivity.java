package org.kinolite.probe;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.ListView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.view.inputmethod.EditorInfo;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.Future;
import java.util.ArrayList;

/** Two sections only. All displayed provider states are real local states, not mock data. */
public final class HomeActivity extends Activity {
    private static final int BG = Color.rgb(17, 23, 29);
    private static final int PANEL = Color.rgb(35, 44, 53);
    private static final int ACCENT = Color.rgb(66, 211, 160);
    private static final String STATE_SECTION = "section";
    private int section = NativeCore.CHANNELS;
    private Button channels;
    private Button series;
    private TextView heading;
    private TextView status;
    private TextView guide;
    private Future<?> guidePending;
    private int guideGeneration;
    private ListView list;
    private EditText search;
    private Button more;
    private Button backToSeries;
    private Button localTv;
    private final ThreadPoolExecutor worker=new ThreadPoolExecutor(1,1,10,TimeUnit.SECONDS,new LinkedBlockingQueue<>());
    private boolean started;
    private Future<?> pending;
    private int generation;
    private String seriesId="", query="";
    private CatalogSnapshot snapshot=CatalogSnapshot.failure("not_configured");

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        if (saved != null && saved.getInt(STATE_SECTION) == NativeCore.SERIES) {
            section = NativeCore.SERIES;
        }
        if(saved!=null) query=saved.getString("query","");
        worker.allowCoreThreadTimeOut(true);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(24), dp(16), dp(24), dp(16));
        root.setBackgroundColor(BG);

        TextView title = label("KinoLite RS", 24, ACCENT);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        root.addView(title);
        // Diagnostics stays outside product navigation, available only in debug builds.
        if ((getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            title.setFocusable(true);
            title.setOnLongClickListener(v -> {
                startActivity(new Intent(this, MainActivity.class)); return true;
            });
        }

        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        channels = tab("Телеканалы", NativeCore.CHANNELS);
        series = tab("Сериалы", NativeCore.SERIES);
        channels.setId(View.generateViewId());
        series.setId(View.generateViewId());
        channels.setNextFocusRightId(series.getId());
        series.setNextFocusLeftId(channels.getId());
        LinearLayout.LayoutParams left = new LinearLayout.LayoutParams(0, dp(58), 1);
        left.setMargins(0, dp(16), dp(8), dp(12));
        LinearLayout.LayoutParams right = new LinearLayout.LayoutParams(0, dp(58), 1);
        right.setMargins(dp(8), dp(16), 0, dp(12));
        tabs.addView(channels, left);
        tabs.addView(series, right);
        root.addView(tabs);

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setGravity(Gravity.CENTER);
        panel.setPadding(dp(16), dp(12), dp(16), dp(12));
        panel.setBackground(shape(PANEL, Color.TRANSPARENT));
        heading = label("", 23, Color.WHITE);
        heading.setGravity(Gravity.CENTER);
        status = label("", 16, Color.rgb(194, 205, 215));
        status.setGravity(Gravity.CENTER);
        panel.addView(heading);
        panel.addView(status);
        localTv=tab("Мой плейлист IPTV",NativeCore.CHANNELS);
        localTv.setOnClickListener(v->startActivity(new Intent(this,IptvActivity.class)));
        panel.addView(localTv,new LinearLayout.LayoutParams(-1,-2));
        guide=label("",14,Color.LTGRAY);
        guide.setVisibility(View.GONE);
        panel.addView(guide);
        search=new EditText(this);
        search.setSingleLine(true); search.setHint("Поиск сериалов");
        search.setText(query); search.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(128)});
        search.setTextColor(Color.WHITE); search.setHintTextColor(Color.LTGRAY);
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        search.setOnEditorActionListener((v,action,event)-> {
            if(action!=EditorInfo.IME_ACTION_SEARCH) return false;
            query=search.getText().toString(); seriesId="";
            load(NativeCore.SERIES,query,""); return true;
        });
        panel.addView(search,new LinearLayout.LayoutParams(-1,-2));
        backToSeries=tab("К сериалам",NativeCore.SERIES);
        panel.addView(backToSeries);
        list=new ListView(this); list.setChoiceMode(ListView.CHOICE_MODE_SINGLE);
        list.setOnItemClickListener((parent,view,position,id)-> {
            if(position<0||position>=snapshot.items.size()) return;
            CatalogSnapshot.Item item=snapshot.items.get(position);
            if(section==NativeCore.SERIES && seriesId.isEmpty()) {
                seriesId=item.id;  load(NativeCore.EPISODES,seriesId,"");
            } else {
                if(section==NativeCore.CHANNELS) loadGuide(item.id);
                status.setText("Воспроизведение пока недоступно: источник не подтвердил право доступа.");
            }
        });
        panel.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        more=tab("Следующая страница",NativeCore.SERIES);
        more.setOnClickListener(v->{ if(!snapshot.nextCursor.isEmpty()) load(NativeCore.SERIES,query,snapshot.nextCursor); });
        panel.addView(more);
        root.addView(panel, new LinearLayout.LayoutParams(-1, 0, 1));
        SafeInsets.apply(root);
        setContentView(root);
        root.requestApplyInsets();
    }

    private Button tab(String text, int target) {
        Button b = new Button(this);
        b.setText(text); b.setTextSize(20); b.setAllCaps(false);
        b.setTextColor(Color.WHITE); b.setFocusable(true);
        b.setBackground(focusBackground());
        b.setOnClickListener(v -> showSection(target));
        return b;
    }

    private void showSection(int value) {
        section=value; seriesId="";
        channels.setSelected(value==NativeCore.CHANNELS);
        series.setSelected(value==NativeCore.SERIES);
        heading.setText(value==NativeCore.CHANNELS?"Телеканалы":"Сериалы");
        load(value,value==NativeCore.SERIES?query:"","");
    }

    private void load(int kind,String arg,String page) {
        if(!started) return;
        clearGuide();
        int request=++generation;
        if(pending!=null) pending.cancel(true);
        worker.purge();
        localTv.setVisibility(kind==NativeCore.CHANNELS?View.VISIBLE:View.GONE);
        search.setVisibility(kind==NativeCore.SERIES?View.VISIBLE:View.GONE);
        backToSeries.setVisibility(kind==NativeCore.EPISODES?View.VISIBLE:View.GONE);
        more.setVisibility(View.GONE);
        snapshot=CatalogSnapshot.failure("loading");
        list.setAdapter(null);
        status.setText("Загрузка…");
        pending=worker.submit(()-> {
            CatalogSnapshot data=CatalogSnapshot.parse(NativeCore.catalog(kind,arg,page),kind);
            runOnUiThread(()->{
                if(!started||isDestroyed()||request!=generation) return;
                snapshot=data;
                ArrayList<String> labels=new ArrayList<>(data.items.size());
                for(CatalogSnapshot.Item item:data.items) {
                    labels.add(kind==NativeCore.EPISODES?"Сезон "+item.season+" • Серия "+item.number+" — "+item.title:item.title);
                }
                list.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_list_item_activated_1,labels));
                status.setText(message(data));
                more.setVisibility(kind==NativeCore.SERIES&&!data.nextCursor.isEmpty()?View.VISIBLE:View.GONE);
            });
        });
    }

    private void clearGuide() {
        ++guideGeneration;
        if(guidePending!=null) {guidePending.cancel(true); guidePending=null;}
        worker.purge();
        guide.setText(""); guide.setVisibility(View.GONE);
    }

    private void loadGuide(String channelId) {
        if(!started) return;
        clearGuide();
        final int request=guideGeneration;
        guide.setVisibility(View.VISIBLE);
        guide.setText("Загрузка программы передач…");
        guidePending=worker.submit(()-> {
            String result=GuideSnapshot.describe(NativeCore.catalog(NativeCore.GUIDE,channelId,Long.toString(System.currentTimeMillis()/1000)));
            runOnUiThread(()->{
                if(started&&!isDestroyed()&&request==guideGeneration&&section==NativeCore.CHANNELS) guide.setText(result);
            });
        });
    }

    private String message(CatalogSnapshot data) {
        switch(data.status) {
            case "ok": return data.items.isEmpty()?"Ничего не найдено.":"";
            case "not_configured": return "Выберите собственный источник.\nВстроенный каталог пока не подключён.";
            case "sign_in_required": return "Требуется вход.";
            case "access_denied": return "Доступ не предоставлен.";
            case "network": return "Ошибка сети. Выберите раздел повторно.";
            case "native_error": return "Ядро Rust недоступно. Требуется проверка сборки.";
            default: return "Каталог недоступен.";
        }
    }

    @Override public void onBackPressed() {
        if(section==NativeCore.SERIES&&!seriesId.isEmpty()) { showSection(NativeCore.SERIES); return; }
        super.onBackPressed();
    }

    @Override protected void onStart() {
        super.onStart(); started=true;
        showSection(section);
        (section==NativeCore.SERIES?series:channels).requestFocus();
    }

    @Override protected void onStop() {
        started=false; ++generation;
        clearGuide();
        if(pending!=null) {pending.cancel(true); pending=null;}
        worker.purge();
        super.onStop();
    }

    @Override protected void onDestroy() {
        ++generation;
        clearGuide();
        if(pending!=null) pending.cancel(true);
        worker.shutdownNow();
        super.onDestroy();
    }

    private TextView label(String value, int sp, int color) {
        TextView t = new TextView(this);
        t.setText(value); t.setTextSize(sp); t.setTextColor(color);
        return t;
    }

    private GradientDrawable shape(int color, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color); d.setCornerRadius(dp(10)); d.setStroke(dp(2), stroke);
        return d;
    }

    private StateListDrawable focusBackground() {
        StateListDrawable d = new StateListDrawable();
        d.addState(new int[]{android.R.attr.state_focused}, shape(Color.rgb(38, 72, 66), ACCENT));
        d.addState(new int[]{android.R.attr.state_selected}, shape(PANEL, ACCENT));
        d.addState(new int[]{}, shape(PANEL, Color.TRANSPARENT));
        return d;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        out.putInt(STATE_SECTION, section);
        out.putString("query",query);
        super.onSaveInstanceState(out);
    }
}
