package org.kinolite.probe;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.net.URI;
import java.net.URISyntaxException;

/** Host-testable limits and source address policy. No network here. */
final class PlaylistInput {
    static final int MAX_BYTES=1024*1024;
    private PlaylistInput() {}
    static final class TooLarge extends IOException {
        TooLarge() { super("playlist_size"); }
    }
    static URI sourceUri(String raw) {
        if(raw==null || raw.length()>4096 || !raw.startsWith("https://")
            || raw.indexOf('\\')>=0 || raw.indexOf('|')>=0
            || raw.chars().anyMatch(c->Character.isWhitespace(c)||Character.isISOControl(c))) {
            throw new IllegalArgumentException("source_url");
        }
        try {
            URI uri=new URI(raw);
            if(!"https".equals(uri.getScheme()) || uri.getHost()==null
                || uri.getRawUserInfo()!=null || uri.getRawFragment()!=null
                || uri.getPort()==0 || uri.getPort()>65535) throw new IllegalArgumentException("source_url");
            return uri;
        } catch(URISyntaxException e) { throw new IllegalArgumentException("source_url"); }
    }
    static byte[] read(InputStream input,int limit,long deadlineNanos) throws IOException {
        if(input==null) throw new IOException("missing_input");
        ByteArrayOutputStream out=new ByteArrayOutputStream(Math.min(limit,8192));
        byte[] buffer=new byte[8192];
        for(;;) {
            if(Thread.currentThread().isInterrupted() || (deadlineNanos!=0 && System.nanoTime()-deadlineNanos>=0))
                throw new InterruptedIOException("cancelled_or_timed_out");
            int count=input.read(buffer);
            if(count==-1) break;
            if(count==0) throw new IOException("empty_read");
            if(count>limit-out.size()) throw new TooLarge();
            out.write(buffer,0,count);
        }
        return out.toByteArray();
    }
}
