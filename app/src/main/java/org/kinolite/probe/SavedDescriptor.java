package org.kinolite.probe;
import android.content.Context;
import java.io.*;
import java.security.GeneralSecurityException;

/** Explicit associations. No remote URL, background fetch or source credentials outside encrypted bytes. */
final class SavedDescriptor {
    private SavedDescriptor(){}
    private static File dir(Context c){return new File(c.getNoBackupFilesDir(),"saved-torrents");}
    static synchronized boolean exists(Context c,String slot){
        return SavedTorrentKey.valid(slot)&&SavedTorrentKey.slots(dir(c).list()).contains(slot);
    }
    static synchronized byte[] load(Context c,String slot)throws IOException,GeneralSecurityException{
        if(!SavedTorrentKey.valid(slot))throw new IOException("slot");
        PlaylistStore.Source source=PlaylistStore.torrent(c,slot).load();
        if(source==null||!source.remote.isEmpty()||TorrentIdentity.infoHash(source.bytes)==null)throw new IOException("descriptor");
        return source.bytes;
    }
    static synchronized void save(Context c,String slot,byte[] bytes)throws IOException,GeneralSecurityException{
        if(!SavedTorrentKey.valid(slot)||TorrentIdentity.infoHash(bytes)==null)throw new IOException("descriptor");
        File dir=dir(c);if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("directory");
        String[] names=dir.list();if(names==null||!SavedTorrentKey.canSave(SavedTorrentKey.slots(names),slot))throw new IOException("saved descriptor limit");
        if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("cancelled");
        PlaylistStore.torrent(c,slot).save(new PlaylistStore.Source("",bytes));
    }
    static synchronized void clear(Context c,String slot)throws IOException,GeneralSecurityException{
        if(!SavedTorrentKey.valid(slot))throw new IOException("slot");
        PlaylistStore.torrent(c,slot).clear();
    }
}
