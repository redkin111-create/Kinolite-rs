package org.kinolite.probe;
import java.util.*;
public final class FederalTvTest {
    private static int n;
    private static void check(boolean b){if(!b)throw new AssertionError("case "+n);n++;}
    private static final class R implements ChannelNavigation.Row {
        final String t;R(String t){this.t=t;}public String id(){return t;}public String title(){return t;}public String group(){return "";}
    }
    public static void main(String[] args){
        check(FederalTv.rank("Первый канал")==0);
        check(FederalTv.rank("МУЗ-ТВ")==19);
        check(FederalTv.rank("5 канал")==4);
        check(FederalTv.rank("Россия-К")==5);
        check(FederalTv.rank("ТВ3")==14);
        check(FederalTv.rank("НТВ Витрина")<0);
        check(FederalTv.rank("МИР 24")<0);
        check(FederalTv.rank("Матч Премьер")<0);
        check(FederalTv.identity("Домашний").equals(FederalTv.identity("Dомашний")));
        check(FederalTv.matches("Пятый канал","5 канал"));
        check(!FederalTv.matches("НТВ","Первый"));
        List<R> rows=new ArrayList<>(Arrays.asList(new R("Солнце"),new R("ТНТ"),new R("Первый канал"),new R("Тамыр")));
        FederalTv.sort(rows);check(rows.get(0).t.equals("Первый канал")&&rows.get(1).t.equals("ТНТ")&&rows.get(2).t.equals("Солнце")&&rows.get(3).t.equals("Тамыр"));
        System.out.println("FederalTvTest "+n+"/"+n+" PASS");
    }
}
