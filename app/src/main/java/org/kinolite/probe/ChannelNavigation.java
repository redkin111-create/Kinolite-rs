package org.kinolite.probe;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
final class ChannelNavigation {
    private ChannelNavigation(){}
    static boolean matches(CatalogSnapshot.Item item,String group,String query){
        return (group==null||group.equals(item.group))&&(query==null||query.trim().isEmpty()||
            item.title.toLowerCase(Locale.ROOT).contains(query.trim().toLowerCase(Locale.ROOT)));
    }
    static List<CatalogSnapshot.Item> select(List<CatalogSnapshot.Item> all,String group,String query,String current){
        ArrayList<CatalogSnapshot.Item> out=new ArrayList<>();boolean found=false;
        for(CatalogSnapshot.Item i:all)if(matches(i,group,query)){out.add(i);found|=i.id.equals(current);}
        return found?out:new ArrayList<>(all);
    }
    static int index(List<CatalogSnapshot.Item> rows,String id){
        for(int i=0;i<rows.size();i++)if(rows.get(i).id.equals(id))return i;return -1;
    }
    static String adjacent(List<CatalogSnapshot.Item> rows,String id,boolean forward){
        int i=index(rows,id);if(i<0||rows.isEmpty())return null;
        return rows.get((i+(forward?1:rows.size()-1))%rows.size()).id;
    }
}
