package org.kinolite.probe;
import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.*;
import android.webkit.*;
import android.widget.*;

/** Official embedded player. No extraction of manifests, access keys or private endpoints. */
public final class PublisherPlayerActivity extends Activity {
    private RussianVideoCatalog.Work work;private int index;private WebView web;
    private TextView heading,status;private FrameLayout holder;private View full;private WebChromeClient.CustomViewCallback fullCallback;
    private Button previous,next;
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);work=RussianVideoCatalog.get(getIntent().getStringExtra("work"));index=saved==null?getIntent().getIntExtra("index",0):saved.getInt("index",0);
        if(work==null||index<0||index>=work.videos.size()){finish();return;}
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(Color.BLACK);
        LinearLayout bar=new LinearLayout(this);bar.setGravity(Gravity.CENTER_VERTICAL);
        Button back=TvUi.button(this,"Назад");back.setOnClickListener(v->finish());bar.addView(back,new LinearLayout.LayoutParams(dp(80),dp(40)));
        heading=TvUi.label(this,"",15,Color.WHITE);heading.setPadding(dp(8),0,dp(8),0);bar.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
        Button source=TvUi.button(this,"Открыть на сайте");source.setOnClickListener(v->openPage());bar.addView(source,new LinearLayout.LayoutParams(dp(144),dp(40)));root.addView(bar);
        holder=new FrameLayout(this);root.addView(holder,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout controls=new LinearLayout(this);controls.setGravity(Gravity.CENTER_VERTICAL);
        previous=button(controls,"Пред.",()->change(-1),75);
        button(controls,"−10 с",()->command("player:relativelySeek","{time:-10}"),76);
        button(controls,"Смотреть",()->command("player:play","{}"),100);
        button(controls,"Пауза",()->command("player:pause","{}"),80);
        button(controls,"+10 с",()->command("player:relativelySeek","{time:10}"),76);
        next=button(controls,"След.",()->change(1),75);button(controls,"Повтор",()->load(),85);
        root.addView(controls);status=TvUi.label(this,"",12,TvUi.MUTED);root.addView(status);
        SafeInsets.apply(root);setContentView(root);load();
    }
    private int dp(int n){return TvUi.dp(this,n);}
    private Button button(LinearLayout parent,String name,Runnable action,int width){Button b=TvUi.button(this,name);b.setOnClickListener(v->action.run());parent.addView(b,new LinearLayout.LayoutParams(dp(width),dp(38)));return b;}
    private void change(int offset){int n=index+offset;if(n>=0&&n<work.videos.size()){index=n;load();}}
    private void load(){
        dispose();if(isFinishing()||isDestroyed())return;
        String id=work.videos.get(index);
        heading.setText(work.title+(work.videos.size()>1?" · "+(work.series?"Серия ":"Часть ")+(index+1):"")+" · "+work.publisher);
        previous.setEnabled(index>0);next.setEnabled(index+1<work.videos.size());
        status.setText("Официальный плеер RUTUBE • нажмите «Смотреть» после загрузки. Доступность не гарантирована.");
        web=new WebView(this);web.setBackgroundColor(Color.BLACK);WebSettings settings=web.getSettings();
        settings.setJavaScriptEnabled(true);settings.setDomStorageEnabled(true);settings.setAllowFileAccess(false);settings.setAllowContentAccess(false);settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);settings.setJavaScriptCanOpenWindowsAutomatically(false);settings.setMediaPlaybackRequiresUserGesture(true);settings.setSupportMultipleWindows(false);
        web.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return r.isForMainFrame();}
            @Override public void onReceivedError(WebView v,WebResourceRequest r,WebResourceError e){if(r.isForMainFrame())status.setText("Ошибка загрузки. Повторите или откройте страницу источника.");}
            @Override public void onReceivedSslError(WebView v,SslErrorHandler h,android.net.http.SslError e){h.cancel();status.setText("Ошибка TLS. Подключение отклонено.");}
        });
        web.setWebChromeClient(new WebChromeClient(){
            @Override public void onShowCustomView(View view,CustomViewCallback callback){
                if(full!=null){callback.onCustomViewHidden();return;}
                full=view;fullCallback=callback;addContentView(full,new android.widget.FrameLayout.LayoutParams(-1,-1));full.requestFocus();
            }
            @Override public void onHideCustomView(){hideFull();}
        });
        holder.addView(web,new FrameLayout.LayoutParams(-1,-1));
        String html="<!doctype html><html><head><meta name='viewport' content='width=device-width,initial-scale=1'><style>html,body,iframe{margin:0;width:100%;height:100%;border:0;background:#000;overflow:hidden}</style></head><body>"
            +"<iframe id='player' src='"+RussianVideoCatalog.embed(id)+"' allow='autoplay; fullscreen' allowfullscreen></iframe>"
            +"<script>window.ready=false;window.addEventListener('message',function(e){var p=document.getElementById('player');if(e.origin!=='https://rutube.ru'||e.source!==p.contentWindow)return;try{var d=typeof e.data==='string'?JSON.parse(e.data):e.data;if(d&&d.type==='player:ready')window.ready=true;}catch(x){}});function command(t,d){if(window.ready)document.getElementById('player').contentWindow.postMessage(JSON.stringify({type:t,data:d}),'https://rutube.ru');}</script></body></html>";
        web.loadDataWithBaseURL("https://appassets.androidplatform.net/kinolite/",html,"text/html","UTF-8",null);
    }
    private void command(String type,String data){if(web!=null)web.evaluateJavascript("command('"+type+"',"+data+")",null);}
    private void openPage(){try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(RussianVideoCatalog.page(work.videos.get(index)))));}catch(android.content.ActivityNotFoundException e){status.setText("Нет браузера для открытия страницы.");}}
    private void hideFull(){if(full==null)return;View old=full;full=null;if(old.getParent() instanceof ViewGroup)((ViewGroup)old.getParent()).removeView(old);if(fullCallback!=null){WebChromeClient.CustomViewCallback cb=fullCallback;fullCallback=null;cb.onCustomViewHidden();}}
    private void dispose(){hideFull();if(web!=null){WebView old=web;web=null;old.stopLoading();holder.removeView(old);old.loadUrl("about:blank");old.destroy();}}
    @Override protected void onPause(){command("player:pause","{}");if(web!=null)web.onPause();super.onPause();}
    @Override protected void onResume(){super.onResume();if(web!=null)web.onResume();}
    @Override public void onBackPressed(){if(full!=null)hideFull();else super.onBackPressed();}
    @Override protected void onDestroy(){dispose();super.onDestroy();}
    @Override protected void onSaveInstanceState(Bundle out){out.putInt("index",index);super.onSaveInstanceState(out);}
}
