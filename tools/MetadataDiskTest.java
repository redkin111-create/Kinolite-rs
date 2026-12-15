package org.kinolite.probe;
import java.io.*;
import java.nio.file.*;
import java.util.*;
public final class MetadataDiskTest {
    private static int n;
    private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);n++;}
    public static void main(String[] args)throws Exception{
        File dir=Files.createTempDirectory("kinolite-meta").toFile();long now=1800000000000L;
        MetadataDisk.Entry e=new MetadataDisk.Entry(12,"https://image.tmdb.org/t/p/w342/example.jpg","Описание",Set.of(1,2));
        try{
            MetadataDisk.write(dir,"m:film:2020",e,now);MetadataDisk.Entry r=MetadataDisk.read(dir,"m:film:2020",now);
            check(r!=null&&r.id==12&&r.overview.equals("Описание")&&r.genres.equals(Set.of(1,2)),"roundtrip");
            check(MetadataDisk.read(dir,"m:film:2021",now)==null,"year isolation");
            check(MetadataDisk.read(dir,"m:film:2020",now+MetadataDisk.AGE-1)!=null&&MetadataDisk.read(dir,"m:film:2020",now+MetadataDisk.AGE)==null,"expiry boundary");
            check(MetadataDisk.read(dir,"m:film:2020",now-1)==null,"future timestamp");
            try{MetadataDisk.write(dir,"m:film:2020",new MetadataDisk.Entry(12,"https://evil.invalid/poster.jpg","",Set.of()),now+1);throw new AssertionError("foreign poster");}catch(IOException expected){n++;}
            check(MetadataDisk.read(dir,"m:film:2020",now+1)!=null,"invalid write preserves previous");
            Thread.currentThread().interrupt();try{MetadataDisk.write(dir,"m:film:2020",e,now+1);throw new AssertionError("cancelled");}catch(IOException expected){n++;}finally{Thread.interrupted();}
            MetadataDisk.write(dir,"m:film:2020",new MetadataDisk.Entry(13,"","New",Set.of()),now+2);
            check(MetadataDisk.read(dir,"m:film:2020",now+2).id==13,"replace");
            for(int i=0;i<MetadataDisk.LIMIT+5;i++)MetadataDisk.write(dir,"work:"+i,e,now+10+i);
            check(Objects.requireNonNull(dir.list()).length==MetadataDisk.LIMIT,"bounded directory");
            check(MetadataDisk.read(dir,"work:0",now+1000)==null&&MetadataDisk.read(dir,"work:164",now+1000)!=null,"evict oldest");
            for(File f:Objects.requireNonNull(dir.listFiles()))Files.write(f.toPath(),new byte[]{1,2,3});
            check(MetadataDisk.read(dir,"work:164",now+1000)==null,"corrupt file");
            MetadataDisk.clear(dir);check(Objects.requireNonNull(dir.list()).length==0,"clear");
            System.out.println("MetadataDiskTest "+n+"/"+n+" PASS");
        }finally{MetadataDisk.clear(dir);Files.deleteIfExists(dir.toPath());}
    }
}
