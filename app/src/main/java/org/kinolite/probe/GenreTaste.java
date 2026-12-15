package org.kinolite.probe;
import java.util.*;
/** Rank only candidates with known genres overlapping explicit local favorites. */
final class GenreTaste {
 private GenreTaste(){}
 static List<String> rank(List<String> candidates,Set<String> favorites,Map<String,Set<Integer>> genres,int limit){
  if(limit<=0)return Collections.emptyList();Map<Integer,Integer> weights=new HashMap<>();
  for(String key:favorites)for(int genre:genres.getOrDefault(key,Collections.emptySet()))if(genre>0)weights.merge(genre,1,Integer::sum);
  Map<String,Integer> scores=new LinkedHashMap<>();
  for(String key:candidates){if(favorites.contains(key)||scores.containsKey(key))continue;int score=0;for(int g:genres.getOrDefault(key,Collections.emptySet()))score+=weights.getOrDefault(g,0);if(score>0)scores.put(key,score);}
  List<String> result=new ArrayList<>(scores.keySet());result.sort(Comparator.comparingInt((String k)->scores.get(k)).reversed());return new ArrayList<>(result.subList(0,Math.min(limit,result.size())));
 }
}
