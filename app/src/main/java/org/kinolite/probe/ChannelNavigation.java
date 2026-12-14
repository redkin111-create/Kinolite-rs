package org.kinolite.probe;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
final class ChannelNavigation {
    interface Row { String id(); String title(); String group(); }
    private ChannelNavigation(){}
    static boolean matches(Row item,String group,String query){
        return (group==null||group.equals(item.group()))&&(query==null||query.trim().isEmpty()||
            item.title().toLowerCase(Locale.ROOT).contains(query.trim().toLowerCase(Locale.ROOT)));
    }
    static <T extends Row> List<T> select(List<T> all,String group,String query,String current){
        ArrayList<T> out=new ArrayList<>();boolean found=false;
        for(T i:all)if(matches(i,group,query)){out.add(i);found|=i.id().equals(current);}
        return found?out:new ArrayList<>(all);
    }
    static int index(List<? extends Row> rows,String id){
        for(int i=0;i<rows.size();i++)if(rows.get(i).id().equals(id))return i;return -1;
    }
    static String adjacent(List<? extends Row> rows,String id,boolean forward){
        int i=index(rows,id);if(i<0||rows.isEmpty())return null;
        return rows.get((i+(forward?1:rows.size()-1))%rows.size()).id();
    }
}
