package org.kinolite.probe;
import java.net.URI;
import java.util.*;
import java.util.function.Function;
import java.util.regex.*;
/** Follow only pagination links supplied by the current public listing. */
final class CatalogPaging {
    private static final Pattern RU=Pattern.compile("/browse/(\\d{1,5})/(\\d{1,4})/(0|000)/0/?");
    private CatalogPaging(){}
    private static URI local(URI base,String href){
        try{URI u=base.resolve(href);if(!"https".equals(u.getScheme())||!base.getHost().equals(u.getHost())||u.getRawUserInfo()!=null||u.getPort()!=-1||u.getRawFragment()!=null)return null;return u;}catch(RuntimeException e){return null;}
    }
    static String rutor(String page,List<String> links){
        URI base=URI.create(page);if(!"rutor.info".equals(base.getHost()))return null;
        Matcher current=RU.matcher(base.getPath());int index=0,category=-1;
        if(current.matches()){index=Integer.parseInt(current.group(1));category=Integer.parseInt(current.group(2));}
        else if(!Arrays.asList("/kino","/nashe_kino","/seriali").contains(base.getPath()))return null;
        String result=null;Integer foundCategory=null;
        for(String href:links){URI u=local(base,href);if(u==null||u.getRawQuery()!=null)continue;Matcher m=RU.matcher(u.getPath());if(!m.matches())continue;
            int next=Integer.parseInt(m.group(1)),cat=Integer.parseInt(m.group(2));
            if(next!=index+1||cat==0||(category>=0&&cat!=category))continue;
            if(foundCategory!=null&&foundCategory!=cat)return null;foundCategory=cat;result=u.toString();
        }return result;
    }
    private static Map<String,Integer> forum(URI u){
        if(u==null||!"/forum/viewforum.php".equals(u.getPath())||u.getRawQuery()==null)return null;
        Map<String,Integer> fields=new HashMap<>();for(String p:u.getRawQuery().split("&",-1)){
            String[] kv=p.split("=",-1);if(kv.length!=2||!(kv[0].equals("f")||kv[0].equals("start"))||!kv[1].matches("[0-9]{1,8}")||fields.putIfAbsent(kv[0],Integer.parseInt(kv[1]))!=null)return null;
        }return fields.containsKey("f")&&fields.get("f")>0?fields:null;
    }
    static String rutracker(String page,List<String> links){
        URI base=URI.create(page);if(!"rutracker.org".equals(base.getHost()))return null;Map<String,Integer> current=forum(base);if(current==null)return null;
        int start=current.getOrDefault("start",0),best=Integer.MAX_VALUE;String result=null;
        for(String href:links){URI u=local(base,href);Map<String,Integer> next=forum(u);if(next==null||!current.get("f").equals(next.get("f")))continue;
            int n=next.getOrDefault("start",0);if(n>start&&n-start<=200&&n<best){best=n;result=u.toString();}
        }return result;
    }
    static <T> List<T> interleave(List<List<T>> pages,int cap,Function<T,String> key){
        List<T> result=new ArrayList<>();Set<String> seen=new HashSet<>();int max=0;for(List<T> page:pages)max=Math.max(max,page.size());
        for(int i=0;i<max&&result.size()<cap;i++)for(List<T> page:pages){if(i>=page.size())continue;T row=page.get(i);if(seen.add(key.apply(row)))result.add(row);if(result.size()>=cap)break;}
        return result;
    }
}
