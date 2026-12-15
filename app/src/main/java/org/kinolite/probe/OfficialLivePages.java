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
        {"Суббота!","https://subbota.tv/","https://i.imgur.com/nsk8PpB.png"},
        {"Че!","https://chetv.ru/online",""},
        {"2×2","https://2x2tv.ru/",""},
        {"ТВ-3","https://premier.one/tv/tv3",""},
        {"Ю","https://www.u-tv.ru/online/","https://i.imgur.com/KDZvt0Q.png"},
        {"Муз-ТВ","https://muz-tv.ru/online/","https://i.imgur.com/Ml3qqOF.png"},
        {"РЕН ТВ","https://premier.one/tv/ren_tv","https://i.imgur.com/18TAzYV.png"},
        {"Пятый канал","https://www.5-tv.ru/live/","https://i.imgur.com/u8Q69D9.png"},
        {"ТВ Центр","https://premier.one/tv/tvc","https://i.imgur.com/ZP0D6Rd.png"},
        {"Матч ТВ","https://matchtv.ru/video/channel","https://i.imgur.com/kFdooR4.png"},
        {"МИР","https://mir24.tv/live","https://i.imgur.com/L2slsbG.png"},
        {"СТС Kids","https://start.ru/channel/sts-kids-hd","","Детские"},
        {"ОТР","https://otr-online.ru/","","Основные"},
        {"Спас","https://start.ru/channel/spas","","Основные"},
        {"Карусель","https://www.karusel-tv.ru/","","Детские"},
        {"Мультиландия HD","https://start.ru/channel/multilandiya-hd","","Детские"},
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
        {"РБК","https://tv.rbc.ru/streams/","","Основные"}
    };
    static void show(Activity activity){
        String[] groups={"Все","Основные","Детские","Региональные","Развлекательные"};
        new AlertDialog.Builder(activity).setTitle("Другие каналы • веб-эфиры")
            .setItems(groups,(d,i)->showGroup(activity,i==0?"":groups[i])).setNegativeButton("Назад",null).show();
    }
    private static String category(String[] item){
        if(item.length>3)return item[3];
        return java.util.Arrays.asList("Пятый канал","ТВ Центр","Матч ТВ","МИР","РЕН ТВ").contains(item[0])?"Основные":"Развлекательные";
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
