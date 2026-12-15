package org.kinolite.probe;
import java.util.*;
public final class GenreTasteTest {
 private static int n;
 private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);n++;}
 public static void main(String[] args){
  Map<String,Set<Integer>> genres=new LinkedHashMap<>();
  genres.put("favorite-a",Set.of(1,2));genres.put("favorite-b",Set.of(1));genres.put("similar-a",Set.of(1,2));genres.put("similar-b",Set.of(1));genres.put("similar-c",Set.of(2));genres.put("unrelated",Set.of(3));genres.put("unknown",Set.of());
  List<String> rows=List.of("unknown","similar-c","favorite-a","similar-b","unrelated","similar-a","favorite-b","similar-a");Set<String> likes=Set.of("favorite-a","favorite-b");
  check(GenreTaste.rank(rows,likes,genres,10).equals(List.of("similar-a","similar-b","similar-c")),"overlap with explicit favorites");
  check(GenreTaste.rank(rows,likes,genres,2).equals(List.of("similar-a","similar-b")),"cap");
  check(GenreTaste.rank(rows,Set.of("missing"),genres,10).isEmpty(),"no fabricated recommendations");
  check(GenreTaste.rank(rows,Set.of(),genres,10).isEmpty(),"no interests");
  check(GenreTaste.rank(rows,likes,genres,0).isEmpty(),"zero cap");
  check(GenreTaste.rank(List.of("similar-b","similar-a"),Set.of("favorite-b"),genres,10).equals(List.of("similar-b","similar-a")),"stable tie order");
  check(GenreTaste.rank(rows,likes,Map.of(),10).isEmpty(),"no metadata");
  check(rows.size()==8&&genres.size()==7,"inputs unchanged");
  System.out.println("GenreTasteTest "+n+"/"+n+" PASS");
 }
}
