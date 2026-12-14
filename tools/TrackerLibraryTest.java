package org.kinolite.probe;
import java.util.*;
public final class TrackerLibraryTest {
    public static void main(String[] args){
        List<TrackerLibrary.Release> rows=Arrays.asList(
            new TrackerLibrary.Release("Rutor","1","Тест / Test (2020) 720p",2,false),
            new TrackerLibrary.Release("RuTracker","2","Тест (2020) 1080p",9,false),
            new TrackerLibrary.Release("Rutor","3","Тест (2021) 720p",3,false),
            new TrackerLibrary.Release("Rutor","1","Тест / Test (2020) 720p",2,false),
            new TrackerLibrary.Release("Rutor","4","Тест без года",1,false),
            new TrackerLibrary.Release("RuTracker","5","Тест без года",1,false));
        List<TrackerLibrary.Work> work=TrackerLibrary.group(rows,"",true);
        if(work.size()!=4||work.get(0).releases.size()!=2||work.get(0).seedCount()!=9)throw new AssertionError("group/order");
        if(!work.get(0).releases.get(0).source.equals("RuTracker"))throw new AssertionError("rank");
        if(TrackerLibrary.group(rows,"Test",false).size()!=1)throw new AssertionError("query");
        if(TrackerLibrary.group(rows,"нет такого",true).size()!=0)throw new AssertionError("no results");
        List<TrackerLibrary.Release> serial=Arrays.asList(
            new TrackerLibrary.Release("Rutor","10","Мой сериал [S01] (2020) 720p",2,true),
            new TrackerLibrary.Release("RuTracker","11","Мой сериал [01-02 из 02] (2020) 1080p",4,true));
        if(TrackerLibrary.group(serial,"",true).size()!=1)throw new AssertionError("season label");
        List<TrackerLibrary.Release> separate=Arrays.asList(
            new TrackerLibrary.Release("Rutor","12","Тест (2020)",3,false),
            new TrackerLibrary.Release("Internet Archive","test","Тест (2020)",-1,false));
        if(TrackerLibrary.group(separate,"",true).size()!=2)throw new AssertionError("archive identity must stay independent");
        System.out.println("TrackerLibraryTest PASS");
    }
}
