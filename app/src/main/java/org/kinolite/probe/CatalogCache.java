package org.kinolite.probe;
import java.io.*;
import java.nio.file.*;
import java.util.*;
/** Disposable metadata only: no credentials, descriptors, artwork or video. */
final class CatalogCache {
    static final long FRESH_MS=15*60*1000L, MAX_AGE_MS=7*24*60*60*1000L;
    static final int MAX_ROWS=150;
    private static final int MAGIC=0x4b4c4331, MAX_BYTES=384*1024;
    static final class Row {
        final String id,title; final int seeds;
        Row(String id,String title,int seeds){this.id=id;this.title=title;this.seeds=seeds;}
    }
    static final class Snapshot {
        final long savedAt; final List<Row> rows;
        Snapshot(long savedAt,List<Row> rows){this.savedAt=savedAt;this.rows=Collections.unmodifiableList(new ArrayList<>(rows));}
        boolean fresh(long now){return now>=savedAt&&now-savedAt<FRESH_MS;}
    }
    static boolean usable(long saved,long now){return saved>0&&saved<=now&&now-saved<MAX_AGE_MS;}
    private static File file(File dir,String source,boolean series)throws IOException{
        String key;
        switch(source){case "Rutor":key="rutor";break;case "RuTracker":key="rutracker";break;case "Internet Archive":key="archive";break;default:throw new IOException("source");}
        return new File(dir,key+(series?"-series":"-films")+".bin");
    }
    private static void validate(String source,Row row)throws IOException{
        String pattern="Internet Archive".equals(source)?"[A-Za-z0-9][A-Za-z0-9._-]{0,127}":"[0-9]{1,12}";
        if(row==null||row.id==null||!row.id.matches(pattern)||row.title==null||row.title.trim().isEmpty()||row.title.length()>512||row.seeds< -1)throw new IOException("invalid row");
    }
    static synchronized Snapshot read(File dir,String source,boolean series,long now){
        try{
            File target=file(dir,source,series);if(!target.isFile()||target.length()>MAX_BYTES)return null;
            try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(target)))){
                if(in.readInt()!=MAGIC)return null;
                long saved=in.readLong();if(!usable(saved,now))return null;
                int count=in.readInt();if(count<0||count>MAX_ROWS)return null;
                List<Row> rows=new ArrayList<>();Set<String> ids=new HashSet<>();
                for(int i=0;i<count;i++){
                    Row row=new Row(in.readUTF(),in.readUTF(),in.readInt());validate(source,row);
                    if(!ids.add(row.id))return null;rows.add(row);
                }
                return in.read()==-1?new Snapshot(saved,rows):null;
            }
        }catch(IOException|RuntimeException e){return null;}
    }
    static synchronized void write(File dir,String source,boolean series,long now,List<Row> rows)throws IOException{
        File target=file(dir,source,series);if(now<=0)throw new IOException("time");
        if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("cache directory");
        List<Row> unique=new ArrayList<>();Set<String> ids=new HashSet<>();
        for(Row row:rows){if(unique.size()>=MAX_ROWS)break;validate(source,row);if(ids.add(row.id))unique.add(row);}
        if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
        File temp=new File(dir,target.getName()+".tmp");
        try{
            try(FileOutputStream stream=new FileOutputStream(temp);DataOutputStream out=new DataOutputStream(new BufferedOutputStream(stream))){
                out.writeInt(MAGIC);out.writeLong(now);out.writeInt(unique.size());
                for(Row row:unique){out.writeUTF(row.id);out.writeUTF(row.title);out.writeInt(row.seeds);}
                out.flush();stream.getFD().sync();
            }
            if(temp.length()>MAX_BYTES)throw new IOException("cache size");
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
            Files.move(temp.toPath(),target.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        }finally{Files.deleteIfExists(temp.toPath());}
    }
}
