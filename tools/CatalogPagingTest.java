package org.kinolite.probe;
import java.util.*;
public final class CatalogPagingTest {
    private static int n;
    private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);n++;}
    public static void main(String[] args){
        String ru="https://rutor.info",rt="https://rutracker.org/forum/viewforum.php?f=7";
        check((ru+"/browse/1/16/0/0").equals(CatalogPaging.rutor(ru+"/browse/0/16/0/0",List.of("/browse/1/16/0/0","/browse/2/16/0/0"))),"numeric next");
        check(CatalogPaging.rutor(ru+"/browse/0/16/0/0",List.of("/browse/1/3/0/0"))==null,"reject different category");
        check(CatalogPaging.rutor(ru+"/kino",List.of("/browse/1/0/0/0"))==null,"reject all categories");
        check(CatalogPaging.rutor(ru+"/kino",List.of("/browse/1/1/0/0","/browse/1/2/0/0"))==null,"ambiguous slug");
        check((ru+"/browse/1/1/0/0").equals(CatalogPaging.rutor(ru+"/kino",List.of("/browse/1/1/0/0"))),"explicit slug paging");
        check(CatalogPaging.rutor(ru+"/kino",List.of("https://evil.invalid/browse/1/1/0/0","/browse/1/1/0/0?x=1"))==null,"host and query guard");
        check((rt+"&start=50").equals(CatalogPaging.rutracker(rt,List.of("viewforum.php?f=7&start=100","viewforum.php?f=7&start=50"))),"nearest forum page");
        check(CatalogPaging.rutracker(rt,List.of("viewforum.php?f=8&start=50","viewforum.php?f=7&start=99999","viewforum.php?f=7&start=50&sid=secret"))==null,"forum scope and offset guard");
        check(CatalogPaging.rutracker(rt+"&start=50",List.of("viewforum.php?f=7&start=0","viewforum.php?f=7&start=50"))==null,"no back or loop");
        check(CatalogPaging.rutracker(rt,List.of("https://evil.invalid/forum/viewforum.php?f=7&start=50","viewforum.php?f=7&f=8&start=50"))==null,"foreign or duplicate fields");
        check(CatalogPaging.interleave(List.of(List.of("a","b","c"),List.of("x","a","y")),4,s->s).equals(List.of("a","x","b","c")),"fair unique cap");
        check(CatalogPaging.interleave(List.of(List.of("a"),List.of("b")),0,s->s).isEmpty(),"zero cap");
        check(CatalogPaging.interleave(List.of(List.of(),List.of("x","y")),4,s->s).equals(List.of("x","y")),"empty category");
        System.out.println("CatalogPagingTest "+n+"/"+n+" PASS");
    }
}
