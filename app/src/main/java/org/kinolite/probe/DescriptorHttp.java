package org.kinolite.probe;
import java.io.*;
import java.net.URI;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.HttpsURLConnection;

/** Explicit user-provided HTTPS descriptor; no auth, redirects, persistence or scraping. */
final class DescriptorHttp {
    private DescriptorHttp(){}
    static byte[] readResponse(int code,long length,InputStream input,long deadline)throws IOException{
        if(code!=200||length>PlaylistInput.MAX_BYTES)throw new IOException("descriptor response");
        byte[] bytes=PlaylistInput.read(input,PlaylistInput.MAX_BYTES,deadline);
        if(bytes.length==0||(length>=0&&bytes.length!=length)||TorrentIdentity.infoHash(bytes)==null)throw new IOException("descriptor format");
        return bytes;
    }
    static byte[] fetch(String address)throws IOException{
        URI uri=PlaylistInput.sourceUri(address);
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(20);
        HttpsURLConnection c=(HttpsURLConnection)uri.toURL().openConnection();
        try{
            c.setInstanceFollowRedirects(false);c.setConnectTimeout(5000);c.setReadTimeout(5000);c.setUseCaches(false);
            c.setRequestProperty("Accept","application/x-bittorrent,application/octet-stream");c.setRequestProperty("Accept-Encoding","identity");
            int code=c.getResponseCode();long length=c.getContentLengthLong();
            if(code!=200||length>PlaylistInput.MAX_BYTES)throw new IOException("descriptor response");
            try(InputStream in=c.getInputStream()){return readResponse(code,length,in,deadline);}
        }finally{c.disconnect();}
    }
}
