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
    static String topic(TrackerLibrary.Release r){
        if(!r.id.matches("\\d{1,12}"))throw new IllegalArgumentException("id");
        if(RUTOR.equals(r.source))return RU+"/torrent/"+r.id;
        if(RT.equals(r.source))return TR+"/forum/viewtopic.php?t="+r.id;
        throw new IllegalArgumentException("source");
    }
    static List<TrackerLibrary.Release> rutor(boolean series)throws Exception{
        List<TrackerLibrary.Release> rows=new ArrayList<>();int ok=0;
        // Category paths confirmed against the published category navigation.
        for(String path:series?new String[]{"/seriali","/browse/0/16/0/0"}:new String[]{"/kino","/nashe_kino"}){
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
            try{rows.addAll(parseRutor(fetch(RU+path),series));ok++;}catch(IOException e){if(Thread.currentThread().isInterrupted())throw e;}
        }
        if(ok==0)throw new IOException("source unavailable");
        return rows;
    }
    static List<TrackerLibrary.Release> rutracker(boolean series)throws Exception{
        Document index=fetch(TR+"/forum/index.php?map=0");
        LinkedHashSet<String> ids=forums(index,series);
        if(ids.isEmpty())throw new IOException("no public film/series categories");
        List<TrackerLibrary.Release> rows=new ArrayList<>();int attempted=0,ok=0;
        for(String id:ids){
            if(attempted++>=4)break;
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
            try{
                Document doc=fetch(TR+"/forum/viewforum.php?f="+id);
                List<TrackerLibrary.Release> found=parseRuTracker(doc,series);
                // Some forums are section headings; visit a single matching child.
                if(found.isEmpty()){
                    for(String child:forums(doc,series)){
                        if(child.equals(id))continue;
                        found=parseRuTracker(fetch(TR+"/forum/viewforum.php?f="+child),series);break;
                    }
                }
                rows.addAll(found);ok++;
            }catch(IOException e){if(Thread.currentThread().isInterrupted())throw e;}
        }
        if(ok==0)throw new IOException("source unavailable");
        return rows;
    }
    static LinkedHashSet<String> forums(Document doc,boolean series){
        LinkedHashSet<String> out=new LinkedHashSet<>();
        for(Element a:doc.select(".forumlink a[href], a.forumlink[href], a[href*=viewforum.php]")){
            String title=TrackerLibrary.normalize(a.text());
            if(title.contains("обсужд")||title.contains("помощ")||title.contains("правил")||title.contains("анонс")||title.contains("архив"))continue;
            boolean show=title.contains("сериал");
            boolean movie=title.contains("кино")||title.contains("фильм");
            if(series?!show:!movie||show)continue;
            Matcher m=FORUM_ID.matcher(a.attr("href"));if(m.find())out.add(m.group(1));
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
            Element a=row.selectFirst("a.tt-text[href], a[href*=viewtopic.php]");if(a==null)continue;
            Matcher m=TOPIC_ID.matcher(a.attr("href"));
            if(m.find())add(out,RT,m.group(1),a.text(),number(row.selectFirst(".seedmed")),series);
        }
        return out;
    }
    private static void add(List<TrackerLibrary.Release> out,String src,String id,String title,int seeds,boolean series){
        title=title.trim();
        if(title.isEmpty()||title.length()>512||out.size()>=150)return;
        out.add(new TrackerLibrary.Release(src,id,title,seeds,series));
    }
    private static int number(Element e){
        if(e==null)return -1;
        try{return Integer.parseInt(e.text().replaceAll("[\\s\\u00a0]",""));}catch(NumberFormatException ex){return -1;}
    }
    private static Document fetch(String url)throws Exception{
        URI u=PlaylistInput.sourceUri(url);
        if(!"rutor.info".equals(u.getHost())&&!"rutracker.org".equals(u.getHost()))throw new IOException("host");
        HttpsURLConnection c=(HttpsURLConnection)u.toURL().openConnection();
        try{
            c.setInstanceFollowRedirects(false);c.setConnectTimeout(5000);c.setReadTimeout(5000);c.setUseCaches(false);
            c.setRequestProperty("User-Agent","KinoLiteRS/0.8 (catalogue reader)");
            c.setRequestProperty("Accept","text/html");c.setRequestProperty("Accept-Encoding","identity");
            if(c.getResponseCode()!=200||c.getContentLengthLong()>2*1024*1024)throw new IOException("source unavailable");
            try(InputStream in=c.getInputStream()){
                byte[] bytes=PlaylistInput.read(in,2*1024*1024,System.nanoTime()+TimeUnit.SECONDS.toNanos(12));
                // Jsoup reads the HTML charset declaration, including Windows-1251.
                return Jsoup.parse(new ByteArrayInputStream(bytes),null,url);
            }
        }finally{c.disconnect();}
    }
}
