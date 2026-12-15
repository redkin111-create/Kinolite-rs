package org.kinolite.probe;
import java.util.*;
import java.util.function.Function;
/** Local shelf selection, never a claim of playback availability. */
final class HomeShelf {
 private HomeShelf(){}
 static <T> List<T> choose(List<T> rows,Set<String> excluded,Function<T,String> id,int limit){
  List<T> result=new ArrayList<>();Set<String> seen=new HashSet<>(excluded);
  for(T row:rows){if(result.size()>=Math.max(0,limit))break;String key=id.apply(row);if(key!=null&&!key.isEmpty()&&seen.add(key))result.add(row);}
  return result;
 }
 static String time(long millis){long s=Math.max(0,millis)/1000;return String.format(Locale.ROOT,"%d:%02d:%02d",s/3600,(s/60)%60,s%60);}
}
