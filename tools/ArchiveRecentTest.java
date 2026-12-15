package org.kinolite.probe;
import java.util.*;
public final class ArchiveRecentTest {
    private static int n;
    private static void check(boolean ok,String label){if(!ok)throw new AssertionError(label);n++;}
    private static final String HASH="a".repeat(64), HASH2="b".repeat(64);
    public static void main(String[] args){
        ArchiveRecent h=new ArchiveRecent();
        h.save("open-film",HASH,1,"Фильм",42000,100);
        h.save("open-film",HASH,2,"Серия 2",15000,101);
        check(h.entries().size()==2,"separate files");
        check(h.entries().get(0).index==2,"latest first");
        ArchiveRecent d=ArchiveRecent.decode(h.encode());
        check(d.entries().size()==2&&d.entries().get(1).title.equals("Фильм"),"roundtrip unicode");
        d.save("open-film",HASH,1,"Фильм",50000,102);
        check(d.entries().get(0).position==50000&&d.entries().size()==2,"replace progress");
        d.save("open-film",HASH,1,"Фильм",0,103);
        check(d.entries().size()==1,"completed removes exact file");
        d.save("open-film",HASH2,2,"Changed",3000,104);
        check(d.entries().size()==2,"descriptor versions separate");
        check(d.entries().get(0).matches("open-film",HASH2,2)&&!d.entries().get(0).matches("open-film",HASH,2),"exact identity");
        d.save("../bad",HASH,0,"No",100,105);d.save("open-film","bad",0,"No",100,105);d.save("open-film",HASH,-1,"No",100,105);
        check(d.entries().size()==2,"invalid identity ignored");
        d.save("open-film",HASH,3,"x".repeat(1000),100,106);
        check(d.entries().get(0).title.length()<=ArchiveRecent.MAX_TITLE,"bounded titles");
        check(!d.encode().contains("Фильм")&&!d.encode().contains("https://"),"only bounded encoded data");
        check(ArchiveRecent.decode(d.encode()+"corrupt\n").entries().size()==3,"bad row skipped");
        check(ArchiveRecent.decode("x".repeat(ArchiveRecent.MAX_SNAPSHOT+1)).entries().isEmpty(),"snapshot limit");
        for(int i=0;i<60;i++)d.save("test-"+i,HASH,0,"Open",100,200+i);
        check(d.entries().size()==ArchiveRecent.LIMIT&&d.entries().get(0).id.equals("test-59"),"bounded recent entries");
        check(ArchiveRecent.decode(d.encode()).entries().size()==ArchiveRecent.LIMIT,"bounded roundtrip");
        d.clear();check(d.entries().isEmpty(),"clear");
        System.out.println("ArchiveRecentTest "+n+"/"+n+" PASS");
    }
}
