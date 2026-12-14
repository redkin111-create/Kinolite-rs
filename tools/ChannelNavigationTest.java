package org.kinolite.probe;
import java.util.List;
public final class ChannelNavigationTest {
    record Row(String id,String title,String group) implements ChannelNavigation.Row {}
    private static int checks;
    private static void check(boolean yes){if(!yes)throw new AssertionError("check "+checks);checks++;}
    public static void main(String[] args){
        Row a=new Row("a","Первый канал","Основные"),b=new Row("b","Россия 1","Основные"),
            c=new Row("c","Кино 24","Кино"),d=new Row("d","Радио","");
        List<Row> all=List.of(a,b,c,d);
        check(ChannelNavigation.matches(a,null," ПЕРВЫЙ "));
        check(!ChannelNavigation.matches(a,"Кино","Первый"));
        check(ChannelNavigation.matches(d,"",null));
        check(!ChannelNavigation.matches(d,"Основные",""));
        check(ChannelNavigation.select(all,"Основные","", "b").equals(List.of(a,b)));
        check(ChannelNavigation.select(all,"Кино","", "a").equals(all));
        check(ChannelNavigation.select(all,null,"КИНО", "c").equals(List.of(c)));
        check(ChannelNavigation.select(all,"invalid","",null).equals(all));
        check(ChannelNavigation.index(all,"d")==3);
        check(ChannelNavigation.index(all,"missing")==-1);
        check("a".equals(ChannelNavigation.adjacent(all,"d",true)));
        check("d".equals(ChannelNavigation.adjacent(all,"a",false)));
        check("a".equals(ChannelNavigation.adjacent(List.of(a,b),"b",true)));
        check("c".equals(ChannelNavigation.adjacent(List.of(c),"c",false)));
        check(ChannelNavigation.adjacent(List.of(),"a",true)==null);
        check(ChannelNavigation.adjacent(all,"missing",false)==null);
        System.out.println("ChannelNavigation: "+checks+" checks PASS");
    }
}
