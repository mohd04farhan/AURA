package com.aura.touchless;

/** Gates for opt-in inputs. None can dispatch outside the existing motion and window checks. */
final class IntentGate {
    static final class Expression {
        private int side;
        private long neutral=-1, start, strong;
        private boolean armed;
        float progress;
        void reset() { progress=0; side=0; neutral=-1; armed=false; }
        int sample(long now,float smile,float brow) {
            progress=0;
            if(smile<.30f && brow<.30f) {
                int result=armed && side!=0 && strong-start>=680 && now-strong<=240 && now-start>=750 && now-start<=2100 ? side : 0;
                if(neutral<0) neutral=now;
                if(side!=0) armed=false;
                side=0;
                if(now-neutral>=450) armed=true;
                return result;
            }
            neutral=-1;
            if(!armed) return 0;
            int next=smile>.72 && brow<.45 ? 1 : brow>.72 && smile<.45 ? 2 : 0;
            if(side==0 && next!=0) { side=next; start=now; }
            if(side!=0) {
                if(next==side) strong=now;
                if(now-strong>240 || next!=0 && next!=side || now-start>2100 || smile>.55 && brow>.55) reset();
                else progress=Math.min(1,(now-start)/750f);
            }
            return 0;
        }
        boolean holding() { return side!=0; }
    }

    /** A push toward the camera increases apparent palm size. Lock aim at its start. */
    static final class Plane {
        private long since=-1,push=-1;
        private float size, x,y;
        private boolean ready,pressed;
        void reset() { since=push=-1; ready=pressed=false; }
        boolean locked() { return push>=0 || pressed; }
        boolean ready() { return ready; }
        boolean sample(long now,Signals.Hand h) {
            if(h==null || h.pose!=Signals.Pose.POINT || h.gap<.48 || h.scale<.10) {
                reset(); return false;
            }
            if(since<0 || Math.hypot(h.x-x,h.y-y)>.085) {
                reset(); since=now; size=h.scale; x=h.x; y=h.y;
                return false;
            }
            float ratio=h.scale/size;
            if(pressed) { if(ratio<1.08f) reset(); return false; }
            if(!ready) {
                if(Math.abs(ratio-1)>.08) reset();
                else if(now-since>=400) ready=true;
                return false;
            }
            if(ratio<.89 || ratio>1.60) { reset(); return false; }
            if(ratio<1.11f) { push=-1; return false; }
            if(push<0) push=now;
            if(now-push>750) { reset(); return false; }
            if(ratio>=1.24f && now-push>=70) { pressed=true; return true; }
            return false;
        }
    }

    static final class VoiceAim {
        private long start=-1,last=-1;
        private float x,y;
        void reset() { start=last=-1; }
        void sample(long now,float px,float py,boolean valid) {
            if(!valid) { reset(); return; }
            if(last<0 || now<=last || now-last>200 || Math.hypot(px-x,py-y)>.025) {
                start=now; x=px; y=py;
            }
            last=now;
        }
        Motion.Output tap(long now) {
            boolean ok=last>=0 && now>=last && now-last<=200 && last-start>=350;
            reset();
            return ok ? new Motion.Output(x,y,0,true,true,"Voice tap",Motion.Action.TAP) : null;
        }
    }
}
