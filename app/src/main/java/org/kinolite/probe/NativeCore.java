package org.kinolite.probe;

/** JNI catalogue snapshots and explicit user playlist import; provider authorization is not connected. */
final class NativeCore {
    static final int CHANNELS = 0, SERIES = 1, EPISODES = 2, GUIDE = 3;
    private static final boolean READY = load();
    private NativeCore() {}
    private static boolean load() {
        try {
            System.loadLibrary("kinolite_core");
            return abiVersion() == 4;
        } catch (LinkageError | SecurityException error) { return false; }
    }
    static String catalog(int section, String arg, String cursor) {
        if (!READY) return null;
        try { return catalogJson(section, arg, cursor); }
        catch (LinkageError | RuntimeException error) { return null; }
    }
    static String parsePlaylist(String raw) {
        if(!READY || raw==null || raw.length()>1048576) return null;
        try {return parsePlaylistJson(raw);} catch(LinkageError|RuntimeException e){return null;}
    }
    private static native String parsePlaylistJson(String raw);
    private static native int abiVersion();
    private static native String catalogJson(int section, String arg, String cursor);
}
