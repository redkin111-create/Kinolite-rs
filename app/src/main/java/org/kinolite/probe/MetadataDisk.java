package org.kinolite.probe;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
/** Bounded public metadata only, never an API token or video URL. */
final class MetadataDisk {
    static final int LIMIT=160,MAX_FILE=16384;
    static final long AGE=7L*24*60*60*1000;
    private static final int MAGIC=0x4b4d4431;
    static final class Entry {
        final int id;final String poster,overview;final Set<Integer> genres;
        Entry(int id,String poster,String overview,Set<Integer> genres){this.id=id;this.poster=poster;this.overview=overview;this.genres=Collections.unmodifiableSet(new HashSet<>(genres));}
    }
    private MetadataDisk(){}
    private static File file(File dir,String key){
        if(key==null||key.isEmpty()||key.length()>1024)throw new IllegalArgumentException("key");
        try{byte[] hash=MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8));StringBuilder name=new StringBuilder();for(byte b:hash){name.append(Character.forDigit((b&255)>>>4,16));name.append(Character.forDigit(b&15,16));}return new File(dir,name+".bin");}
        catch(NoSuchAlgorithmException e){throw new IllegalStateException(e);}
    }
    private static boolean valid(Entry e){return e!=null&&e.id>0&&e.poster!=null&&(e.poster.isEmpty()||e.poster.matches("https://image\\.tmdb\\.org/t/p/w342/[A-Za-z0-9_-]{1,120}\\.(jpg|png|webp)"))&&e.overview!=null&&e.overview.length()<=3000&&e.genres.size()<=20&&e.genres.stream().allMatch(g->g!=null&&g>0&&g<=100000);}
    static synchronized Entry read(File dir,String key,long now){
        try{File target=file(dir,key);if(!target.isFile()||target.length()>MAX_FILE)return null;
            try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(target)))){
                if(in.readInt()!=MAGIC||!key.equals(in.readUTF()))return null;long saved=in.readLong();if(saved<=0||saved>now||now-saved>=AGE)return null;
                int id=in.readInt();String poster=in.readUTF(),overview=in.readUTF();int count=in.readInt();if(count<0||count>20)return null;Set<Integer> genres=new HashSet<>();for(int i=0;i<count;i++)if(!genres.add(in.readInt()))return null;
                Entry e=new Entry(id,poster,overview,genres);return in.read()==-1&&valid(e)?e:null;
            }
        }catch(IOException|RuntimeException e){return null;}
    }
    static synchronized void write(File dir,String key,Entry e,long now)throws IOException{
        if(now<=0||!valid(e)||Thread.currentThread().isInterrupted())throw new IOException("metadata");File target=file(dir,key);
        if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("directory");File temp=new File(dir,"incoming.tmp");
        try{
            try(FileOutputStream stream=new FileOutputStream(temp);DataOutputStream out=new DataOutputStream(new BufferedOutputStream(stream))){out.writeInt(MAGIC);out.writeUTF(key);out.writeLong(now);out.writeInt(e.id);out.writeUTF(e.poster);out.writeUTF(e.overview);out.writeInt(e.genres.size());for(int g:new TreeSet<>(e.genres))out.writeInt(g);out.flush();stream.getFD().sync();}
            if(temp.length()>MAX_FILE||Thread.currentThread().isInterrupted())throw new IOException("metadata size or cancellation");
            // Evict old entries before adding a new one; keep the directory bounded even on failure.
            File[] files=dir.listFiles(f->f.getName().matches("[0-9a-f]{64}\\.bin")&&f.isFile());if(files==null)throw new IOException("directory");
            Arrays.sort(files,Comparator.comparingLong(File::lastModified).thenComparing(File::getName));int remaining=files.length+(target.isFile()?0:1);
            for(File f:files){if(remaining<=LIMIT)break;if(!f.equals(target)){if(!f.delete())throw new IOException("eviction");remaining--;}}
            Files.move(temp.toPath(),target.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            target.setLastModified(now);
        }finally{Files.deleteIfExists(temp.toPath());}
    }
    static synchronized void clear(File dir){File[] files=dir.listFiles(f->f.getName().matches("[0-9a-f]{64}\\.bin")||f.getName().equals("incoming.tmp"));if(files!=null)for(File f:files)if(f.isFile())f.delete();}
}
