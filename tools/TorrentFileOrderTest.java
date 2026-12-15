package org.kinolite.probe;

import java.util.*;

public final class TorrentFileOrderTest {
    private static int n;
    private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);n++;}
    public static void main(String[] args){
        check("Сезон 2, серия 3".equals(TorrentFileOrder.episodeLabel("Show.S02E03.1080p.mkv")),"SxxEyy");
        check("Сезон 1, серия 10".equals(TorrentFileOrder.episodeLabel("Show.1x10.mkv")),"1x10");
        check("Сезон 3, серия 7".equals(TorrentFileOrder.episodeLabel("Сезон 3/Серия 7.mp4")),"Russian directory");
        check("".equals(TorrentFileOrder.episodeLabel("movie.1920x1080.mkv")),"resolution not episode");
        check("".equals(TorrentFileOrder.episodeLabel("movie.2026.1080p.mkv")),"year not episode");
        check("".equals(TorrentFileOrder.episodeLabel("Show.S01E00.mkv")),"unknown episode zero");
        check("".equals(TorrentFileOrder.episodeLabel("Show.S01E02E03.mkv")),"combined episodes not mislabeled");
        check("".equals(TorrentFileOrder.episodeLabel("Show.S01E02-E03.mkv")),"episode range not mislabeled");
        List<TorrentFileOrder.Entry> a=new ArrayList<>(Arrays.asList(new TorrentFileOrder.Entry(0,"Show.S02E01.mkv",10),new TorrentFileOrder.Entry(1,"Show.S01E10.mkv",10),new TorrentFileOrder.Entry(2,"Show.S01E02.mkv",10),new TorrentFileOrder.Entry(3,"Extras 10.mp4",10),new TorrentFileOrder.Entry(4,"Extras 2.mp4",10)));
        List<TorrentFileOrder.Entry> sorted=TorrentFileOrder.sorted(a);
        check(sorted.stream().map(e->e.index).toList().equals(Arrays.asList(2,1,0,4,3)),"episode then natural order");
        check(a.get(0).index==0,"original unchanged");
        check(TorrentFileOrder.sorted(Collections.emptyList()).isEmpty(),"empty input");
        check(TorrentFileOrder.sorted(Arrays.asList(new TorrentFileOrder.Entry(8,"File 02",10),new TorrentFileOrder.Entry(6,"File 2",10))).get(0).index==6,"stable tie by index");
        System.out.println("TorrentFileOrderTest "+n+"/"+n+" PASS");
    }
}
