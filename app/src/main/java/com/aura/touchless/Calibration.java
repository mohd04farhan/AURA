package com.aura.touchless;

import java.util.Arrays;

/** Center, left, right, top, bottom. Fits two non-parallel gaze directions. */
final class Calibration {
    static final float[][] TARGETS = {{.5f,.5f},{.1f,.5f},{.9f,.5f},{.5f,.12f},{.5f,.88f}};
    static final int SAMPLES = 14;
    final float cx, cy, hx, hy, vx, vy, right, left;
    private final float det;

    private Calibration(float cx, float cy, float hx, float hy, float vx, float vy, float r, float l) {
        this.cx=cx; this.cy=cy; this.hx=hx; this.hy=hy;
        this.vx=vx; this.vy=vy; right=r; left=l;
        det = hx*vy - hy*vx;
    }

    private boolean valid() {
        double h = Math.hypot(hx, hy), v = Math.hypot(vx, vy);
        return Float.isFinite(cx+cy+right+left+det) && Math.abs(cx)<.6 && Math.abs(cy)<.6
                && h > .038 && v > .026 && h < 1 && v < 1
                && Math.abs(det) > .45*h*v && left>.1 && right>.1 && left<1 && right<1;
    }

    float x(Signals.Eyes eyes) {
        return .5f + ((eyes.x-cx)*vy - (eyes.y-cy)*vx) / det;
    }
    float y(Signals.Eyes eyes) {
        return .5f + ((eyes.y-cy)*hx - (eyes.x-cx)*hy) / det;
    }

    String encode() {
        return cx+","+cy+","+hx+","+hy+","+vx+","+vy+","+right+","+left;
    }

    static Calibration decode(String saved) {
        if (saved == null) return null;
        String[] parts = saved.split(",");
        if (parts.length != 8) return null;
        float[] a = new float[8];
        try {
            for (int i=0;i<a.length;i++) a[i]=Float.parseFloat(parts[i]);
        } catch (NumberFormatException bad) { return null; }
        Calibration c = new Calibration(a[0],a[1],a[2],a[3],a[4],a[5],a[6],a[7]);
        return c.valid() ? c : null;
    }

    static final class Fit {
        int step, count;
        private final float[][] samples = new float[4][SAMPLES];
        private final float[][] median = new float[5][4];
        private long since = -1, last = -1;

        boolean add(Signals.Eyes e, long now) {
            if (step == 5) return true;
            if (e == null || !e.usable() || now-last > 450) {
                count=0; since=-1;
            }
            last=now;
            if (e == null || !e.usable()) return false;
            if (since<0) since=now;
            if (now-since < 950) return false;
            samples[0][count]=e.x; samples[1][count]=e.y;
            samples[2][count]=e.right; samples[3][count]=e.left;
            if (++count < SAMPLES) return false;
            for (int i=0;i<4;i++) {
                Arrays.sort(samples[i]);
                median[step][i]=(samples[i][6]+samples[i][7])*.5f;
            }
            count=0; since=-1;
            return ++step == 5;
        }

        Calibration result() {
            if (step!=5) return null;
            float[] center=median[0], l=median[1], r=median[2], t=median[3], b=median[4];
            Calibration c = new Calibration(center[0],center[1],(r[0]-l[0])/.8f,(r[1]-l[1])/.8f,
                    (b[0]-t[0])/.76f,(b[1]-t[1])/.76f,center[2],center[3]);
            if (!c.valid() || c.x(new Signals.Eyes(l[0],l[1],0,0)) > .4f
                    || c.x(new Signals.Eyes(r[0],r[1],0,0)) < .6f
                    || c.y(new Signals.Eyes(t[0],t[1],0,0)) > .4f
                    || c.y(new Signals.Eyes(b[0],b[1],0,0)) < .6f) return null;
            return c;
        }
    }
}
