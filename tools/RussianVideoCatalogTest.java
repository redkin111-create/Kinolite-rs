package org.kinolite.probe;
import java.util.*;
public final class RussianVideoCatalogTest {
    private static int n;
    private static void check(boolean b){if(!b)throw new AssertionError("case "+n);n++;}
    public static void main(String[] args){
        check(RussianVideoCatalog.list(false,"").size()==6);
        check(RussianVideoCatalog.list(true,"").size()==1);
        check(RussianVideoCatalog.list(false,"ИВАН").size()==1);
        check(RussianVideoCatalog.list(true,"ИВАН").isEmpty());
        check(RussianVideoCatalog.get("chairs").videos.size()==2);
        check(RussianVideoCatalog.get("freud").videos.size()==12);
        check(new HashSet<>(RussianVideoCatalog.get("freud").videos).size()==12);
        String id=RussianVideoCatalog.get("ivan").videos.get(0);
        check(RussianVideoCatalog.page(id).equals("https://rutube.ru/video/"+id+"/"));
        check(RussianVideoCatalog.embed(id).startsWith("https://rutube.ru/play/embed/"+id+"?"));
        check(!RussianVideoCatalog.valid("../abc")&&!RussianVideoCatalog.valid(id+"?p=x"));
        try{RussianVideoCatalog.embed("https://example.com");throw new AssertionError();}catch(IllegalArgumentException expected){n++;}
        System.out.println("RussianVideoCatalogTest "+n+"/"+n+" PASS");
    }
}
