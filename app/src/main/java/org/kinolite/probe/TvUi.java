package org.kinolite.probe;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.List;

final class TvUi {
    static final int BG=0xff11171d, PANEL=0xff202a2d, SURFACE=0xff293a40, ACCENT=0xff42d3a0, MUTED=0xffb6c4cd;
    private TvUi(){}
    static int dp(Context c,int v){return Math.round(v*c.getResources().getDisplayMetrics().density);}
    static GradientDrawable shape(Context c,int color,int stroke){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(c,8));
        if(stroke!=Color.TRANSPARENT)d.setStroke(dp(c,2),stroke);return d;
    }
    static StateListDrawable focus(Context c){
        StateListDrawable d=new StateListDrawable();
        d.addState(new int[]{android.R.attr.state_focused},shape(c,0xff26483f,ACCENT));
        d.addState(new int[]{android.R.attr.state_pressed},shape(c,0xff26483f,ACCENT));
        d.addState(new int[]{android.R.attr.state_selected},shape(c,PANEL,ACCENT));
        d.addState(new int[]{},shape(c,PANEL,Color.TRANSPARENT));return d;
    }
    static Button button(Context c,String title){
        Button b=new Button(c);b.setText(title);b.setAllCaps(false);b.setTextColor(Color.WHITE);
        b.setTextSize(15);b.setMinHeight(0);b.setMinimumHeight(0);b.setMinWidth(0);b.setMinimumWidth(0);
        b.setPadding(dp(c,10),0,dp(c,10),0);b.setFocusable(true);b.setBackground(focus(c));return b;
    }
    static TextView label(Context c,String value,int size,int color){
        TextView t=new TextView(c);t.setText(value);t.setTextSize(size);t.setTextColor(color);return t;
    }
    static ArrayAdapter<CatalogSnapshot.Item> channels(Context c,List<CatalogSnapshot.Item> rows){
        return channels(c,rows,java.util.Collections.emptySet());
    }
    static ArrayAdapter<CatalogSnapshot.Item> channels(Context c,List<CatalogSnapshot.Item> rows,java.util.Set<String> pinned){
        return new ArrayAdapter<CatalogSnapshot.Item>(c,0,rows){
            @Override public View getView(int pos,View recycled,ViewGroup parent){
                LinearLayout row;TextView number,title,group;android.widget.ImageView logo;
                if(recycled instanceof LinearLayout&&recycled.getTag() instanceof View[]){
                    row=(LinearLayout)recycled;View[] refs=(View[])row.getTag();number=(TextView)refs[0];title=(TextView)refs[1];group=(TextView)refs[2];logo=(android.widget.ImageView)refs[3];
                }else{
                    row=new LinearLayout(c);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(c,10),dp(c,4),dp(c,10),dp(c,4));
                    row.setMinimumHeight(dp(c,52));row.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
                    number=label(c,"",14,ACCENT);number.setGravity(Gravity.CENTER);
                    number.setBackground(shape(c,0xff293a40,Color.TRANSPARENT));
                    row.addView(number,new LinearLayout.LayoutParams(dp(c,32),dp(c,36)));
                    android.widget.FrameLayout art=new android.widget.FrameLayout(c);
                    art.setBackground(shape(c,0xff293a40,Color.TRANSPARENT));
                    TextView fallback=label(c,"ТВ",12,MUTED);fallback.setGravity(Gravity.CENTER);
                    art.addView(fallback,new android.widget.FrameLayout.LayoutParams(-1,-1));
                    logo=new android.widget.ImageView(c);logo.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
                    logo.setPadding(dp(c,3),dp(c,3),dp(c,3),dp(c,3));logo.setBackground(shape(c,0xffe6edf0,Color.TRANSPARENT));
                    art.addView(logo,new android.widget.FrameLayout.LayoutParams(-1,-1));
                    LinearLayout.LayoutParams artParams=new LinearLayout.LayoutParams(dp(c,56),dp(c,38));artParams.setMargins(dp(c,6),0,0,0);row.addView(art,artParams);
                    LinearLayout stack=new LinearLayout(c);stack.setOrientation(LinearLayout.VERTICAL);stack.setPadding(dp(c,12),0,0,0);
                    title=label(c,"",16,Color.WHITE);title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
                    title.setSingleLine(true);title.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    group=label(c,"",12,MUTED);group.setSingleLine(true);group.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    stack.addView(title);stack.addView(group);row.addView(stack,new LinearLayout.LayoutParams(0,-2,1));
                    row.setTag(new View[]{number,title,group,logo});
                }
                CatalogSnapshot.Item item=getItem(pos);number.setText(Integer.toString(pos+1));title.setText((pinned.contains(item.id)?"★  ":"")+item.title);
                group.setText(item.group.isEmpty()?"Телеканал":item.group);
                ChannelLogos.bind(c,logo,item.id);
                return row;
            }
        };
    }

    static ArrayAdapter<CatalogSnapshot.Item> channelGrid(Context c,List<CatalogSnapshot.Item> rows,java.util.Set<String> pinned){
        return new ArrayAdapter<CatalogSnapshot.Item>(c,0,rows){
            @Override public View getView(int pos,View recycled,ViewGroup parent){
                LinearLayout card;TextView fallback,title,subtitle;android.widget.ImageView logo;
                if(recycled instanceof LinearLayout&&recycled.getTag() instanceof View[]){
                    card=(LinearLayout)recycled;View[] a=(View[])card.getTag();fallback=(TextView)a[0];title=(TextView)a[1];subtitle=(TextView)a[2];logo=(android.widget.ImageView)a[3];
                }else{
                    card=new LinearLayout(c);card.setOrientation(LinearLayout.VERTICAL);card.setPadding(dp(c,7),dp(c,7),dp(c,7),dp(c,8));
                    card.setBackground(shape(c,PANEL,Color.TRANSPARENT));card.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
                    android.widget.FrameLayout art=new android.widget.FrameLayout(c);art.setBackground(shape(c,SURFACE,Color.TRANSPARENT));art.setClipToOutline(true);
                    fallback=label(c,"",19,Color.WHITE);fallback.setGravity(Gravity.CENTER);fallback.setTypeface(Typeface.DEFAULT,Typeface.BOLD);fallback.setMaxLines(2);fallback.setPadding(dp(c,6),0,dp(c,6),0);
                    art.addView(fallback,new android.widget.FrameLayout.LayoutParams(-1,-1));
                    logo=new android.widget.ImageView(c);logo.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);logo.setPadding(dp(c,12),dp(c,8),dp(c,12),dp(c,8));logo.setBackgroundColor(0xffe6edf0);art.addView(logo,new android.widget.FrameLayout.LayoutParams(-1,-1));
                    card.addView(art,new LinearLayout.LayoutParams(-1,dp(c,62)));
                    title=label(c,"",15,Color.WHITE);title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);title.setSingleLine(true);title.setEllipsize(android.text.TextUtils.TruncateAt.END);title.setPadding(dp(c,4),dp(c,6),dp(c,4),0);card.addView(title);
                    subtitle=label(c,"",11,MUTED);subtitle.setSingleLine(true);subtitle.setEllipsize(android.text.TextUtils.TruncateAt.END);subtitle.setPadding(dp(c,4),dp(c,2),dp(c,4),0);card.addView(subtitle);
                    card.setTag(new View[]{fallback,title,subtitle,logo});
                }
                CatalogSnapshot.Item item=getItem(pos);fallback.setText(item.title);title.setText((pinned.contains(item.id)?"★ ":"")+item.title);boolean web=OfficialLivePages.isWeb(item.id);subtitle.setText(web?"Веб-эфир • браузер":("IPTV · "+(item.group.isEmpty()?"Телеканал":item.group.equals("Кино и сериалы")?"Киноканалы":item.group)));if(web)OfficialLivePages.bindLogo(logo,item.id);else ChannelLogos.bind(c,logo,item.id);return card;
            }
        };
    }
}
