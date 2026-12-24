package com.aura.touchless;

import java.util.Arrays;

/** Two labeled sets of palm-normalized thumb distances. No camera frames retained. */
final class PinchModel {
    static final int N=20;
    final float close, release;
    PinchModel(float close,float release) { this.close=close; this.release=release; }
    static final PinchModel DEFAULT=new PinchModel(.27f,.48f);
    static final class Trainer {
        final float[][] sets=new float[2][N];
        int step,count;
        private long since=-1,last=-1;
        boolean add(Signals.Hand hand,long now) {
            if (step==2) return true;
            if (hand==null || !Float.isFinite(hand.gap) || hand.gap<0 ||
                    (step==0 ? hand.pose!=Signals.Pose.POINT || hand.gap<.50f : hand.gap>.36f)) {
                since=-1; count=0; return false;
            }
            if (since<0 || now-last>400) { since=now; count=0; }
            last=now;
            if (now-since<450) return false;
            sets[step][count++]=hand.gap;
            if (count==N) { Arrays.sort(sets[step]); step++; count=0; since=-1; }
            return step==2;
        }
        PinchModel fit() {
            if (step!=2) return null;
            float[] open=sets[0], shut=sets[1];
            if (open[2]-shut[17]<.22f || shut[17]-shut[2]>.15f || open[17]-open[2]>.38f) return null;
            // Trim outliers. Bias toward the closed cluster to avoid false positives.
            float lo=0,hi=0;
            for (int i=2;i<18;i++) { lo+=shut[i]/16; hi+=open[i]/16; }
            float close=Math.max(.16f,Math.min(.36f,lo+.19f*(hi-lo)));
            float release=Math.max(close+.14f,Math.min(.62f,lo+.55f*(hi-lo)));
            return close>shut[17] && release<open[2] ? new PinchModel(close,release) : null;
        }
    }
}
