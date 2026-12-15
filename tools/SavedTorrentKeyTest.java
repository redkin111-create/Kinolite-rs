package org.kinolite.probe;
import java.util.*;
public final class SavedTorrentKeyTest {
    private static int n;
    private static void check(boolean ok){if(!ok)throw new AssertionError("check "+n);n++;}
    public static void main(String[] args){
        String a=SavedTorrentKey.slot("m:фильм:2020"),b=SavedTorrentKey.slot("m:фильм:2021");
        check(SavedTorrentKey.valid(a)&&!a.equals(b));
        check(a.equals(SavedTorrentKey.slot("m:фильм:2020")));
        check(SavedTorrentKey.slot(null)==null&&SavedTorrentKey.slot("")==null);
        check(SavedTorrentKey.slot("a\n") == null&&SavedTorrentKey.slot("x".repeat(1025))==null);
        check(!SavedTorrentKey.valid("../x"));
        check(SavedTorrentKey.slots(new String[]{a+".bin",a+".bin.bak",b+".bin.new","unrelated"}).equals(Set.of(a,b)));
        Set<String> full=new HashSet<>();for(int i=0;i<SavedTorrentKey.LIMIT;i++)full.add(SavedTorrentKey.slot("work:"+i));
        check(!SavedTorrentKey.canSave(full,a));
        check(SavedTorrentKey.canSave(full,SavedTorrentKey.slot("work:0")));
        check(SavedTorrentKey.canSave(Set.of(),a)&&!SavedTorrentKey.canSave(Set.of(),"bad"));
        check(SavedTorrentKey.label(null).equals("Мой источник"));
        check(SavedTorrentKey.label(" Название\n\tфильма ").equals("Название фильма"));
        check(SavedTorrentKey.label("x".repeat(300)).length()==256);
        check(SavedTorrentKey.label("x".repeat(255)+"😀").length()==255);
        System.out.println("SavedTorrentKeyTest "+n+"/"+n+" PASS");
    }
}
