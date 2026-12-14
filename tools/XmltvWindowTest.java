package org.kinolite.probe;

public final class XmltvWindowTest {
    private static int checks;
    private static void check(boolean yes) {if(!yes) throw new AssertionError("check "+checks);checks++;}
    public static void main(String[] args) {
        check(XmltvWindow.epoch("20261214210000 +0300")==XmltvWindow.epoch("20261214180000 Z"));
        check(XmltvWindow.epoch("20261214180000")==XmltvWindow.epoch("20261214180000 Z"));
        for(String s:new String[]{"20260230000000 +0000","20261214240000","20261214","20261214210000 MSK","20261214210000 +9999"}) {
            boolean invalid=false;try {XmltvWindow.epoch(s);}catch(RuntimeException e){invalid=true;}check(invalid);
        }
        XmltvWindow w=new XmltvWindow(20);
        w.add("future",40,50);w.add("current",20,30);w.add("old",10,20);w.add("next",30,40);
        check(w.valid());check(w.current.title.equals("current"));check(w.next.title.equals("next"));
        w.add("current",20,30);check(w.valid());
        w.add("overlap",15,25);check(!w.valid());
        XmltvWindow gap=new XmltvWindow(25);gap.add("next",30,40);check(gap.current==null&&gap.valid());
        XmltvWindow overlap=new XmltvWindow(25);overlap.add("a",20,40);overlap.add("b",30,50);check(!overlap.valid());
        System.out.println("XmltvWindow: "+checks+" checks PASS");
    }
}
