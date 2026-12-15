package org.kinolite.probe;
import java.util.*;
import java.util.regex.*;
/** Display hints from filenames, not verified video properties. */
final class ReleaseFacts {
    private static final Pattern HEIGHT=Pattern.compile("(?i)(?<![a-z0-9])(480|576|720|1080|2160)p(?![a-z0-9])");
    private static final Pattern DIM=Pattern.compile("(?i)(?<![a-z0-9])(?:[0-9]{3,4})[xх](480|576|720|1080|2160)(?![a-z0-9])");
    private static final Pattern UHD=Pattern.compile("(?i)(?<![a-z0-9])(?:4k|uhd)(?![a-z0-9])");
    private ReleaseFacts(){}
    static int height(String raw){
        if(raw==null)return 0;Set<Integer> hints=new HashSet<>();
        for(Pattern p:Arrays.asList(HEIGHT,DIM)){Matcher m=p.matcher(raw);while(m.find())hints.add(Integer.parseInt(m.group(1)));}
        if(UHD.matcher(raw).find())hints.add(2160);
        return hints.size()==1?hints.iterator().next():0;
    }
    static boolean matches(String raw,int wanted){return wanted==0||height(raw)==wanted;}
    static String label(String raw){int h=height(raw);return h==0?"":h+"p";}
}
