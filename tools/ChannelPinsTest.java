package org.kinolite.probe;
import java.util.*;
public final class ChannelPinsTest {
    private static int n;
    private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);n++;}
    private record Row(String id,String title,String group) implements ChannelNavigation.Row{}
    public static void main(String[] args){
        Row a=new Row("iptv:1:0","ТНТ","Развлечения"),b=new Row("iptv:2:7"," тнт ","Развлечения"),c=new Row("iptv:2:8","СТС","Развлечения"),d=new Row("iptv:2:9","ТНТ","Другие");
        String k=ChannelPins.key(a);check(ChannelPins.valid(k),"hash shape");
        check(k.equals(ChannelPins.key(b)),"playlist revision independent");
        check(!k.equals(ChannelPins.key(c))&&!k.equals(ChannelPins.key(d)),"title and group separation");
        check(ChannelPins.key(new Row("x"," ","g"))==null,"empty title");
        check(ChannelPins.key(new Row("x","x\0y","g"))==null,"separator guard");
        Map<String,String> keys=ChannelPins.unique(List.of(b,c,d));check(keys.size()==3,"unique keys");
        check("iptv:2:7".equals(ChannelPins.resolve(keys,k)),"resolve after refresh");
        check(ChannelPins.ids(keys,Set.of(k)).equals(Set.of(b.id())),"favorite match");
        check(ChannelPins.resolve(ChannelPins.unique(List.of(a,b,c)),k)==null,"ambiguous match rejected");
        check(ChannelPins.resolve(keys,"bad")==null,"invalid last channel");
        check(ChannelPins.sanitize(List.of(k,k,"bad")).equals(Set.of(k)),"dedup invalid entries");
        List<String> many=new ArrayList<>();for(int i=0;i<200;i++)many.add(ChannelPins.key(new Row("id"+i,"Title "+i,"g")));
        check(ChannelPins.sanitize(many).size()==ChannelPins.LIMIT,"bounded favorites");
        System.out.println("ChannelPinsTest "+n+"/"+n+" PASS");
    }
}
