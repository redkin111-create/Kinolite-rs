package org.kinolite.probe;

import java.io.IOException;
import java.io.InterruptedIOException;

public final class TorrentReadWindowTest {
    private static int checks;
    private static void check(boolean yes) {if(!yes)throw new AssertionError("check "+checks);checks++;}
    interface Action {void run()throws IOException;}
    private static void rejected(Action a)throws IOException {
        try {a.run();throw new AssertionError("expected rejection");}catch(IOException e){checks++;}
    }
    public static void main(String[] args)throws IOException {
        byte[] source=new byte[200000];for(int i=0;i<source.length;i++)source[i]=(byte)(i%251);
        TorrentReadWindow w=new TorrentReadWindow(new TorrentReadWindow.Reader(){
            public long size(){return source.length;}
            public int readAt(long p,byte[] b,int o,int l){System.arraycopy(source,(int)p,b,o,l);return l;}
        });
        byte[] b=new byte[100000];
        rejected(()->w.read(b,0,1));rejected(()->w.open(-1,-1));rejected(()->w.open(200001,-1));
        check(w.open(100,-1)==199900);rejected(()->w.open(0,-1));
        check(w.read(b,5,b.length-5)==65536);check(b[5]==source[100]&&b[65540]==source[65635]);
        w.close();check(w.open(199998,20)==20);check(w.read(b,0,10)==2);check(w.read(b,0,1)==-1);
        check(w.read(b,0,0)==0);w.close();check(w.open(200000,-1)==0);check(w.read(b,0,1)==-1);w.close();
        check(w.open(17,2)==2);Thread.currentThread().interrupt();
        try {w.read(b,0,1);throw new AssertionError();}catch(InterruptedIOException e){checks++;}finally{Thread.interrupted();}
        check(w.read(b,0,2)==2&&b[0]==source[17]);w.close();
        TorrentReadWindow bad=new TorrentReadWindow(new TorrentReadWindow.Reader(){
            public long size(){return 10;}public int readAt(long p,byte[] a,int o,int l){return 0;}
        });bad.open(0,-1);rejected(()->bad.read(b,0,1));bad.close();
        System.out.println("TorrentReadWindow: "+checks+" checks PASS");
    }
}
