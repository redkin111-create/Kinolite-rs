package org.kinolite.probe;
import java.util.*;
public final class CatalogRefreshTest {
    private static int n;
    private static void check(boolean pass,String name){if(!pass)throw new AssertionError(name);n++;}
    public static void main(String[] args){
        List<String> old=Arrays.asList("1:old","2:old","3:old");
        List<String> current=Arrays.asList("2:new","4:new","2:duplicate");
        java.util.function.Function<String,String> id=s->s.split(":",2)[0];
        check(CatalogRefresh.merge(old,current,true,10,id).equals(Arrays.asList("2:new","4:new","1:old","3:old")),"partial preserves old and prefers incoming");
        check(CatalogRefresh.merge(old,current,false,10,id).equals(Arrays.asList("2:new","4:new")),"complete replaces old");
        check(CatalogRefresh.merge(old,Collections.emptyList(),true,10,id).equals(old),"empty partial preserves old");
        check(CatalogRefresh.merge(old,current,true,2,id).equals(Arrays.asList("2:new","4:new")),"bounded");
        check(CatalogRefresh.merge(old,current,false,0,id).isEmpty(),"zero limit");
        check(CatalogRefresh.merge(Collections.emptyList(),current,true,10,id).equals(Arrays.asList("2:new","4:new")),"first partial refresh");
        check(old.equals(Arrays.asList("1:old","2:old","3:old")),"no mutation");
        System.out.println("CatalogRefreshTest "+n+"/"+n+" PASS");
    }
}
