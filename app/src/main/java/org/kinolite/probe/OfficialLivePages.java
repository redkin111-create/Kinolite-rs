package org.kinolite.probe;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.graphics.Color;
import android.view.*;
import android.widget.*;

/** Explicit external pages, never passed to Media3 as a stream. */
final class OfficialLivePages {
    private OfficialLivePages(){}
    private static final String[][] ROWS={
        {"ТНТ","https://tnt-online.ru/live","https://i.imgur.com/1WqIPOB.png"},
        {"СТС","https://ctc.ru/online/","https://i.imgur.com/y9bpqUD.png"},
        {"Домашний","https://domashniy.ru/online","https://i.imgur.com/e8wlMIt.png"},
        {"ТНТ4","https://tnt4.ru/live","https://i.imgur.com/gBokU5i.png"},
        {"СТС Love","https://ctclove.ru/online",""},
        {"Пятница!","https://friday.ru/live","https://i.imgur.com/rS11zVB.png"},
        {"Суббота!","https://premier.one/tv/subbota","https://i.imgur.com/nsk8PpB.png"},
        {"Че!","https://chetv.ru/online",""},
        {"2×2","https://2x2tv.ru/",""},
        {"ТВ-3","https://premier.one/tv/tv3",""},
        {"Ю","https://www.u-tv.ru/online/","https://i.imgur.com/KDZvt0Q.png"},
        {"Муз-ТВ","https://muz-tv.ru/online/","https://i.imgur.com/Ml3qqOF.png"},
        {"РЕН ТВ","https://premier.one/tv/ren_tv","https://i.imgur.com/18TAzYV.png"},
        {"Пятый канал","https://www.5-tv.ru/live/","https://i.imgur.com/u8Q69D9.png"},
        {"ТВ Центр","https://premier.one/tv/tvc","https://i.imgur.com/ZP0D6Rd.png"},
        {"Матч ТВ","https://matchtv.ru/video/channel","https://i.imgur.com/kFdooR4.png"},
        {"МИР","https://premier.one/tv/mir","https://i.imgur.com/L2slsbG.png"},
        {"СТС Kids","https://start.ru/channel/sts-kids-hd","","Детские"},
        {"ОТР","https://premier.one/tv/otr","","Основные"},
        {"Спас","https://start.ru/channel/spas","","Основные"},
        {"Карусель","https://www.karusel-tv.ru/","","Детские"},
        {"Мультиландия","https://premier.one/tv/multilandia","","Детские"},
        {"Радость моя","https://start.ru/channel/radost-moya","","Детские"},
        {"Мама","https://start.ru/channel/mama","","Детские"},
        {"Волга (Нижний Новгород)","https://www.volga-tv.ru/live/","","Региональные"},
        {"Волга 24","https://volga24.tv/live","","Региональные"},
        {"ННТВ","https://nntv.tv/","","Региональные"},
        {"Тюменское время","https://tyumen-time.ru/","","Региональные"},
        {"Ника ТВ","https://nikatv.ru/tv/online","","Региональные"},
        {"НВК Саха","https://nvk-online.ru/online/","","Региональные"},
        {"С1 Сургут","https://sitv.ru/efir/c1/","","Региональные"},
        {"НТМ Мордовия","https://ntm13.ru/","","Региональные"},
        {"РБК","https://tv.rbc.ru/streams/","","Новости"},
        {"Мульт HD","https://start.ru/channel/mult-hd","","Детские"},
        {"Мультимузыка","https://start.ru/channel/multimuzyka","","Детские"},
        {"КиноМульт","https://start.ru/channel/kinomult","","Детские"},
        {"Baby Time","https://start.ru/channel/baby-time","","Детские"},
        {"Первый канал","https://premier.one/tv/pervyi","","Основные"},
        {"Россия 1","https://premier.one/tv/rossiya_1","","Основные"},
        {"НТВ","https://premier.one/tv/ntv","","Основные"},
        {"Россия Культура","https://start.ru/channel/kultura","","Основные"},
        {"Россия 24","https://premier.one/tv/rossiya_24","","Новости"},
        {"Звезда","https://premier.one/tv/zvezda","","Основные"}
    };
    static boolean isWeb(String id){return id!=null&&id.matches("web:[0-9]{1,3}");}
    private static String[] lookup(String id){
        if(!isWeb(id))return null;int n=Integer.parseInt(id.substring(4));return n>=0&&n<ROWS.length?ROWS[n]:null;
    }
    static String website(String title){
        String key=FederalTv.identity(title);
        for(String[] r:ROWS)if(FederalTv.identity(r[0]).equals(key))return r[1];
        return null;
    }
    static java.util.List<CatalogSnapshot.Item> merge(java.util.List<CatalogSnapshot.Item> nativeRows){
        java.util.List<CatalogSnapshot.Item> out=new java.util.ArrayList<>(nativeRows);
        java.util.Set<String> seen=new java.util.HashSet<>();for(CatalogSnapshot.Item i:nativeRows)seen.add(FederalTv.identity(i.title));
        for(int i=0;i<ROWS.length;i++){String[] row=ROWS[i];if(seen.add(FederalTv.identity(row[0])))out.add(new CatalogSnapshot.Item("web:"+i,row[0],0,0,category(row)));}
        FederalTv.sort(out);return out;
    }
    static void bindLogo(ImageView view,String id){
        String[] row=lookup(id);ArtworkLoader.bind(view,row==null?null:row[2]);
    }
    static void open(Activity activity,CatalogSnapshot.Item item){
        String[] row=lookup(item.id);String url=row==null?website(item.title):row[1];
        if(url==null)return;openPage(activity,item.title,url);
    }
    static void openPage(Activity activity,String title,String url){
        new AlertDialog.Builder(activity).setTitle(title).setMessage("Открыть веб-эфир в браузере? Могут потребоваться вход, подписка или доступность в вашем регионе.")
            .setNegativeButton("Назад",null).setPositiveButton("Открыть",(d,w)->{
                try{activity.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}
                catch(android.content.ActivityNotFoundException e){Toast.makeText(activity,"Нет приложения для открытия сайта",Toast.LENGTH_LONG).show();}
            }).show();
    }
    static void show(Activity activity){
        String[] groups={"Все","Основные","Детские","Региональные","Развлекательные"};
        new AlertDialog.Builder(activity).setTitle("Другие каналы • веб-эфиры")
            .setItems(groups,(d,i)->showGroup(activity,i==0?"":groups[i])).setNegativeButton("Назад",null).show();
    }
    private static String category(String[] item){
        if(item.length>3)return item[3];
        return FederalTv.rank(item[0])>=0?"Основные":"Развлекательные";
    }
    private static void showGroup(Activity activity,String group){
        java.util.ArrayList<String[]> rows=new java.util.ArrayList<>();
        for(String[] item:ROWS)if(group.isEmpty()||group.equals(category(item)))rows.add(item);
        ListView list=new ListView(activity);
        list.setSelector(TvUi.shape(activity,0xff26483f,TvUi.ACCENT));
        list.setAdapter(new ArrayAdapter<String[]>(activity,0,rows){
            @Override public View getView(int pos,View recycled,ViewGroup parent){
                LinearLayout row;ImageView art;TextView title;
                if(recycled instanceof LinearLayout&&recycled.getTag() instanceof View[]){
                    row=(LinearLayout)recycled;View[] a=(View[])row.getTag();art=(ImageView)a[0];title=(TextView)a[1];
                }else{
                    row=new LinearLayout(activity);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(12,6,12,6);
                    art=new ImageView(activity);art.setScaleType(ImageView.ScaleType.FIT_CENTER);
                    row.addView(art,new LinearLayout.LayoutParams(TvUi.dp(activity,52),TvUi.dp(activity,36)));
                    title=TvUi.label(activity,"",16,Color.WHITE);title.setPadding(TvUi.dp(activity,10),0,0,0);
                    row.addView(title,new LinearLayout.LayoutParams(0,-2,1));row.setTag(new View[]{art,title});
                }
                String[] item=getItem(pos);title.setText(item[0]+"  •  сайт / веб-эфир");ArtworkLoader.bind(art,item[2]);return row;
            }
        });
        AlertDialog dialog=new AlertDialog.Builder(activity).setTitle("Веб-эфиры и сайты каналов")
            .setView(list).setNegativeButton("Назад",null).create();
        list.setOnItemClickListener((parent,view,pos,id)->{
            if(pos<0||pos>=rows.size())return;String[] selected=rows.get(pos);
            new AlertDialog.Builder(activity).setTitle(selected[0])
                .setMessage("Откроется сайт вещателя или сервиса во внешнем браузере. Возможны ограничения по региону, авторизация или подписка. Это не IPTV-поток.")
                .setNegativeButton("Отмена",null).setPositiveButton("Открыть сайт",(d,w)->{
                    try{activity.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(selected[1])));}
                    catch(android.content.ActivityNotFoundException e){Toast.makeText(activity,"Нет приложения для открытия сайта",Toast.LENGTH_LONG).show();}
                }).show();
        });
        dialog.show();list.requestFocus();
    }
}
