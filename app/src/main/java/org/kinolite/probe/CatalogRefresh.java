package org.kinolite.probe;
import java.util.*;
import java.util.function.Function;
/** Merge metadata only. A partial response must not erase the previous snapshot. */
final class CatalogRefresh {
    private CatalogRefresh(){}
    static <T> List<T> merge(List<T> old,List<T> current,boolean partial,int limit,Function<T,String> key){
        if(limit<0)throw new IllegalArgumentException("limit");
        Map<String,T> result=new LinkedHashMap<>();
        for(List<T> input:Arrays.asList(current,partial?old:Collections.<T>emptyList())){
            for(T row:input){
                if(result.size()>=limit)break;
                result.putIfAbsent(key.apply(row),row);
            }
        }
        return new ArrayList<>(result.values());
    }
}
