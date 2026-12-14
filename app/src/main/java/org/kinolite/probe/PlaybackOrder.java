package org.kinolite.probe;

/** Pure playback navigation and bounded retry policy. No provider requests or preloading. */
final class PlaybackOrder {
    static final int MAX_RETRIES = 2;
    private PlaybackOrder() {}
    static int channel(int current, int count, boolean forward) {
        if(count<=0 || current<0 || current>=count) return -1;
        return forward ? (current+1)%count : (current+count-1)%count;
    }
    static int nextEpisode(int current, int count) {
        return current>=0 && current<count-1 ? current+1 : -1;
    }
    static long retryDelay(int retriesUsed) {
        return retriesUsed>=0 && retriesUsed<MAX_RETRIES ? 1000L*(1L<<retriesUsed) : -1;
    }
    static long resumePosition(long position, long duration, boolean ended, boolean live) {
        if(live || ended || position<=0 || (duration>0 && position>=duration)) return 0;
        return position;
    }
}
