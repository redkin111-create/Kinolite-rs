package org.kinolite.probe;
import java.util.*;
public final class ReleaseFactsTest {
    private static int n;
    private static void check(boolean ok,String label){if(!ok)throw new AssertionError(label);n++;}
    public static void main(String[] args){
        check(ReleaseFacts.height("Title (2020) WEB-DL 1080p")==1080,"1080");
        check(ReleaseFacts.height("Title 720p")==720,"720");
        check(ReleaseFacts.height("Title 2160p HDR")==2160,"2160");
        check(ReleaseFacts.height("Title 4K UHD")==2160,"4K");
        check(ReleaseFacts.height("Title (2020) 1920x1080")==1080,"dimensions");
        check(ReleaseFacts.height("Title (2020) S01E03")==0,"no false year or episode");
        check(ReleaseFacts.height("Title 1080p / 720p")==0,"ambiguous quality");
        check(ReleaseFacts.height("Title 1080progressive")==0,"token boundary");
        check(ReleaseFacts.height("Title 480p")==480,"480");
        check(ReleaseFacts.matches("Title 720p",720)&&!ReleaseFacts.matches("Title 1080p",720),"quality filter");
        check(ReleaseFacts.matches("Unknown",0)&&!ReleaseFacts.matches("Unknown",720),"unknown not false match");
        check(ReleaseFacts.label("Title 1080p").equals("1080p"),"display label");
        check(ReleaseFacts.label("Unknown").isEmpty(),"unknown label");
        System.out.println("ReleaseFactsTest "+n+"/"+n+" PASS");
    }
}
