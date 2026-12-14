package org.kinolite.probe;

import java.io.EOFException;
import java.io.IOException;
import java.io.InterruptedIOException;

/** One Media3 load range; backend must implement bounded, interruptible positional reads. */
final class TorrentReadWindow {
    static final int MAX_CHUNK=64*1024;
    interface Reader {
        long size();
        int readAt(long position,byte[] buffer,int offset,int length) throws IOException;
    }
    private final Reader reader;
    private long position,remaining;
    private boolean open;
    TorrentReadWindow(Reader reader) {this.reader=reader;}
    long open(long start,long length)throws IOException {
        if(open) throw new IOException("already_open");
        long size=reader.size();
        if(size<=0||start<0||start>size||length<-1) throw new IOException("invalid_range");
        position=start;remaining=length==-1?size-start:Math.min(length,size-start);open=true;
        return length==-1?remaining:length;
    }
    int read(byte[] b,int off,int len)throws IOException {
        if(!open) throw new IOException("not_open");
        if(b==null||off<0||len<0||off>b.length-len) throw new IndexOutOfBoundsException();
        if(len==0) return 0;
        if(Thread.currentThread().isInterrupted()) throw new InterruptedIOException("cancelled");
        if(remaining==0) return -1;
        int n=(int)Math.min(Math.min((long)len,remaining),MAX_CHUNK);
        int got=reader.readAt(position,b,off,n);
        if(got<=0||got>n) throw new EOFException("incomplete_torrent_read");
        position+=got;remaining-=got;return got;
    }
    void close() {open=false;position=0;remaining=0;}
}
