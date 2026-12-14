package org.kinolite.probe;

import java.io.*;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.HttpURLConnection;
import java.util.concurrent.TimeUnit;

final class SourcePolicy {
    static final int LIMIT=1048576;
    private SourcePolicy() {}
    static URI https(String raw)throws IOException {
        if(raw==null||raw.length()>4096||raw.isEmpty()||raw.indexOf('|')>=0)throw new IOException("invalid URL");
        try {
            URI u=new URI(raw);
            if(!"https".equals(u.getScheme())||u.getHost()==null||u.getUserInfo()!=null||u.getFragment()!=null||u.getPort()==0||u.getPort()>65535)throw new IOException("HTTPS required");
            return u;
        } catch(URISyntaxException e){throw new IOException("invalid URL");}
    }
    static byte[] read(InputStream in,long deadline)throws IOException {
        return read(in,deadline,LIMIT);
    }
    static byte[] read(InputStream in,long deadline,int limit)throws IOException {
        if(in==null)throw new IOException("missing source");
        try(InputStream source=in;ByteArrayOutputStream out=new ByteArrayOutputStream()) {
            byte[] buf=new byte[8192];
            while(true){
                if(Thread.currentThread().isInterrupted()||System.nanoTime()-deadline>=0)throw new IOException("cancelled or timeout");
                int count=source.read(buf);
                if(count<0)break;
                if(count>limit-out.size())throw new IOException("size limit");
                if(count==0)throw new IOException("empty read");
                out.write(buf,0,count);
            }
            return out.toByteArray();
        }
    }
    static long deadline(){return System.nanoTime()+TimeUnit.SECONDS.toNanos(25);}
    static byte[] fetch(String raw)throws IOException {
        return fetch(raw,LIMIT);
    }
    static byte[] fetch(String raw,int limit)throws IOException {
        HttpURLConnection conn=(HttpURLConnection)https(raw).toURL().openConnection();
        try {
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(8000);conn.setReadTimeout(8000);
            conn.setUseCaches(false);
            long deadline=deadline();
            if(conn.getResponseCode()!=200||conn.getContentLengthLong()>limit)throw new IOException("HTTP status or size");
            return read(conn.getInputStream(),deadline,limit);
        } finally {conn.disconnect();}
    }
}
