package org.kinolite.probe;
/** Best-effort track cap and safe positional seek for non-live video. */
final class VodPolicy {
 private VodPolicy(){}
 static int quality(int q){return q==0||q==480||q==720||q==1080||q==2160?q:720;}
 static int width(int q){switch(quality(q)){case 0:return Integer.MAX_VALUE;case 480:return 854;case 1080:return 1920;case 2160:return 3840;default:return 1280;}}
 static int height(int q){q=quality(q);return q==0?Integer.MAX_VALUE:q;}
 static long seek(long current,long duration,long delta){long p=Math.max(0,current),target;try{target=Math.addExact(p,delta);}catch(ArithmeticException e){target=delta>0?Long.MAX_VALUE:0;}target=Math.max(0,target);return duration>0?Math.min(duration,target):target;}
}
