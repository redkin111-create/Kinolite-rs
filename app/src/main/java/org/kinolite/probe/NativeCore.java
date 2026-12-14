package org.kinolite.probe;

/** Bounded catalogue snapshots and explicit user-provided IPTV selection. */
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
    static String importPlaylist(byte[] bytes) {
        if (!READY || bytes == null) return "native_error";
        try { String result=importM3u(bytes); return result==null?"native_error":result; }
        catch (LinkageError | RuntimeException error) { return "native_error"; }
    }
    static String stream(String id) {
        if (!READY || id==null) return null;
        try { return resolveIptv(id); }
        catch (LinkageError | RuntimeException error) { return null; }
    }
    private static native String importM3u(byte[] bytes);
    private static native String resolveIptv(String id);
    private static native int abiVersion();
    private static native String catalogJson(int section, String arg, String cursor);
}
