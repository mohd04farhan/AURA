package com.aura.touchless;

import java.util.Arrays;

/** Independent axes learned from comfortable hand positions, per display rotation. */
final class Reach {
    static final Reach DEFAULT=new Reach(.13f,.12f,.87f,.88f);
    static final float[][] TARGETS={{.1f,.16f},{.9f,.84f}};
    final float left,top,right,bottom;
    Reach(float l,float t,float r,float b) { left=l; top=t; right=r; bottom=b; }
    float x(float px) { return (px-left)/(right-left); }
    float y(float py) { return (py-top)/(bottom-top); }
    boolean valid() {
        return left>=0 && top>=0 && right<=1 && bottom<=1 && right-left>=.30f && bottom-top>=.30f;
    }
    String encode() { return left+","+top+","+right+","+bottom; }
    static Reach decode(String s) {
        if(s==null) return DEFAULT;
        String[] p=s.split(",");
        if(p.length!=4) return DEFAULT;
        try {
            Reach r=new Reach(Float.parseFloat(p[0]),Float.parseFloat(p[1]),Float.parseFloat(p[2]),Float.parseFloat(p[3]));
            return r.valid() ? r : DEFAULT;
        } catch(NumberFormatException e) { return DEFAULT; }
    }
    static final class Trainer {
        static final int N=12;
        private final float[] x=new float[N],y=new float[N];
        private float l,t;
        private long start=-1,last=-1;
        int step,count;
        boolean add(Signals.Hand h,long now) {
            if(step==2) return true;
            if(h==null || h.pose!=Signals.Pose.POINT || h.gap<.48f ||
                    (step==0 ? h.x>.40 || h.y>.40 : h.x<.60 || h.y<.60)) {
                start=-1; count=0; return false;
            }
            if(start<0 || now-last>260) { start=now; count=0; }
            if(count>0 && now-last<55) return false;
            last=now;
            if(now-start<500) return false;
            x[count]=h.x; y[count]=h.y;
            if(++count<N) return false;
            Arrays.sort(x); Arrays.sort(y);
            count=0; start=-1;
            if(x[N-2]-x[1]>.055f || y[N-2]-y[1]>.055f) return false;
            if(step==0) { l=x[N/2]; t=y[N/2]; }
            return ++step==2;
        }
        Reach result() {
            if(step!=2) return null;
            Reach r=new Reach(l,t,x[N/2],y[N/2]);
            return r.valid() ? r : null;
        }
    }
}
