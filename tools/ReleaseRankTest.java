package org.kinolite.probe;
public final class ReleaseRankTest {
    private static int n;
    private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);n++;}
    public static void main(String[] args){
        check(ReleaseRank.language("Фильм русский 2020") == 0,"title is not audio");
        check(ReleaseRank.language("Audio: Russian / English | 1080p")==3,"dual audio");
        check(ReleaseRank.language("Звук: русский; субтитры: English")==1,"explicit field");
        check(ReleaseRank.language("Audio: ENG") == 2,"English tag");
        check(ReleaseRank.language("Audio: rush") == 0,"word boundary");
        check(ReleaseRank.language(null)==0&&ReleaseRank.language("x".repeat(1025))==0,"bounds");
        check(ReleaseRank.compare(1,720,1,2,720,999,1,720)<0,"audio preference");
        check(ReleaseRank.compare(0,720,1,2,720,999,1,720)<0,"unknown before explicit mismatch");
        check(ReleaseRank.compare(1,720,1,1,1080,999,1,720)<0,"cap preference");
        check(ReleaseRank.compare(1,576,1,1,480,999,1,720)<0,"closest below cap");
        check(ReleaseRank.compare(1,0,1,1,1080,999,1,720)<0,"unknown before above cap");
        check(ReleaseRank.compare(1,1080,1,1,2160,999,1,720)<0,"closest above cap");
        check(ReleaseRank.compare(0,480,5,0,2160,4,0,0)<0,"no preference sorts by seeds");
        check(ReleaseRank.audioPreference(3)==0&&ReleaseRank.qualityPreference(999)==0,"invalid defaults");
        check(ReleaseRank.label(3).equals("RU + EN")&&ReleaseRank.label(0).isEmpty(),"labels");
        System.out.println("ReleaseRankTest "+n+"/"+n+" PASS");
    }
}
