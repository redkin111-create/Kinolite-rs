package org.kinolite.probe;
import java.util.*;
public final class EpisodeLayoutTest {
    private static int n;
    private static void check(boolean ok,String label){if(!ok)throw new AssertionError(label);n++;}
    public static void main(String[] args){
        var a=EpisodeLayout.parse("Show.S01E01.mkv");var b=EpisodeLayout.parse("show S01E02.1080p.mkv");
        check(a.season==1&&a.episode==1,"episode");
        check(EpisodeLayout.sameFamily(a,b),"same show");
        check(!EpisodeLayout.sameFamily(a,EpisodeLayout.parse("Other.S01E02.mkv")),"other show");
        check(!EpisodeLayout.sameFamily(a,EpisodeLayout.parse("Show.S02E02.mkv")),"other season");
        check(!EpisodeLayout.sameFamily(EpisodeLayout.parse("S01E01.mkv"),EpisodeLayout.parse("S01E02.mkv")),"missing title");
        check(!EpisodeLayout.sameFamily(EpisodeLayout.parse("A/Show.S01E01.mkv"),EpisodeLayout.parse("B/Show.S01E02.mkv")),"different folder");
        check(EpisodeLayout.parse("Show.S01E01.2x03.mkv").episode==-1,"conflicting formats");
        check(EpisodeLayout.parse("Show.S01E01-S01E02.mkv").episode==-1,"range");
        check(EpisodeLayout.parse("Show.S01E00.mkv").episode==-1,"zero episode");
        check(EpisodeLayout.parse("movie.1920x1080.mkv").episode==-1,"resolution");
        check(EpisodeLayout.parse("Show/Сезон 3/Серия 7.mp4").episode==7,"Russian path");
        check(EpisodeLayout.parse("Show.1x10.mkv").episode==10,"alternate format");
        Map<Integer,List<Integer>> groups=EpisodeLayout.groups(List.of(2,-1,1,1,0,-1));
        check(new ArrayList<>(groups.keySet()).equals(List.of(0,1,2,-1)),"sorted seasons and unknown last");
        check(groups.get(1).equals(List.of(2,3))&&groups.get(-1).equals(List.of(1,5)),"preserved indices");
        check(EpisodeLayout.groups(List.of()).isEmpty(),"empty");
        System.out.println("EpisodeLayoutTest "+n+"/"+n+" PASS");
    }
}
