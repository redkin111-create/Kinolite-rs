package org.kinolite.probe;
import java.io.*;
import java.nio.file.*;
import java.util.*;
public final class CatalogCacheTest {
    private static int checks;
    private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);checks++;}
    public static void main(String[] args)throws Exception{
        File dir=Files.createTempDirectory("kinolite-catalog-test").toFile();long now=1800000000000L;
        try{
            List<CatalogCache.Row> rows=Arrays.asList(new CatalogCache.Row("1","Кино (2020)",12),new CatalogCache.Row("2","Сериал",-1));
            CatalogCache.write(dir,"Rutor",false,now,rows);
            CatalogCache.Snapshot s=CatalogCache.read(dir,"Rutor",false,now);
            check(s!=null&&s.rows.size()==2,"round trip");
            check(s.rows.get(0).title.equals("Кино (2020)")&&s.rows.get(1).seeds==-1,"Unicode and seed count");
            check(s.fresh(now+CatalogCache.FRESH_MS-1)&&!s.fresh(now+CatalogCache.FRESH_MS),"freshness boundary");
            check(CatalogCache.read(dir,"Rutor",true,now)==null&&CatalogCache.read(dir,"RuTracker",false,now)==null,"source and section isolation");
            check(CatalogCache.read(dir,"Rutor",false,now+CatalogCache.MAX_AGE_MS)==null,"expired cache");
            check(CatalogCache.read(dir,"Rutor",false,now-1)==null,"future timestamp rejected");
            check(CatalogCache.usable(now,now+CatalogCache.MAX_AGE_MS-1)&&!CatalogCache.usable(now,now+CatalogCache.MAX_AGE_MS)&&!CatalogCache.usable(now,now-1),"memory age policy");
            CatalogCache.write(dir,"Rutor",false,now+1,Collections.singletonList(new CatalogCache.Row("3","Новая запись",0)));
            s=CatalogCache.read(dir,"Rutor",false,now+1);check(s!=null&&s.rows.size()==1&&s.rows.get(0).id.equals("3"),"replace snapshot");
            try{CatalogCache.write(dir,"Rutor",false,now+2,Collections.singletonList(new CatalogCache.Row("bad/id","bad",0)));throw new AssertionError("invalid id accepted");}catch(IOException expected){checks++;}
            check(CatalogCache.read(dir,"Rutor",false,now+2).rows.get(0).id.equals("3"),"failed write preserves old snapshot");
            CatalogCache.write(dir,"Internet Archive",false,now,Collections.singletonList(new CatalogCache.Row("open-film_1","Open film",-1)));
            check(CatalogCache.read(dir,"Internet Archive",false,now)!=null,"archive identity");
            List<CatalogCache.Row> many=new ArrayList<>();for(int i=0;i<200;i++)many.add(new CatalogCache.Row(Integer.toString(i+1),"Title "+i,1));
            CatalogCache.write(dir,"RuTracker",true,now,many);
            check(CatalogCache.read(dir,"RuTracker",true,now).rows.size()==CatalogCache.MAX_ROWS,"row cap");
            CatalogCache.write(dir,"RuTracker",false,now,Collections.emptyList());
            check(CatalogCache.read(dir,"RuTracker",false,now).rows.isEmpty(),"verified empty snapshot");
            CatalogCache.write(dir,"Rutor",true,now,Arrays.asList(new CatalogCache.Row("1","A",1),new CatalogCache.Row("1","B",2)));
            check(CatalogCache.read(dir,"Rutor",true,now).rows.size()==1,"duplicate ids");
            Thread.currentThread().interrupt();
            try{CatalogCache.write(dir,"Rutor",true,now+1,rows);throw new AssertionError("cancelled write accepted");}catch(InterruptedIOException expected){checks++;}finally{Thread.interrupted();}
            check(CatalogCache.read(dir,"Rutor",true,now+1).rows.get(0).title.equals("A"),"cancel preserves cache");
            for(File f:Objects.requireNonNull(dir.listFiles()))Files.write(f.toPath(),new byte[]{1,2,3});
            check(CatalogCache.read(dir,"Rutor",false,now)==null,"corrupt snapshot");
            check(CatalogCache.read(dir,"../../evil",false,now)==null,"invalid source");
            System.out.println("CatalogCacheTest "+checks+"/"+checks+" PASS");
        }finally{for(File f:Objects.requireNonNull(dir.listFiles()))Files.deleteIfExists(f.toPath());Files.deleteIfExists(dir.toPath());}
    }
}
