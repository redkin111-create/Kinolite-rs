package org.kinolite.probe;
import java.util.*;
public final class EpisodeNextTest {
    static int n;
    static TorrentFileOrder.Entry e(int i,String s){return new TorrentFileOrder.Entry(i,s,10);}
    static void check(boolean b){if(!b)throw new AssertionError("check "+n);n++;}
    public static void main(String[] args){
        var a=e(8,"Show.S01E01.mkv");var b=e(3,"Show.S01E02.mkv");var c=e(9,"Show.S01E03.mkv");var d=e(4,"Show.S02E01.mkv");
        check(EpisodeNext.choose(List.of(c,a,d,b),8)==3);
        check(EpisodeNext.choose(List.of(a,c),8)==-1);
        check(EpisodeNext.choose(List.of(a,b,c,d),9)==-1);
        check(EpisodeNext.choose(List.of(a,b,e(6,"Show.S01E02.mp4")),8)==-1);
        check(EpisodeNext.choose(List.of(a,b,e(6,"Show.S01E01.mp4")),8)==-1);
        check(EpisodeNext.choose(List.of(a,b),99)==-1);
        check(EpisodeNext.choose(List.of(a,a,b),8)==-1);
        check(EpisodeNext.choose(List.of(e(0,"Movie.mkv"),b),0)==-1);
        check(EpisodeNext.choose(List.of(e(0,"Show.S01E01-E02.mkv"),c),0)==-1);
        check(EpisodeNext.choose(List.of(),0)==-1);
        System.out.println("EpisodeNextTest "+n+"/"+n+" PASS");
    }
}
