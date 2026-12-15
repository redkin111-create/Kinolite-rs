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
    private Button importM3u;
    private boolean importing;
    private static final int PICK_M3U=201, PICK_XMLTV=202, PLAY_CHANNEL=203;
    private String channelQuery="",returnChannel="";
    private boolean restoreChannelFocus, updatingSearch;
    private Button groupButton;
    private String selectedGroup=null;
    private boolean favoritesOnly;
    private java.util.Map<String,String> channelKeys=java.util.Collections.emptyMap();
    private Button lastChannelButton;
    private final ArrayList<CatalogSnapshot.Item> visibleItems=new ArrayList<>();

    private Button backToSeries;
    private final ThreadPoolExecutor worker=new ThreadPoolExecutor(1,1,10,TimeUnit.SECONDS,new LinkedBlockingQueue<>());
    private boolean started;
    private Future<?> pending;
    private int generation;
    private String seriesId="", query="";
    private CatalogSnapshot snapshot=CatalogSnapshot.failure("not_configured");

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        // VOD screens own their state. The home catalogue remains IPTV.
        if(saved!=null) {query=saved.getString("query","");channelQuery=saved.getString("channel_query","");selectedGroup=saved.getString("selected_group");favoritesOnly=saved.getBoolean("favoritesOnly",false);returnChannel=saved.getString("return_channel","");restoreChannelFocus=!returnChannel.isEmpty();}
        worker.allowCoreThreadTimeOut(true);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(12), dp(6), dp(12), dp(6));
        root.setBackgroundColor(BG);

        TextView title = label("KinoLite RS", 19, ACCENT);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);
        header.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        root.addView(header,new LinearLayout.LayoutParams(-1,dp(44)));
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
        series.setOnClickListener(v->startActivity(new Intent(this,TrackerLibraryActivity.class).putExtra("series",true)));
        Button films=tab("Фильмы",NativeCore.SERIES);films.setOnClickListener(v->startActivity(new Intent(this,TrackerLibraryActivity.class).putExtra("series",false)));films.setId(View.generateViewId());
        channels.setId(View.generateViewId());
        series.setId(View.generateViewId());
        channels.setNextFocusRightId(films.getId());films.setNextFocusLeftId(channels.getId());films.setNextFocusRightId(series.getId());series.setNextFocusLeftId(films.getId());
        LinearLayout.LayoutParams left = new LinearLayout.LayoutParams(dp(112), dp(38));
        left.setMargins(0,0,dp(6),0);
        LinearLayout.LayoutParams right = new LinearLayout.LayoutParams(dp(92), dp(38));
        right.setMargins(0,0,0,0);
        tabs.addView(channels, left);
        LinearLayout.LayoutParams movieParams=new LinearLayout.LayoutParams(dp(84),dp(38));movieParams.setMargins(0,0,dp(6),0);tabs.addView(films,movieParams);
        tabs.addView(series, right);
        header.addView(tabs,new LinearLayout.LayoutParams(-2,-2));

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setGravity(Gravity.TOP);
        panel.setPadding(dp(8), dp(4), dp(8), dp(4));
        panel.setBackground(shape(PANEL, Color.TRANSPARENT));
        heading = label("", 23, Color.WHITE);
        heading.setGravity(Gravity.CENTER);
        status = label("", 16, Color.rgb(194, 205, 215));
        status.setGravity(Gravity.CENTER);
        heading.setVisibility(View.GONE);
        status.setTextSize(13);status.setGravity(Gravity.START);status.setVisibility(View.GONE);
        importM3u=tab("Источники",NativeCore.CHANNELS);
        importM3u.setOnClickListener(v -> sourceMenu());
        LinearLayout toolbar=new LinearLayout(this);toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.addView(importM3u,new LinearLayout.LayoutParams(dp(112),dp(40)));
        Button webLive=tab("Веб-эфиры",NativeCore.CHANNELS);webLive.setOnClickListener(v->OfficialLivePages.show(this));toolbar.addView(webLive,new LinearLayout.LayoutParams(dp(108),dp(40)));
        groupButton=tab("Все группы",NativeCore.CHANNELS);
        groupButton.setOnClickListener(v->chooseGroup());
        LinearLayout.LayoutParams groupParams=new LinearLayout.LayoutParams(dp(128),dp(40));groupParams.setMargins(dp(6),0,dp(6),0);
        groupButton.setSingleLine(true);groupButton.setEllipsize(android.text.TextUtils.TruncateAt.END);
        toolbar.addView(groupButton,groupParams);
        lastChannelButton=TvUi.button(this,"Последний канал");lastChannelButton.setSingleLine(true);lastChannelButton.setEllipsize(android.text.TextUtils.TruncateAt.END);lastChannelButton.setVisibility(View.GONE);
        guide=label("",14,Color.LTGRAY);
        guide.setVisibility(View.GONE);
        guide.setMaxLines(3);
        search=new EditText(this);
        search.setSingleLine(true); search.setHint("Поиск каналов");search.setTextSize(15);
        search.setText(query); search.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(128)});
        search.setTextColor(Color.WHITE); search.setHintTextColor(Color.LTGRAY);
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        search.setOnEditorActionListener((v,action,event)-> {
            if(action!=EditorInfo.IME_ACTION_SEARCH) return false;
            if(section==NativeCore.CHANNELS){list.requestFocus();return true;}
            query=search.getText().toString(); seriesId="";
            load(NativeCore.SERIES,query,""); return true;
        });
        search.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){
                if(!updatingSearch&&section==NativeCore.CHANNELS){channelQuery=s.toString();renderRows(NativeCore.CHANNELS);}
            }
            public void afterTextChanged(android.text.Editable e){}
        });
        toolbar.addView(search,new LinearLayout.LayoutParams(0,dp(40),1));
        panel.addView(toolbar,new LinearLayout.LayoutParams(-1,dp(44)));
        LinearLayout channelInfo=new LinearLayout(this);channelInfo.setGravity(Gravity.CENTER_VERTICAL);
        channelInfo.addView(status,new LinearLayout.LayoutParams(0,-2,1));
        channelInfo.addView(lastChannelButton,new LinearLayout.LayoutParams(dp(180),dp(36)));
        panel.addView(channelInfo,new LinearLayout.LayoutParams(-1,-2));panel.addView(guide);
        backToSeries=tab("К сериалам",NativeCore.SERIES);
        backToSeries.setOnClickListener(v->showSection(NativeCore.SERIES));panel.addView(backToSeries);
        list=new ListView(this); list.setChoiceMode(ListView.CHOICE_MODE_SINGLE);list.setItemsCanFocus(false);
        list.setSelector(TvUi.shape(this,0xff26483f,ACCENT));list.setDividerHeight(dp(1));
        list.setOnItemClickListener((parent,view,position,id)-> {
            if(importing||position<0||position>=visibleItems.size()) return;
            CatalogSnapshot.Item item=visibleItems.get(position);
            if(section==NativeCore.SERIES && seriesId.isEmpty()) {
                seriesId=item.id;  load(NativeCore.EPISODES,seriesId,"");
            } else {
                if(section==NativeCore.CHANNELS) {
                    Intent play=new Intent(this,IptvActivity.class);
                    play.putExtra("channel_id",item.id);
                    play.putExtra("channel_group",selectedGroup);
                    play.putExtra("channel_query",channelQuery);
                    play.putExtra("favoritesOnly",favoritesOnly);
                    returnChannel=item.id;restoreChannelFocus=true;
                    startActivityForResult(play,PLAY_CHANNEL);
                } else status.setText("Воспроизведение сериалов пока не подключено.");
            }
        });
        list.setOnItemLongClickListener((parent,view,position,id)->{
            if(section!=NativeCore.CHANNELS||importing||position<0||position>=visibleItems.size())return false;
            CatalogSnapshot.Item item=visibleItems.get(position);String key=channelKeys.get(item.id);
            boolean pinned=key!=null&&ChannelPreferences.favorites(this).contains(key);
            String[] actions=key==null?new String[]{"Программа передач"}:new String[]{"Программа передач",pinned?"Убрать из избранного":"В избранное"};
            new android.app.AlertDialog.Builder(this).setTitle(item.title).setItems(actions,(d,n)->{
                if(n==0){loadGuide(item.id);return;}
                if(!ChannelPreferences.toggle(this,key)){android.widget.Toast.makeText(this,"Избранное заполнено",android.widget.Toast.LENGTH_SHORT).show();return;}
                renderRows(NativeCore.CHANNELS);int at=ChannelNavigation.index(visibleItems,item.id);if(at>=0)list.setSelection(at);
            }).setNegativeButton("Назад",null).show();return true;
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
        b.setText(text); b.setTextSize(15);b.setMinHeight(0);b.setMinimumHeight(0);b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(dp(8),0,dp(8),0); b.setAllCaps(false);
        b.setTextColor(Color.WHITE); b.setFocusable(true);
        b.setBackground(focusBackground());
        b.setOnClickListener(v -> showSection(target));
        return b;
    }

    private void showSection(int value) {
        section=value; seriesId="";
        updatingSearch=true;search.setHint(value==NativeCore.CHANNELS?"Поиск каналов":"Поиск сериалов");search.setText(value==NativeCore.CHANNELS?channelQuery:query);updatingSearch=false;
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
        importM3u.setVisibility(kind==NativeCore.CHANNELS?View.VISIBLE:View.GONE);
        groupButton.setVisibility(View.GONE);lastChannelButton.setVisibility(View.GONE);channelKeys=java.util.Collections.emptyMap();
        search.setVisibility(kind==NativeCore.EPISODES?View.GONE:View.VISIBLE);
        backToSeries.setVisibility(kind==NativeCore.EPISODES?View.VISIBLE:View.GONE);
        more.setVisibility(View.GONE);
        snapshot=CatalogSnapshot.failure("loading");
        visibleItems.clear(); list.setAdapter(null);
        status.setVisibility(View.VISIBLE);status.setText("Загрузка…");
        pending=worker.submit(()-> {
            String restore=kind==NativeCore.CHANNELS?IptvSources.restore(getApplicationContext()):"ok";
            CatalogSnapshot data=kind==NativeCore.CHANNELS && !"ok".equals(restore) && !"not_configured".equals(restore)
                ?CatalogSnapshot.failure(restore):CatalogSnapshot.parse(NativeCore.catalog(kind,arg,page),kind);
            runOnUiThread(()->{
                if(!started||isDestroyed()||request!=generation) return;
                snapshot=data;
                if(kind==NativeCore.CHANNELS) {
                    if(selectedGroup!=null && data.items.stream().noneMatch(i->selectedGroup.equals(i.group))) selectedGroup=null;
                    channelKeys=ChannelPins.unique(data.items);
                    groupButton.setVisibility("ok".equals(data.status)?View.VISIBLE:View.GONE);
                }
                renderRows(kind);
                if(kind!=NativeCore.CHANNELS||!"ok".equals(data.status)){status.setText(message(data));status.setVisibility(status.length()>0?View.VISIBLE:View.GONE);}
                if(kind==NativeCore.CHANNELS&&restoreChannelFocus){
                    restoreChannelFocus=false;int index=ChannelNavigation.index(visibleItems,returnChannel);
                    if(index<0&&ChannelNavigation.index(snapshot.items,returnChannel)>=0){
                        selectedGroup=null;favoritesOnly=false;channelQuery="";updatingSearch=true;search.setText("");updatingSearch=false;
                        renderRows(kind);index=ChannelNavigation.index(visibleItems,returnChannel);
                    }
                    if(index>=0){list.requestFocus();list.setSelection(index);}
                }
                more.setVisibility(kind==NativeCore.SERIES&&!data.nextCursor.isEmpty()?View.VISIBLE:View.GONE);
            });
        });
    }

    private void renderRows(int kind) {
        visibleItems.clear();
        ArrayList<String> labels=new ArrayList<>();
        java.util.Set<String> pinned=java.util.Collections.emptySet();
        if(kind==NativeCore.CHANNELS)pinned=ChannelPins.ids(channelKeys,ChannelPreferences.favorites(this));
        for(CatalogSnapshot.Item item:snapshot.items) {
            if(kind==NativeCore.CHANNELS&&(!ChannelNavigation.matches(item,selectedGroup,channelQuery)||(favoritesOnly&&!pinned.contains(item.id))))continue;
            visibleItems.add(item);
            labels.add(kind==NativeCore.EPISODES?"Сезон "+item.season+" • Серия "+item.number+" — "+item.title:item.title);
        }
        groupButton.setText(favoritesOnly?"Избранное":selectedGroup==null?"Все группы":selectedGroup.isEmpty()?"Без группы":selectedGroup);
        if(kind==NativeCore.CHANNELS){
            list.setAdapter(TvUi.channels(this,new ArrayList<>(visibleItems),pinned));
            if("ok".equals(snapshot.status)){status.setText("Каналы: "+visibleItems.size()+" из "+snapshot.items.size()+(favoritesOnly?" · избранное":""));status.setVisibility(View.VISIBLE);}
            if(lastChannelButton!=null){
                String last=ChannelPins.resolve(channelKeys,ChannelPreferences.last(this));int at=ChannelNavigation.index(snapshot.items,last);
                lastChannelButton.setVisibility(at>=0?View.VISIBLE:View.GONE);
                if(at>=0){CatalogSnapshot.Item item=snapshot.items.get(at);lastChannelButton.setText("Последний: "+item.title);
                    lastChannelButton.setOnClickListener(v->{
                        if(importing||section!=NativeCore.CHANNELS)return;
                        Intent play=new Intent(this,IptvActivity.class).putExtra("channel_id",item.id);
                        returnChannel=item.id;restoreChannelFocus=true;startActivityForResult(play,PLAY_CHANNEL);
                    });}
            }
        }else list.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_list_item_activated_1,labels));
    }
    private void chooseGroup() {
        if(importing||section!=NativeCore.CHANNELS) return;
        ArrayList<String> keys=new ArrayList<>();
        for(CatalogSnapshot.Item item:snapshot.items) if(!keys.contains(item.group)) keys.add(item.group);
        ArrayList<String> labels=new ArrayList<>();labels.add("Все группы");labels.add("Избранное");
        for(String key:keys) labels.add(key.isEmpty()?"Без группы":key);
        new android.app.AlertDialog.Builder(this).setTitle("Группы телеканалов")
            .setItems(labels.toArray(new String[0]),(d,w)->{
                if(section!=NativeCore.CHANNELS||importing) return;
                favoritesOnly=w==1;selectedGroup=w<2?null:keys.get(w-2);clearGuide();renderRows(NativeCore.CHANNELS);
            }).setNegativeButton("Назад",null).show();
    }
    private void pickXmltv() {
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*"); intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try {startActivityForResult(intent,PICK_XMLTV);}
        catch(android.content.ActivityNotFoundException e) {status.setText("На устройстве нет выбора файлов.");}
    }
    private void sourceMenu() {
        if(importing) return;
        new android.app.AlertDialog.Builder(this).setTitle("Источник IPTV")
            .setItems(new String[]{"Импорт файла M3U","Добавить HTTPS-ссылку","Обновить по ссылке","Вернуть встроенный список","Выбрать XMLTV-файл","Удалить XMLTV","Добавить HTTPS XMLTV","Обновить XMLTV"},
                (dialog,which)->{
                    if(which==0) pickM3u();
                    else if(which==1) pickUrl();
                    else if(which==2) runSource(()->IptvSources.refresh(getApplicationContext()));
                    else if(which==4) pickXmltv();
                    else if(which==5) runSource(()->XmltvSource.clear(getApplicationContext()));
                    else if(which==6) pickGuideUrl();
                    else if(which==7) runSource(()->XmltvSource.refreshRemote(getApplicationContext()));
                    else new android.app.AlertDialog.Builder(this).setTitle("Заменить свой плейлист встроенным?")
                        .setNegativeButton("Отмена",null).setPositiveButton("Восстановить",
                            (d,w)->runSource(()->IptvSources.clear(getApplicationContext()))).show();
                }).show();
    }
    private void pickGuideUrl(){
        EditText url=new EditText(this);url.setSingleLine(true);
        url.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        url.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(4096)});url.setHint("https://…");
        new android.app.AlertDialog.Builder(this).setTitle("HTTPS-источник телепрограммы")
            .setMessage("XMLTV или XMLTV.GZ до 16 МиБ. Используйте разрешённый источник. Адрес хранится зашифрованным. Обновление при открытии телепрограммы, не в фоне.")
            .setView(url).setNegativeButton("Отмена",null).setPositiveButton("Загрузить",(d,w)->{
                String value=url.getText().toString().trim();url.setText("");
                runSource(()->XmltvSource.selectUrl(getApplicationContext(),value));
            }).show();
    }
    private void pickUrl() {
        EditText url=new EditText(this); url.setSingleLine(true);
        url.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI
            |android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        url.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(4096)});
        url.setHint("https://…");
        new android.app.AlertDialog.Builder(this).setTitle("Ссылка на ваш M3U")
            .setMessage("Используйте разрешённый источник. Ссылка и список будут сохранены в зашифрованном виде.")
            .setView(url).setNegativeButton("Отмена",null)
            .setPositiveButton("Загрузить",(d,w)->{
                String value=url.getText().toString().trim(); url.setText("");
                runSource(()->IptvSources.importUrl(getApplicationContext(),value));
            }).show();
    }
    private void pickM3u() {
        if(importing) return;
        new android.app.AlertDialog.Builder(this).setTitle("Импорт M3U")
            .setMessage("Выберите плейлист, который вы вправе использовать. Поддерживаются HTTPS-потоки. Список будет сохранён в зашифрованном виде.")
            .setNegativeButton("Отмена",null)
            .setPositiveButton("Выбрать файл",(dialog,which)->{
                Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("*/*");
                try { startActivityForResult(intent,PICK_M3U); }
                catch(android.content.ActivityNotFoundException e) { status.setText("На устройстве нет выбора файлов."); }
            }).show();
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(request==PLAY_CHANNEL){if(result==RESULT_OK&&data!=null&&data.getStringExtra("channel_id")!=null)returnChannel=data.getStringExtra("channel_id");restoreChannelFocus=true;return;}
        if(request==PICK_XMLTV&&result==RESULT_OK&&data!=null&&data.getData()!=null) {
            android.net.Uri selected=data.getData();
            runSource(()->XmltvSource.select(getApplicationContext(),selected)); return;
        }
        if(request!=PICK_M3U || result!=RESULT_OK || data==null || data.getData()==null || importing) return;
        android.net.Uri uri=data.getData();
        if(!"content".equals(uri.getScheme())) return;
        runSource(()->IptvSources.importFile(getApplicationContext(),uri));
    }
    private void runSource(java.util.function.Supplier<String> action) {
        if(importing||isDestroyed()) return;
        importing=true; importM3u.setEnabled(false);
        list.setEnabled(false);
        worker.submit(()->{
            final String resultCode=action.get();
            runOnUiThread(()->{
                if(isDestroyed()) return;
                importing=false; importM3u.setEnabled(true); list.setEnabled(true);
                if(started&&section==NativeCore.CHANNELS) showSection(NativeCore.CHANNELS);
                android.widget.Toast.makeText(this,"ok".equals(resultCode)?"Источник обновлён":importError(resultCode),
                    android.widget.Toast.LENGTH_LONG).show();
            });
        });
    }
    private String importError(String code) {
        switch(code) {
            case "too_large": return "Файл превышает 1 МиБ.";
            case "too_many_channels": return "Максимум 512 каналов.";
            case "unsupported_playlist": return "Нужен список HTTPS-каналов без дополнительных команд.";
            case "empty_playlist": return "В плейлисте нет каналов.";
            case "read_error": return "Не удалось прочитать файл.";
            case "storage_error": return "Ошибка защищённого хранения. Проверьте источник.";
            case "invalid_url": return "Нужна корректная HTTPS-ссылка.";
            case "network": return "Не удалось загрузить список. Редиректы не поддерживаются.";
            case "guide_error": return "Не удалось загрузить XMLTV: проверьте HTTPS, формат XML/GZIP и размер до 16 МиБ.";
            case "no_remote_guide": return "Выберите HTTPS-источник XMLTV перед обновлением.";
            case "no_remote_source": return "Встроенный или локальный список. Для обновления можно импортировать новый файл.";
            case "cancelled": return "Операция отменена.";
            case "native_error": return "Ядро Rust недоступно.";
            default: return "Некорректный M3U. Предыдущий список сохранён.";
        }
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
            String result=XmltvSource.describe(getApplicationContext(),channelId);
            runOnUiThread(()->{
                if(started&&!isDestroyed()&&request==guideGeneration&&section==NativeCore.CHANNELS) guide.setText(result);
            });
        });
    }

    private String message(CatalogSnapshot data) {
        switch(data.status) {
            case "ok": return data.items.isEmpty()?"Ничего не найдено.":"";
            case "not_configured": return section==NativeCore.CHANNELS?"Добавьте M3U-файл или HTTPS-ссылку.":"Каталог сериалов пока не подключён.";
            case "storage_error": return "Не удалось восстановить источник. Добавьте новый или удалите сохранённый.";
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
        out.putString("query",query);out.putString("channel_query",channelQuery);out.putString("selected_group",selectedGroup);out.putBoolean("favoritesOnly",favoritesOnly);out.putString("return_channel",returnChannel);
        super.onSaveInstanceState(out);
    }
}
