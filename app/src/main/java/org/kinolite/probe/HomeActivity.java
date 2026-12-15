package org.kinolite.probe;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

/** TV only. One catalogue, a focusable channel grid, and the existing single fullscreen player. */
public final class HomeActivity extends Activity {
    private static final int PICK_M3U=201,PICK_XMLTV=202,PLAY_CHANNEL=203;
    private final ThreadPoolExecutor worker=new ThreadPoolExecutor(1,1,10,TimeUnit.SECONDS,new LinkedBlockingQueue<>());
    private Future<?> pending,guidePending;
    private int generation,guideGeneration;
    private boolean started,importing,restoreChannelFocus,updatingSearch,favoritesOnly,federalOnly=true;
    private String channelQuery="",returnChannel="",selectedGroup=null;
    private CatalogSnapshot snapshot=CatalogSnapshot.failure("loading");
    private Map<String,String> channelKeys=Collections.emptyMap();
    private final ArrayList<CatalogSnapshot.Item> visibleItems=new ArrayList<>();
    private List<CatalogSnapshot.Item> directory=Collections.emptyList();
    private GridView list;
    private TextView status,guide,sectionTitle,emptyView;
    private EditText search;
    private Button importM3u,groupButton,lastChannelButton,allButton,federalButton,favoritesButton;
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);worker.allowCoreThreadTimeOut(true);
        if(saved!=null){
            channelQuery=saved.getString("channel_query","");selectedGroup=saved.getString("selected_group");
            favoritesOnly=saved.getBoolean("favoritesOnly",false);federalOnly=saved.getBoolean("federalOnly",true);
            returnChannel=saved.getString("return_channel","");restoreChannelFocus=!returnChannel.isEmpty();
        }
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(18),dp(10),dp(18),dp(8));root.setBackgroundColor(TvUi.BG);
        LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);
        TextView brand=TvUi.label(this,"KinoLite TV",24,Color.WHITE);brand.setTypeface(Typeface.DEFAULT,Typeface.BOLD);header.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
        lastChannelButton=TvUi.button(this,"Последний канал");lastChannelButton.setSingleLine(true);lastChannelButton.setEllipsize(TextUtils.TruncateAt.END);lastChannelButton.setVisibility(View.GONE);add(header,lastChannelButton,188);
        importM3u=TvUi.button(this,"Настройки");importM3u.setOnClickListener(v->sourceMenu());add(header,importM3u,110);
        root.addView(header,new LinearLayout.LayoutParams(-1,dp(46)));
        LinearLayout controls=new LinearLayout(this);controls.setGravity(Gravity.CENTER_VERTICAL);controls.setPadding(0,dp(8),0,dp(8));
        allButton=TvUi.button(this,"Все");allButton.setOnClickListener(v->filter(false,false,null));add(controls,allButton,62);
        federalButton=TvUi.button(this,"Федеральные");federalButton.setOnClickListener(v->filter(false,true,null));add(controls,federalButton,128);
        favoritesButton=TvUi.button(this,"Избранное");favoritesButton.setOnClickListener(v->filter(true,false,null));add(controls,favoritesButton,110);
        groupButton=TvUi.button(this,"Категории");groupButton.setSingleLine(true);groupButton.setEllipsize(TextUtils.TruncateAt.END);groupButton.setOnClickListener(v->chooseGroup());add(controls,groupButton,122);
        search=new EditText(this);search.setSingleLine(true);search.setTextSize(15);search.setTextColor(Color.WHITE);search.setHintTextColor(TvUi.MUTED);search.setHint("Поиск по всем каналам");search.setText(channelQuery);
        search.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(128)});search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        search.setOnEditorActionListener((v,a,e)->{if(a!=EditorInfo.IME_ACTION_SEARCH)return false;list.requestFocus();return true;});
        search.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){if(!updatingSearch){channelQuery=s.toString();if(!channelQuery.trim().isEmpty()){federalOnly=false;favoritesOnly=false;selectedGroup=null;}clearGuide();renderRows();}}
            public void afterTextChanged(android.text.Editable e){}
        });
        LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(0,dp(42),1);sp.setMargins(dp(10),0,0,0);controls.addView(search,sp);root.addView(controls);
        LinearLayout heading=new LinearLayout(this);heading.setGravity(Gravity.CENTER_VERTICAL);
        sectionTitle=TvUi.label(this,"Телеканалы",19,Color.WHITE);sectionTitle.setTypeface(Typeface.DEFAULT,Typeface.BOLD);heading.addView(sectionTitle,new LinearLayout.LayoutParams(0,-2,1));
        status=TvUi.label(this,"Загрузка…",13,TvUi.MUTED);heading.addView(status,new LinearLayout.LayoutParams(-2,-2));root.addView(heading);
        guide=TvUi.label(this,"",14,Color.WHITE);guide.setMaxLines(3);guide.setVisibility(View.GONE);root.addView(guide);
        list=new GridView(this);list.setNumColumns(GridView.AUTO_FIT);list.setColumnWidth(dp(164));list.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        list.setHorizontalSpacing(dp(10));list.setVerticalSpacing(dp(10));list.setPadding(dp(2),dp(8),dp(2),dp(4));list.setClipToPadding(false);
        list.setSelector(TvUi.shape(this,Color.TRANSPARENT,TvUi.ACCENT));list.setDrawSelectorOnTop(true);
        list.setOnItemClickListener((parent,v,pos,id)->{if(!importing&&pos>=0&&pos<visibleItems.size())play(visibleItems.get(pos));});
        list.setOnItemLongClickListener((parent,v,pos,id)->{
            if(importing||pos<0||pos>=visibleItems.size())return false;
            CatalogSnapshot.Item item=visibleItems.get(pos);String key=channelKeys.get(item.id);
            boolean pinned=key!=null&&ChannelPreferences.favorites(this).contains(key);
            boolean web=OfficialLivePages.isWeb(item.id);
            List<String> actions=new ArrayList<>();
            if(!web)actions.add("Программа передач");
            if(key!=null)actions.add(pinned?"Убрать из избранного":"В избранное");
            if(web||OfficialLivePages.website(item.title)!=null)actions.add("Открыть веб-эфир");
            new AlertDialog.Builder(this).setTitle(item.title).setItems(actions.toArray(new String[0]),(d,n)->{
                String action=actions.get(n);
                if(action.equals("Программа передач")){loadGuide(item.id);return;}
                if(action.equals("Открыть веб-эфир")){OfficialLivePages.open(this,item);return;}
                if(!ChannelPreferences.toggle(this,key)){Toast.makeText(this,"Избранное заполнено",Toast.LENGTH_SHORT).show();return;}
                renderRows();int at=ChannelNavigation.index(visibleItems,item.id);if(at>=0)list.setSelection(at);
            }).setNegativeButton("Назад",null).show();return true;
        });
        FrameLayout content=new FrameLayout(this);
        content.addView(list,new FrameLayout.LayoutParams(-1,-1));
        TextView empty=TvUi.label(this,"",18,TvUi.MUTED);empty.setGravity(Gravity.CENTER);empty.setPadding(dp(24),dp(12),dp(24),dp(12));content.addView(empty,new FrameLayout.LayoutParams(-1,-1));empty.setVisibility(View.GONE);
        list.setEmptyView(empty);emptyView=empty;
        root.addView(content,new LinearLayout.LayoutParams(-1,0,1));
        TextView help=TvUi.label(this,"OK — смотреть     ·     Удержание OK — избранное и программа",12,TvUi.MUTED);help.setGravity(Gravity.CENTER);help.setPadding(0,dp(4),0,0);root.addView(help);
        SafeInsets.apply(root);setContentView(root);
    }
    private void add(LinearLayout parent,Button b,int width){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(width),dp(40));lp.setMargins(0,0,dp(6),0);parent.addView(b,lp);}
    private void filter(boolean favorites,boolean federal,String group){if(importing)return;favoritesOnly=favorites;federalOnly=federal;selectedGroup=group;channelQuery="";updatingSearch=true;search.setText("");updatingSearch=false;clearGuide();renderRows();list.requestFocus();}
    private void load(){
        if(!started)return;clearGuide();int token=++generation;if(pending!=null)pending.cancel(true);worker.purge();
        status.setText("Загрузка…");pending=worker.submit(()->{
            String restore=IptvSources.restore(getApplicationContext());
            CatalogSnapshot data="ok".equals(restore)||"not_configured".equals(restore)?CatalogSnapshot.parse(NativeCore.catalog(NativeCore.CHANNELS,"",""),NativeCore.CHANNELS):CatalogSnapshot.failure(restore);
            runOnUiThread(()->{
                if(!started||isDestroyed()||token!=generation)return;snapshot=data;directory=OfficialLivePages.merge(data.items);channelKeys=ChannelPins.unique(directory);
                if(selectedGroup!=null&&directory.stream().noneMatch(i->selectedGroup.equals(i.group)))selectedGroup=null;
                renderRows();
                if(restoreChannelFocus){restoreChannelFocus=false;int at=ChannelNavigation.index(visibleItems,returnChannel);
                    if(at<0&&ChannelNavigation.index(snapshot.items,returnChannel)>=0){selectedGroup=null;favoritesOnly=false;federalOnly=false;channelQuery="";updatingSearch=true;search.setText("");updatingSearch=false;renderRows();at=ChannelNavigation.index(visibleItems,returnChannel);}
                    if(at>=0){list.requestFocus();list.setSelection(at);}
                }else if(!visibleItems.isEmpty())list.requestFocus();
            });
        });
    }
    private void renderRows(){
        if(list==null)return;int position=list.getSelectedItemPosition();String selected=position>=0&&position<visibleItems.size()?visibleItems.get(position).id:null;
        Set<String> pinned=ChannelPins.ids(channelKeys,ChannelPreferences.favorites(this));visibleItems.clear();
        for(CatalogSnapshot.Item item:directory){
            if((selectedGroup!=null&&!selectedGroup.equals(item.group))||!FederalTv.matches(item.title,channelQuery)||(favoritesOnly&&!pinned.contains(item.id))||(federalOnly&&FederalTv.rank(item.title)<0))continue;
            visibleItems.add(item);
        }
        allButton.setSelected(!favoritesOnly&&!federalOnly&&selectedGroup==null);favoritesButton.setSelected(favoritesOnly);federalButton.setSelected(federalOnly);groupButton.setSelected(selectedGroup!=null);groupButton.setText(selectedGroup==null?"Категории":selectedGroup.isEmpty()?"Без группы":selectedGroup);
        sectionTitle.setText(favoritesOnly?"Избранное":federalOnly?"Федеральные каналы":selectedGroup==null?"Телеканалы":selectedGroup);
        int nativeCount=0;for(CatalogSnapshot.Item i:visibleItems)if(!OfficialLivePages.isWeb(i.id))nativeCount++;
        status.setText("ok".equals(snapshot.status)?nativeCount+" IPTV · "+(visibleItems.size()-nativeCount)+" веб":message(snapshot)+" · "+(visibleItems.size()-nativeCount)+" веб");
        emptyView.setText(favoritesOnly?"Нет избранных каналов\nУдерживайте OK на нужном канале":channelQuery.trim().isEmpty()?"Нет каналов в этой категории":"Ничего не найдено\nПопробуйте другое название");
        list.setAdapter(TvUi.channelGrid(this,new ArrayList<>(visibleItems),pinned));
        if(selected!=null){int at=ChannelNavigation.index(visibleItems,selected);if(at>=0)list.setSelection(at);}
        String last=ChannelPins.resolve(channelKeys,ChannelPreferences.last(this));int at=ChannelNavigation.index(snapshot.items,last);lastChannelButton.setVisibility(at>=0?View.VISIBLE:View.GONE);
        if(at>=0){CatalogSnapshot.Item item=snapshot.items.get(at);lastChannelButton.setText("▶ "+item.title);lastChannelButton.setOnClickListener(v->play(item));}
    }
    private void play(CatalogSnapshot.Item item){
        if(importing)return;
        if(OfficialLivePages.isWeb(item.id)){OfficialLivePages.open(this,item);return;}
        Intent intent=new Intent(this,IptvActivity.class).putExtra("channel_id",item.id).putExtra("channel_group",selectedGroup).putExtra("channel_query",channelQuery).putExtra("favoritesOnly",favoritesOnly).putExtra("federalOnly",federalOnly);
        returnChannel=item.id;restoreChannelFocus=true;startActivityForResult(intent,PLAY_CHANNEL);
    }
    private void chooseGroup(){
        if(importing)return;LinkedHashSet<String> keys=new LinkedHashSet<>();for(CatalogSnapshot.Item i:directory)keys.add(i.group);
        ArrayList<String> groups=new ArrayList<>(keys);String[] labels=new String[groups.size()+1];labels[0]="Веб-эфиры и сайты";
        for(int i=0;i<groups.size();i++)labels[i+1]=groups.get(i).isEmpty()?"Без группы":groups.get(i);
        new AlertDialog.Builder(this).setTitle("Категории").setItems(labels,(d,i)->{if(i==0)OfficialLivePages.show(this);else filter(false,false,groups.get(i-1));}).setNegativeButton("Назад",null).show();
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
                if(started) load();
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
                if(started&&!isDestroyed()&&request==guideGeneration) guide.setText(result);
            });
        });
    }

    private String message(CatalogSnapshot data){
        switch(data.status){
            case "loading":return "Загрузка…";
            case "storage_error":return "Ошибка сохранённого источника";
            case "native_error":return "Ядро Rust недоступно";
            case "not_configured":return "Добавьте M3U в настройках";
            default:return "Список недоступен";
        }
    }
    @Override protected void onStart(){super.onStart();started=true;load();}
    @Override protected void onStop(){started=false;generation++;clearGuide();if(pending!=null){pending.cancel(true);pending=null;}worker.purge();super.onStop();}
    @Override protected void onDestroy(){generation++;clearGuide();if(pending!=null)pending.cancel(true);worker.shutdownNow();super.onDestroy();}
    private int dp(int n){return TvUi.dp(this,n);}
    @Override protected void onSaveInstanceState(Bundle out){out.putString("channel_query",channelQuery);out.putString("selected_group",selectedGroup);out.putBoolean("favoritesOnly",favoritesOnly);out.putBoolean("federalOnly",federalOnly);out.putString("return_channel",returnChannel);super.onSaveInstanceState(out);}
}
