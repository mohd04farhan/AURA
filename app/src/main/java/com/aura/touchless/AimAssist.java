package com.aura.touchless;

/** Fresh, intentional movement is required before a hold can act. */
final class AimAssist {
    private float x,y;
    private long since=-1, last=-1;
    private boolean armed;
    private int edge;
    float progress;

    void reset() {
        armed=false;
        since=last=-1;
        progress=0;
        edge=0;
    }

    boolean scrolling() { return edge!=0; }
    Motion.Action sample(long time,float px,float py,boolean dwell,boolean reading) {
        return sample(time,px,py,dwell,reading,false);
    }
    Motion.Action sample(long time,float px,float py,boolean dwell,boolean reading,boolean gaze) {
        progress=0;
        if (last<0 || time<=last || time-last>250) {
            reset(); x=px; y=py; since=last=time;
            return Motion.Action.NONE;
        }
        last=time;
        double delta=Math.hypot(px-x,py-y);
        if (!armed && delta>.065) { armed=true; x=px; y=py; since=time; }
        if (!armed) return Motion.Action.NONE;
        // Side margins leave the top-center island and ordinary buttons reachable.
        int band=reading && px>.20f && px<.80f ? (py>.86f ? 1 : py<.14f ? -1 : 0) : 0;
        if(gaze && reading && px>.20f && px<.80f) {
            // Wider bands and separate entry/exit levels tolerate small gaze drift.
            band=py>(edge==1 ? .73 : .81) ? 1 : py<(edge==-1 ? .27 : .19) ? -1 : 0;
        }
        if (edge!=band || (delta>.028 && !(gaze && band!=0))) { edge=band; x=px; y=py; since=time; }
        if (band==0 && !dwell) return Motion.Action.NONE;
        long hold=band==0 ? 1250 : 1550;
        progress=Math.min(1f,(time-since)/(float)hold);
        if (time-since<hold) return Motion.Action.NONE;
        since=time; progress=0;
        if (band!=0) return band>0 ? Motion.Action.DOWN : Motion.Action.UP;
        armed=false;
        return Motion.Action.TAP;
    }
}
