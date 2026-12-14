package org.kinolite.probe;

/** Standalone Java tests, no Android SDK or CI needed. */
public final class PlaybackOrderTest {
    private static int checks;
    private static void eq(long actual,long expected) {
        checks++;
        if(actual!=expected) throw new AssertionError("Expected "+expected+", got "+actual);
    }
    public static void main(String[] args) {
        eq(PlaybackOrder.channel(2,3,true),0);
        eq(PlaybackOrder.channel(0,3,false),2);
        eq(PlaybackOrder.channel(0,0,true),-1);
        eq(PlaybackOrder.channel(-1,3,true),-1);
        eq(PlaybackOrder.channel(0,1,false),0);
        eq(PlaybackOrder.nextEpisode(0,3),1);
        eq(PlaybackOrder.nextEpisode(2,3),-1);
        eq(PlaybackOrder.nextEpisode(-1,3),-1);
        eq(PlaybackOrder.retryDelay(0),1000);
        eq(PlaybackOrder.retryDelay(1),2000);
        eq(PlaybackOrder.retryDelay(2),-1);
        eq(PlaybackOrder.resumePosition(42000,100000,false,false),42000);
        eq(PlaybackOrder.resumePosition(42000,100000,false,true),0);
        eq(PlaybackOrder.resumePosition(100000,100000,false,false),0);
        eq(PlaybackOrder.resumePosition(42000,100000,true,false),0);
        eq(PlaybackOrder.resumePosition(-1,100000,false,false),0);
        System.out.println("PlaybackOrder: "+checks+" checks PASS");
    }
}
