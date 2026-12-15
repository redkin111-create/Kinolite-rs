package org.kinolite.probe;

import java.io.IOException;
import java.io.InterruptedIOException;

/** JNI calls use opaque session ids. Only read() may block on a Media3 loader thread. */
final class TorrentNative {
    private TorrentNative(){}
    static long begin(byte[] descriptor,String cacheRoot){
        return NativeCore.ready()?start(descriptor,cacheRoot):0;
    }
    static long beginMagnet(MagnetInput input,String cacheRoot){
        return NativeCore.ready()&&input!=null?startMagnet(input.uri(),cacheRoot):0;
    }
    static TorrentReadWindow.Reader reader(long id,long size){
        if(id<=0||size<=0)throw new IllegalArgumentException("session");
        return new TorrentReadWindow.Reader(){
            public long size(){return size;}
            public int readAt(long at,byte[] buffer,int offset,int length)throws IOException{
                if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("cancelled");
                byte[] result=read(id,at,length);
                if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("cancelled");
                if(result==null)throw new IOException("Нет данных от торрент-пиров или сеанс остановлен");
                if(result.length==0)return -1;
                if(result.length>length)throw new IOException("invalid native read");
                System.arraycopy(result,0,buffer,offset,result.length);return result.length;
            }
        };
    }
    private static native long start(byte[] descriptor,String cacheRoot);
    private static native long startMagnet(String uri,String cacheRoot);
    static native String status(long id);
    static native int select(long id,int index);
    private static native byte[] read(long id,long position,int length);
    static native void stop(long id);
}
