package org.kinolite.probe;
import java.text.Normalizer;
import java.util.*;

/** Terrestrial multiplex order. Exact normalized aliases, never fuzzy matching a different channel. */
final class FederalTv {
    private static final String[][] NAMES={
        {"Первый канал","Первый","Первый канал HD"},
        {"Россия 1","Россия-1","Россия 1 HD"},
        {"Матч ТВ","Матч!","Матч ТВ HD"},
        {"НТВ","НТВ HD"},
        {"Пятый канал","5 канал","Петербург 5 канал"},
        {"Россия Культура","Россия К","Культура","Россия-К"},
        {"Россия 24","Россия-24","Россия 24 HD"},
        {"Карусель","Детско-юношеский телеканал Карусель"},
        {"ОТР","Общественное телевидение России"},
        {"ТВ Центр","ТВЦ","ТВ Центр Москва"},
        {"РЕН ТВ","РЕН","РЕН-ТВ"},
        {"Спас","СПАС ТВ"},
        {"СТС","СТС HD"},
        {"Домашний","Dомашний","Домашний HD"},
        {"ТВ-3","ТВ3"},
        {"Пятница!","Пятница"},
        {"Звезда","Телеканал Звезда"},
        {"МИР","Телеканал МИР","Мир HD"},
        {"ТНТ","ТНТ HD"},
        {"Муз-ТВ","Муз ТВ","МУЗТВ"}
    };
    private static final Map<String,Integer> RANKS=new HashMap<>();
    static {for(int i=0;i<NAMES.length;i++)for(String alias:NAMES[i])RANKS.put(normalize(alias),i);}
    private FederalTv(){}
    static String normalize(String s){return Normalizer.normalize(s==null?"":s,Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).replace('ё','е').replaceAll("[^\\p{L}\\p{N}]+","");}
    static int rank(String name){
        Integer n=RANKS.get(normalize(name));return n==null?-1:n;
    }
    static String identity(String name){int n=rank(name);return n<0?normalize(name):"federal:"+n;}
    static boolean matches(String name,String query){
        String q=normalize(query);if(q.isEmpty())return true;
        if(normalize(name).contains(q))return true;
        int n=rank(name);if(n>=0)for(String alias:NAMES[n])if(normalize(alias).contains(q))return true;
        return false;
    }
    static <T extends ChannelNavigation.Row> void sort(List<T> rows){
        // Stable sort leaves all non-federal channels in their supplied order.
        rows.sort(Comparator.comparingInt(r->{int n=rank(r.title());return n<0?100:n;}));
    }
}
