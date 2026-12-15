package org.kinolite.probe;
import android.content.Context;
import java.io.*;
import java.security.GeneralSecurityException;

/** Explicit associations. No remote URL, background fetch or source credentials outside encrypted bytes. */
final class SavedDescriptor {
    private SavedDescriptor(){}
    private static File dir(Context c){return new File(c.getNoBackupFilesDir(),"saved-torrents");}
    static final class Full extends IOException {
        Full(){super("saved descriptor limit");}
    }
    // A non-blocking-in-process existence hint; actual encrypted read is rechecked on the worker.
    static boolean exists(Context c,String slot){
        return SavedTorrentKey.valid(slot)&&SavedTorrentKey.slots(dir(c).list()).contains(slot);
    }
    static synchronized byte[] load(Context c,String slot)throws IOException,GeneralSecurityException{
        if(!SavedTorrentKey.valid(slot))throw new IOException("slot");
        PlaylistStore.Source source=PlaylistStore.torrent(c,slot).load();
        if(source==null||!source.remote.isEmpty()||TorrentIdentity.infoHash(source.bytes)==null)throw new IOException("descriptor");
        return source.bytes;
    }
    static synchronized void save(Context c,String slot,byte[] bytes,String label)throws IOException,GeneralSecurityException{
        if(!SavedTorrentKey.valid(slot)||TorrentIdentity.infoHash(bytes)==null)throw new IOException("descriptor");
        File dir=dir(c);if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("directory");
        String[] names=dir.list();if(names==null)throw new IOException("directory");
        if(!SavedTorrentKey.canSave(SavedTorrentKey.slots(names),slot))throw new Full();
        if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("cancelled");
        PlaylistStore.torrent(c,slot).save(new PlaylistStore.Source("",bytes,SavedTorrentKey.label(label)));
    }
    static final class Item {
        final String slot,label;final boolean readable;
        Item(String slot,String label,boolean readable){this.slot=slot;this.label=label;this.readable=readable;}
    }
    static synchronized java.util.List<Item> list(Context c)throws IOException{
        java.util.List<Item> result=new java.util.ArrayList<>();
        File folder=dir(c);String[] names=folder.list();
        if(names==null&&folder.exists())throw new IOException("directory");
        java.util.List<String> slots=new java.util.ArrayList<>(SavedTorrentKey.slots(names));java.util.Collections.sort(slots);
        for(String slot:slots){
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("cancelled");
            try{
                PlaylistStore.Source source=PlaylistStore.torrent(c,slot).load();
                if(source==null||!source.remote.isEmpty()||TorrentIdentity.infoHash(source.bytes)==null)throw new IOException("descriptor");
                String label=source.label.isEmpty()?"Сохранённый файл · "+slot.substring(0,8):SavedTorrentKey.label(source.label);
                result.add(new Item(slot,label,true));
            }catch(IOException|GeneralSecurityException|RuntimeException e){result.add(new Item(slot,"Недоступный файл · "+slot.substring(0,8),false));}
        }
        result.sort(java.util.Comparator.comparing(i->i.label,String.CASE_INSENSITIVE_ORDER));
        return result;
    }
    static synchronized void clear(Context c,String slot)throws IOException,GeneralSecurityException{
        if(!SavedTorrentKey.valid(slot))throw new IOException("slot");
        PlaylistStore.torrent(c,slot).clear();
    }
}
