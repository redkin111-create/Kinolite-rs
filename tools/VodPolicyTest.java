package org.kinolite.probe;
public final class VodPolicyTest {
 private static int n;
 private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);n++;}
 public static void main(String[] args){
  check(VodPolicy.quality(480)==480&&VodPolicy.quality(720)==720&&VodPolicy.quality(1080)==1080&&VodPolicy.quality(2160)==2160,"valid caps");
  check(VodPolicy.quality(0)==0&&VodPolicy.quality(-1)==720&&VodPolicy.quality(999)==720,"auto and invalid default");
  check(VodPolicy.width(480)==854&&VodPolicy.width(720)==1280&&VodPolicy.width(1080)==1920&&VodPolicy.width(2160)==3840,"widths");
  check(VodPolicy.width(0)==Integer.MAX_VALUE&&VodPolicy.height(0)==Integer.MAX_VALUE,"unlimited");
  check(VodPolicy.width(-1)==1280&&VodPolicy.height(-1)==720,"invalid width and height");
  check(VodPolicy.seek(42000,100000,10000)==52000,"valid position");
  check(VodPolicy.seek(95000,100000,10000)==100000&&VodPolicy.seek(100001,100000,10000)==100000,"end clamp");
  check(VodPolicy.seek(1000,100000,-10000)==0&&VodPolicy.seek(-1,100000,-10000)==0,"invalid position");
  check(VodPolicy.seek(42000,-1,10000)==52000,"unknown duration");
  System.out.println("VodPolicyTest "+n+"/"+n+" PASS");
 }
}
