package org.kinolite.probe;
import org.jsoup.Jsoup;
import java.io.IOException;
import java.util.*;
/** Offline synthetic fixture checks; no tracker requests. */
public final class TrackerBrowseTest {
    private static int n;
    private static void check(boolean pass,String name){if(!pass)throw new AssertionError(name);n++;}
    public static void main(String[] args)throws Exception{
        String ru="<div id=index><table><tr class=gai><td><a href='/torrent/12/name'>Тест (2020)</a><span class=green>1 234</span></td></tr>"
            +"<tr class=tum><td><a href='/torrent/12/other'>duplicate</a></td></tr>"
            +"<tr class=gai><td><a href='/torrent/no-id'>bad</a></td></tr>"
            +"<tr class=gai><td><a href='/torrent/13'>Second</a><span class=green>-42</span></td></tr></table></div>";
        List<TrackerLibrary.Release> r=TrackerBrowse.parseRutor(Jsoup.parse(ru),false);
        check(r.size()==2&&r.get(0).id.equals("12"),"Rutor dedup and malformed id");
        check(r.get(0).seeds==1234&&r.get(1).seeds==-1,"reported seeds");
        String rt="<table class='vf-table forum'><tr class=hl-tr><td><a class=tt-text href='viewtopic.php?t=44'>Сериал (2021)</a><span class=seedmed>7</span></td></tr>"
            +"<tr class=hl-tr><td><a class=tt-text href='https://other.invalid/forum/viewtopic.php?t=45'>foreign link</a><span class=seedmed>6</span></td></tr>"
            +"<tr class=hl-tr><td><a class=tt-text href='viewtopic.php?t=46'>not a release row</a></td></tr></table>";
        r=TrackerBrowse.parseRuTracker(Jsoup.parse(rt),true);
        check(r.size()==1&&r.get(0).id.equals("44")&&r.get(0).series,"RuTracker local link and row type");
        check(r.get(0).seeds==7,"RuTracker seeds");
        String span="<table class='vf-table forum'><tr class=hl-tr><td id='t2001'>2001</td><td><span class=tt-text>Фильм</span><span class=seedmed>8</span></td></tr></table>";
        r=TrackerBrowse.parseRuTracker(Jsoup.parse(span),false);
        check(r.size()==1&&r.get(0).id.equals("2001")&&r.get(0).raw.equals("Фильм"),"span title and numeric topic cell");
        String forums="<a class=forumlink href='viewforum.php?f=3'>Фильмы</a><a href='viewforum.php?f=4'>Сериалы</a><a href='https://other.invalid/forum/viewforum.php?f=5'>Фильмы</a><a href='viewforum.php?f=6'>Обсуждение фильмов</a>";
        check(TrackerBrowse.forums(Jsoup.parse(forums),false).equals(new LinkedHashSet<>(Arrays.asList("3"))),"film forum discovery");
        check(TrackerBrowse.forums(Jsoup.parse(forums),true).equals(new LinkedHashSet<>(Arrays.asList("4"))),"series forum discovery");
        try{TrackerBrowse.parseRutor(Jsoup.parse("<form>Login</form>"),false);throw new AssertionError("unexpected page accepted");}catch(IOException expected){n++;}
        try{TrackerBrowse.parseRuTracker(Jsoup.parse("<form>Login</form>"),false);throw new AssertionError("unexpected page accepted");}catch(IOException expected){n++;}
        check(TrackerBrowse.parseRutor(Jsoup.parse("<div id=index><table></table></div>"),false).isEmpty(),"empty listing is not an exception");
        System.out.println("TrackerBrowseTest "+n+"/"+n+" PASS");
    }
}
