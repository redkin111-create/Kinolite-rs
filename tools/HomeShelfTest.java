package org.kinolite.probe;
import java.util.*;
public final class HomeShelfTest {
 private static int n;
 private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);n++;}
 public static void main(String[] args){
  List<String> rows=Arrays.asList("a:Film A","b:Film B","a:Duplicate","c:Film C","d:Film D");
  java.util.function.Function<String,String> id=s->s.split(":",2)[0];
  check(HomeShelf.choose(rows,Set.of("b"),id,3).equals(Arrays.asList("a:Film A","c:Film C","d:Film D")),"excludes recent and duplicates");
  check(HomeShelf.choose(rows,Set.of(),id,2).equals(Arrays.asList("a:Film A","b:Film B")),"stable order and cap");
  check(HomeShelf.choose(rows,Set.of("a","b","c","d"),id,3).isEmpty(),"all excluded");
  check(HomeShelf.choose(rows,Set.of(),id,0).isEmpty(),"zero cap");
  check(HomeShelf.choose(Collections.<String>emptyList(),Set.of(),id,3).isEmpty(),"empty source");
  check(rows.size()==5,"source unchanged");
  check(HomeShelf.choose(Arrays.asList("", "x:Valid"),Set.of(),id,2).equals(List.of("x:Valid")),"empty key ignored");
  check(HomeShelf.time(3661000).equals("1:01:01")&&HomeShelf.time(59000).equals("0:00:59"),"time format");
  check(HomeShelf.time(-1).equals("0:00:00"),"negative time");
  System.out.println("HomeShelfTest "+n+"/"+n+" PASS");
 }
}
