package org.kinolite.probe;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;

/** Host-testable time conversion and bounded now/next selection. */
final class XmltvWindow {
    private static final DateTimeFormatter TIME=DateTimeFormatter.ofPattern("uuuuMMddHHmmss")
        .withResolverStyle(ResolverStyle.STRICT);
    static long epoch(String value) {
        if(value==null) throw new IllegalArgumentException("time");
        String s=value.trim();
        if(!s.matches("[0-9]{14}( (Z|[+-][0-9]{4}))?")) throw new IllegalArgumentException("time");
        ZoneOffset offset=s.length()==14?ZoneOffset.UTC:ZoneOffset.of(s.substring(15));
        return LocalDateTime.parse(s.substring(0,14),TIME).toEpochSecond(offset);
    }
    static final class Programme {
        final String title; final long start,end;
        Programme(String title,long start,long end) {this.title=title;this.start=start;this.end=end;}
    }
    final long now;
    Programme current,next;
    private boolean conflict;
    XmltvWindow(long now) {this.now=now;}
    void add(String title,long start,long end) {
        if(title==null||title.trim().isEmpty()||title.length()>1024||start<0||end<=start||end<=now) return;
        Programme p=new Programme(title.trim(),start,end);
        if(start<=now) {
            if(current!=null && !same(current,p)) conflict=true;
            else current=p;
        } else if(next==null||start<next.start) next=p;
        else if(start==next.start&&!same(next,p)) conflict=true;
    }
    private static boolean same(Programme a,Programme b) {
        return a.start==b.start&&a.end==b.end&&a.title.equals(b.title);
    }
    boolean valid() {return !conflict&&(current==null||next==null||current.end<=next.start);}
}
