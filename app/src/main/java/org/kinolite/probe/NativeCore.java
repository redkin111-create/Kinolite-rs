package org.kinolite.probe;

/** Minimal JNI health and provider-status bridge. No Java fallback claims access. */
final class NativeCore {
    static final int CHANNELS = 0;
    static final int SERIES = 1;
    static final int NOT_CONFIGURED = 1;
    static final int UNAVAILABLE = 2;
    static final int INVALID_SECTION = 3;
    static final int NATIVE_ERROR = -1;
    private static final boolean READY = load();

    private NativeCore() {}

    private static boolean load() {
        try {
            System.loadLibrary("kinolite_core");
            return abiVersion() == 1;
        } catch (LinkageError | SecurityException error) {
            return false;
        }
    }

    static boolean ready() { return READY; }

    static int status(int section) {
        if (!READY) return NATIVE_ERROR;
        try {
            return sectionStatus(section);
        } catch (LinkageError error) {
            return NATIVE_ERROR;
        }
    }

    private static native int abiVersion();
    private static native int sectionStatus(int section);
}
