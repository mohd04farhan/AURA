package com.aura.touchless;

/** Time-based prediction for intentional hand sweeps only. No measured point means no output. */
final class FrameTuning {
    private float dx,dy;
    float x,y;
    void reset() { dx=dy=0; }
    void predict(float tx,float ty,float previousX,float previousY,long dt) {
        float vx=tx-previousX,vy=ty-previousY;
        double d=Math.hypot(vx,vy);
        float k=(float)Math.min(.38, .021/Math.max(.001,d));
        k=Math.min(k,14f/Math.max(1,dt));
        if(dt>95 || d<.012 || d>.14 || vx*dx+vy*dy<=0) k=0;
        dx=vx; dy=vy;
        x=Math.min(1,Math.max(0,tx+k*vx)); y=Math.min(1,Math.max(0,ty+k*vy));
    }
    static final class Absence {
        private long since=-1;
        private boolean seen;
        void reset() { since=-1; seen=false; }
        boolean pause(long now,boolean present) {
            if(present) { seen=true; since=-1; return false; }
            if(!seen) return false;
            if(since<0) since=now;
            return now-since>=15000;
        }
    }
    static float boost(int mean) { return Math.min(1.55f,Math.max(1f,1+(82-mean)/92f)); }
}
