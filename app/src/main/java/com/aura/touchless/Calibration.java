package com.aura.touchless;

import java.util.Arrays;

/** Four directional measurements plus two independent center measurements. */
final class Calibration {
    static final float[][] TARGETS = {{.5f,.5f},{.1f,.5f},{.9f,.5f},{.5f,.12f},{.5f,.88f},{.5f,.5f}};
    static final int SAMPLES=14;
    final float cx, cy, hx, hy, vx, vy, right, left;
    private final float det, west, north;

    private Calibration(float cx,float cy,float hx,float hy,float vx,float vy,float r,float l,
                        float west,float north) {
        this.cx=cx; this.cy=cy; this.hx=hx; this.hy=hy;
        this.vx=vx; this.vy=vy; right=r; left=l;
        this.west=west; this.north=north;
        det=hx*vy-hy*vx;
    }

    private boolean valid() {
        double h=Math.hypot(hx,hy), v=Math.hypot(vx,vy);
        return Float.isFinite(cx+cy+right+left+det) && Math.abs(cx)<.6 && Math.abs(cy)<.6
                && h>.022 && v>.018 && h<1 && v<1 && Math.abs(det)>.40*h*v
                && left>.1 && right>.1 && left<1 && right<1
                && west>.15 && west<.65 && north>.14 && north<.62;
    }

    private float u(float x,float y) { return ((x-cx)*vy-(y-cy)*vx)/det; }
    private float v(float x,float y) { return ((y-cy)*hx-(x-cx)*hy)/det; }
    float x(Signals.Eyes eyes) {
        float a=u(eyes.x,eyes.y);
        return .5f+a*.4f/(a<0 ? west : .8f-west);
    }
    float y(Signals.Eyes eyes) {
        float b=v(eyes.x,eyes.y);
        return .5f+b*.38f/(b<0 ? north : .76f-north);
    }

    String encode() {
        return cx+","+cy+","+hx+","+hy+","+vx+","+vy+","+right+","+left+","+west+","+north;
    }

    static Calibration decode(String saved) {
        if (saved==null) return null;
        String[] fields=saved.split(",");
        if (fields.length!=8 && fields.length!=10) return null;
        float[] a={0,0,0,0,0,0,0,0,.4f,.38f};
        try {
            for (int i=0;i<fields.length;i++) a[i]=Float.parseFloat(fields[i]);
        } catch (NumberFormatException bad) { return null; }
        Calibration c=new Calibration(a[0],a[1],a[2],a[3],a[4],a[5],a[6],a[7],a[8],a[9]);
        return c.valid() ? c : null;
    }

    static final class Fit {
        int step, count;
        private final float[][] samples=new float[4][SAMPLES];
        private final float[][] med=new float[TARGETS.length][4];
        private final float[] scatter=new float[TARGETS.length];
        private long since=-1, last=-1, lastSample=-1;
        String problem="Look at each dot without moving the phone.";

        boolean add(Signals.Eyes e,long now) {
            if (step==TARGETS.length) return true;
            if (last>=0 && now-last>550) { count=0; since=-1; }
            // Ignore a normal blink instead of throwing away a nearly complete target.
            if (e==null || !e.usable()) return false;
            last=now;
            if (since<0) since=now;
            if (now-since<800 || now-lastSample<42) return false;
            lastSample=now;
            samples[0][count]=e.x; samples[1][count]=e.y;
            samples[2][count]=e.right; samples[3][count]=e.left;
            if (++count<SAMPLES) return false;
            for (int i=0;i<4;i++) {
                Arrays.sort(samples[i]);
                med[step][i]=(samples[i][6]+samples[i][7])*.5f;
            }
            scatter[step]=(float)Math.hypot(samples[0][10]-samples[0][3],samples[1][10]-samples[1][3]);
            count=0; since=-1;
            return ++step==TARGETS.length;
        }

        Calibration result() {
            if (step!=TARGETS.length) return null;
            float[] a=med[0], l=med[1], r=med[2], t=med[3], b=med[4], z=med[5];
            Calibration base=new Calibration((a[0]+z[0])/2,(a[1]+z[1])/2,(r[0]-l[0])/.8f,
                    (r[1]-l[1])/.8f,(b[0]-t[0])/.76f,(b[1]-t[1])/.76f,
                    (a[2]+z[2])/2,(a[3]+z[3])/2,.4f,.38f);
            if (!base.valid()) {
                problem="Eye directions overlap. Move slightly closer in even light.";
                return null;
            }
            if (Math.hypot(base.u(z[0],z[1]),base.v(z[0],z[1]))>.135) {
                problem="Center moved. Support the phone and keep your head still.";
                return null;
            }
            double span=Math.min(Math.hypot(base.hx,base.hy),Math.hypot(base.vx,base.vy));
            for (float noise:scatter) if (noise>span*.45) {
                problem="Unsteady reading. Reduce glare and hold each dot longer.";
                return null;
            }
            Calibration c=new Calibration(base.cx,base.cy,base.hx,base.hy,base.vx,base.vy,
                    base.right,base.left,-base.u(l[0],l[1]),-base.v(t[0],t[1]));
            if (!c.valid()) { problem="Center is off. Look straight at the first and last dots."; return null; }
            return c;
        }
    }

    /** A user-triggered drift correction cannot change the learnt directional gains. */
    static final class Center {
        private final float[] xs=new float[12], ys=new float[12];
        private long start=-1,lastSeen=-1,lastSample=-1;
        int count;
        boolean add(Signals.Eyes eyes,long time) {
            if (lastSeen>=0 && time-lastSeen>550) {
                start=lastSeen=lastSample=-1;
                count=0;
            }
            if (eyes==null || !eyes.usable()) return false;
            lastSeen=time;
            if (start<0) start=time;
            if (time-start<900 || time-lastSample<40) return false;
            lastSample=time;
            xs[count]=eyes.x; ys[count]=eyes.y;
            return ++count==xs.length;
        }
        Calibration apply(Calibration old) {
            if (count!=xs.length) return null;
            Arrays.sort(xs); Arrays.sort(ys);
            float x=(xs[5]+xs[6])/2, y=(ys[5]+ys[6])/2;
            float w=xs[9]-xs[2], h=ys[9]-ys[2];
            if (Math.hypot(old.u(x,y),old.v(x,y))>.42
                    || Math.hypot(w,h)>.33*Math.min(Math.hypot(old.hx,old.hy),Math.hypot(old.vx,old.vy))) return null;
            return new Calibration(x,y,old.hx,old.hy,old.vx,old.vy,old.right,old.left,old.west,old.north);
        }
    }
}
