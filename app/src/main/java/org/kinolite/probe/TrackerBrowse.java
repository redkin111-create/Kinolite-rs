package org.kinolite.probe;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import java.io.*;
import java.net.URI;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.regex.*;
import javax.net.ssl.HttpsURLConnection;

/** Read-only public catalogue adapters; no login bypass, mirrors, proxy or content downloads.
 * Independently implemented using Lava's tracker module contracts and HTML selector observations. */
final class TrackerBrowse {
    static final String RUTOR="Rutor", RT="RuTracker";
    private static final String RU="https://rutor.info", TR="https://rutracker.org";
    private static final Pattern RUTOR_ID=Pattern.compile("^/torrent/(\\d{1,12})(?:/.*)?$");
    private static final Pattern TOPIC_ID=Pattern.compile("(?:^|[?&])t=(\\d{1,12})(?:&|$)");
    private static final Pattern FORUM_ID=Pattern.compile("(?:^|[?&])f=(\\d{1,8})(?:&|$)");
    private TrackerBrowse(){}
    static final class Result {
        final List<TrackerLibrary.Release> rows; final boolean partial;
        Result(List<TrackerLibrary.Release> rows,boolean partial){this.rows=rows;this.partial=partial;}
    }
    private static void cancelled()throws InterruptedIOException{
        if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("cancelled");
    }
    private static URI localLink(String root,String raw,String path){
        try{
            URI u=URI.create(root).resolve(raw);
            URI expected=URI.create(root);
            if(!"https".equals(u.getScheme())||!expected.getHost().equals(u.getHost())||u.getRawUserInfo()!=null||u.getPort()!=-1||u.getRawFragment()!=null)return null;
            return path.equals(u.getPath())?u:null;
        }catch(IllegalArgumentException e){return null;}
    }
    static String topic(TrackerLibrary.Release r){
        if(!r.id.matches("\\d{1,12}"))throw new IllegalArgumentException("id");
        if(RUTOR.equals(r.source))return RU+"/torrent/"+r.id;
        if(RT.equals(r.source))return TR+"/forum/viewtopic.php?t="+r.id;
        throw new IllegalArgumentException("source");
    }
    private static final class Budget {
        private int remaining;
        private final long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(35);
        Budget(int remaining){this.remaining=remaining;}
        boolean available(){return remaining>0&&System.nanoTime()-deadline<0&&!Thread.currentThread().isInterrupted();}
        Document get(String url)throws Exception{cancelled();if(!available())throw new IOException("browse budget");remaining--;return fetch(url);}
    }
    private static List<String> links(Document doc,String selector){
        List<String> out=new ArrayList<>();for(Element a:doc.select(selector)){if(out.size()>=200)break;out.add(a.attr("href"));}return out;
    }
    private static final class Page {
        final String next;final boolean rutor;
        Page(String next,boolean rutor){this.next=next;this.rutor=rutor;}
    }
    private static boolean extraPages(Budget budget,List<Page> next,List<List<TrackerLibrary.Release>> pages,boolean series)throws Exception{
        boolean partial=false;
        for(Page page:next){
            if(!budget.available()){partial=true;break;}
            try{
                Document doc=budget.get(page.next);
                List<TrackerLibrary.Release> rows=page.rutor?parseRutor(doc,series):parseRuTracker(doc,series);
                if(rows.isEmpty())partial=true;else pages.add(rows);
            }catch(IOException e){cancelled();partial=true;}
        }return partial;
    }
    static Result rutor(boolean series)throws Exception{
        Budget budget=new Budget(4);List<List<TrackerLibrary.Release>> pages=new ArrayList<>();List<Page> next=new ArrayList<>();boolean partial=false;IOException failure=null;
        for(String path:series?new String[]{"/seriali","/browse/0/16/0/0"}:new String[]{"/kino","/nashe_kino"}){
            cancelled();
            try{
                String url=RU+path;Document doc=budget.get(url);
                List<TrackerLibrary.Release> rows=parseRutor(doc,series);
                if(rows.isEmpty()){partial=true;continue;}pages.add(rows);
                String following=CatalogPaging.rutor(url,links(doc,"p[align=center] a[href], a[rel=next][href]"));
                if(following!=null&&next.stream().noneMatch(n->n.next.equals(following)))next.add(new Page(following,true));
            }catch(IOException e){cancelled();partial=true;failure=e;}
        }
        if(pages.isEmpty()){if(failure!=null)throw failure;throw new IOException("source unavailable or empty");}
        partial=extraPages(budget,next,pages,series)||partial;
        return new Result(CatalogPaging.interleave(pages,CatalogCache.MAX_ROWS,r->r.id),partial);
    }
    static Result rutracker(boolean series)throws Exception{
        Budget budget=new Budget(9);Document index=budget.get(TR+"/forum/index.php?map=0");
        LinkedHashSet<String> ids=forums(index,series);
        if(ids.isEmpty())throw new IOException("no public film/series categories");
        List<List<TrackerLibrary.Release>> pages=new ArrayList<>();List<Page> next=new ArrayList<>();int attempted=0;boolean partial=false;IOException failure=null;
        Set<String> visited=new HashSet<>();
        for(String id:ids){
            if(attempted>=4)break;
            if(!visited.add(id))continue;
            cancelled();attempted++;
            try{
                String url=TR+"/forum/viewforum.php?f="+id;Document doc=budget.get(url);
                List<TrackerLibrary.Release> found=parseRuTracker(doc,series);
                if(found.isEmpty()){
                    for(String child:forums(doc,series)){
                        if(!visited.add(child))continue;
                        cancelled();url=TR+"/forum/viewforum.php?f="+child;doc=budget.get(url);found=parseRuTracker(doc,series);break;
                    }
                }
                if(found.isEmpty()){partial=true;continue;}pages.add(found);
                String following=CatalogPaging.rutracker(url,links(doc,"#pagination a[href], .pagination a[href], a[rel=next][href]"));
                if(following!=null&&next.size()<2&&next.stream().noneMatch(n->n.next.equals(following)))next.add(new Page(following,false));
            }catch(IOException e){cancelled();partial=true;failure=e;}
        }
        if(pages.isEmpty()){if(failure!=null)throw failure;throw new IOException("source unavailable or empty");}
        partial=extraPages(budget,next,pages,series)||partial;
        return new Result(CatalogPaging.interleave(pages,CatalogCache.MAX_ROWS,r->r.id),partial);
    }
    static LinkedHashSet<String> forums(Document doc,boolean series){
        LinkedHashSet<String> out=new LinkedHashSet<>();
        for(Element a:doc.select(".forumlink a[href], a.forumlink[href], a[href*=viewforum.php]")){
            String title=TrackerLibrary.normalize(a.text());
            if(title.contains("обсужд")||title.contains("помощ")||title.contains("правил")||title.contains("анонс")||title.contains("архив"))continue;
            boolean show=title.contains("сериал");
            boolean movie=title.contains("кино")||title.contains("фильм");
            if(series?!show:!movie||show)continue;
            URI link=localLink(TR+"/forum/",a.attr("href"),"/forum/viewforum.php");
            if(link==null||link.getRawQuery()==null)continue;
            Matcher m=FORUM_ID.matcher("?"+link.getRawQuery());if(m.find())out.add(m.group(1));
        }
        return out;
    }
    static List<TrackerLibrary.Release> parseRutor(Document d,boolean series)throws IOException{
        if(d.selectFirst("div#index")==null)throw new IOException("unexpected Rutor page");
        List<TrackerLibrary.Release> out=new ArrayList<>();
        for(Element row:d.select("div#index tr.gai, div#index tr.tum")){
            Element a=row.selectFirst("a[href^=/torrent/]");if(a==null)continue;
            Matcher m=RUTOR_ID.matcher(a.attr("href"));
            if(m.matches())add(out,RUTOR,m.group(1),a.text(),number(row.selectFirst("span.green")),series);
        }
        return out;
    }
    static List<TrackerLibrary.Release> parseRuTracker(Document d,boolean series)throws IOException{
        if(d.selectFirst("table.vf-table.forum")==null){
            if(d.selectFirst(".forumlink")!=null)return Collections.emptyList();
            throw new IOException("unexpected forum page or login required");
        }
        List<TrackerLibrary.Release> out=new ArrayList<>();
        for(Element row:d.select("table.vf-table.forum tr.hl-tr")){
            if(row.selectFirst(".seedmed, .f-dl")==null)continue;
            Element a=row.selectFirst("a.tt-text[href], a[href*=viewtopic.php]");
            String id=null,title=null;
            if(a!=null){
                URI link=localLink(TR+"/forum/",a.attr("href"),"/forum/viewtopic.php");
                if(link==null||link.getRawQuery()==null)continue;
                Matcher m=TOPIC_ID.matcher("?"+link.getRawQuery());if(!m.find())continue;
                id=m.group(1);title=a.text();
            }else{
                Element label=row.selectFirst(".tt-text"), cell=row.selectFirst("td[id^=t]");
                if(label==null||cell==null||!cell.id().matches("t[0-9]{1,12}"))continue;
                id=cell.id().substring(1);title=label.text();
            }
            add(out,RT,id,title,number(row.selectFirst(".seedmed")),series);
        }
        return out;
    }
    private static void add(List<TrackerLibrary.Release> out,String src,String id,String title,int seeds,boolean series){
        title=title.trim();
        if(title.isEmpty()||title.length()>512||out.size()>=CatalogCache.MAX_ROWS||out.stream().anyMatch(r->r.id.equals(id)))return;
        out.add(new TrackerLibrary.Release(src,id,title,seeds,series));
    }
    private static int number(Element e){
        if(e==null)return -1;
        try{return Math.max(-1,Integer.parseInt(e.text().replaceAll("[\\s\\u00a0]","")));}catch(NumberFormatException ex){return -1;}
    }
    private static Document fetch(String url)throws Exception{
        URI u=PlaylistInput.sourceUri(url);
        if(!"rutor.info".equals(u.getHost())&&!"rutracker.org".equals(u.getHost()))throw new IOException("host");
        HttpsURLConnection c=(HttpsURLConnection)u.toURL().openConnection();
        try{
            c.setInstanceFollowRedirects(false);c.setConnectTimeout(5000);c.setReadTimeout(5000);c.setUseCaches(false);
            c.setRequestProperty("User-Agent","KinoLiteRS/0.8 (catalogue reader)");
            c.setRequestProperty("Accept","text/html");c.setRequestProperty("Accept-Encoding","identity");
            CatalogFailure.checkHttp(c.getResponseCode());if(c.getContentLengthLong()>2*1024*1024)throw new PlaylistInput.TooLarge();
            try(InputStream in=c.getInputStream()){
                byte[] bytes=PlaylistInput.read(in,2*1024*1024,System.nanoTime()+TimeUnit.SECONDS.toNanos(12));
                // Jsoup reads the HTML charset declaration, including Windows-1251.
                return Jsoup.parse(new ByteArrayInputStream(bytes),null,url);
            }
        }finally{c.disconnect();}
    }
}
