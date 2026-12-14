package org.kinolite.probe;

import android.net.Uri;
import androidx.media3.common.MediaItem;
import androidx.media3.datasource.BaseDataSource;
import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DataSpec;
import androidx.media3.exoplayer.source.ProgressiveMediaSource;
import java.io.IOException;

/** Experimental Media3 adapter. Not wired to playback until the Rust Reader is verified.
 * A factory is bound to one authorized active session and opaque URI, never an HTTP endpoint.
 * The owner must cancel the backend and stop the torrent after the player releases its loaders. */
@androidx.media3.common.util.UnstableApi
final class TorrentDataSource extends BaseDataSource {
    private final Uri expected;
    private final TorrentReadWindow window;
    private Uri opened;
    private TorrentDataSource(Uri expected,TorrentReadWindow.Reader reader) {
        super(true); this.expected=expected;window=new TorrentReadWindow(reader);
    }
    static ProgressiveMediaSource source(Uri sessionUri,TorrentReadWindow.Reader reader) {
        if(sessionUri==null||!"kinolite-torrent".equals(sessionUri.getScheme())||reader==null)
            throw new IllegalArgumentException("session");
        DataSource.Factory factory=()->new TorrentDataSource(sessionUri,reader);
        return new ProgressiveMediaSource.Factory(factory).createMediaSource(
            new MediaItem.Builder().setUri(sessionUri).build());
    }
    @Override public long open(DataSpec spec)throws IOException {
        if(opened!=null) throw new IOException("already_open");
        if(!expected.equals(spec.uri)||spec.httpMethod!=DataSpec.HTTP_METHOD_GET||spec.httpBody!=null)
            throw new IOException("invalid_session_request");
        transferInitializing(spec);
        long length=window.open(spec.position,spec.length);
        opened=expected;transferStarted(spec);return length;
    }
    @Override public int read(byte[] b,int offset,int length)throws IOException {
        int n=window.read(b,offset,length);if(n>0)bytesTransferred(n);return n;
    }
    @Override public Uri getUri(){return opened;}
    @Override public void close() {
        window.close();
        if(opened!=null){opened=null;transferEnded();}
    }
}
