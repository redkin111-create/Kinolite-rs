package org.kinolite.probe;

/** JNI catalogue snapshots only; playback authorization is not connected. */
final class NativeCore {
    static final int CHANNELS = 0, SERIES = 1, EPISODES = 2;
    private static final boolean READY = load();
    private NativeCore() {}
    private static boolean load() {
        try {
            System.loadLibrary("kinolite_core");
            return abiVersion() == 2;
        } catch (LinkageError | SecurityException error) { return false; }
    }
    static String catalog(int section, String arg, String cursor) {
        if (!READY) return null;
        try { return catalogJson(section, arg, cursor); }
        catch (LinkageError | RuntimeException error) { return null; }
    }
    private static native int abiVersion();
    private static native String catalogJson(int section, String arg, String cursor);
}
