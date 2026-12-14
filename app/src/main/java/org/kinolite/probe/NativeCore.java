package org.kinolite.probe;

/** Bounded catalogue snapshots and explicit user-provided IPTV selection. */
final class NativeCore {
    static final int CHANNELS = 0, SERIES = 1, EPISODES = 2, GUIDE = 3;
    private static final boolean READY = load();
    private NativeCore() {}
    private static boolean load() {
        try {
            System.loadLibrary("kinolite_core");
            return abiVersion() == 7;
        } catch (LinkageError | SecurityException error) { return false; }
    }
    static boolean ready(){return READY;}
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
    static String validatePlaylist(byte[] bytes) {
        if(!READY||bytes==null) return "native_error";
        try { String result=validateM3u(bytes); return result==null?"native_error":result; }
        catch(LinkageError|RuntimeException e) { return "native_error"; }
    }
    static boolean clearPlaylist() {
        if(!READY) return false;
        try { return clearM3u()==1; } catch(LinkageError|RuntimeException e) { return false; }
    }
    static String adjacent(String id,boolean forward) {
        if(!READY||id==null) return null;
        try { return adjacentIptv(id,forward?1:0); }
        catch(LinkageError|RuntimeException e) { return null; }
    }
    static String guideId(String id) {
        if(!READY||id==null) return null;
        try { return tvgId(id); } catch(LinkageError|RuntimeException e) { return null; }
    }
    private static native String tvgId(String id);
    private static native String validateM3u(byte[] bytes);
    private static native int clearM3u();
    private static native String adjacentIptv(String id,int forward);
    private static native String importM3u(byte[] bytes);
    private static native String resolveIptv(String id);
    private static native int abiVersion();
    private static native String catalogJson(int section, String arg, String cursor);
}
