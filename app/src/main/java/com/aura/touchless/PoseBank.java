package com.aura.touchless;

import java.util.Arrays;

/** Two user-trained static poses. Reserved built-in poses never enter the classifier. */
final class PoseBank {
    static final int DIM=9, N=18;
    final float[][] models=new float[2][];
    static float[] features(float[] points,float palm) {
        float[] v=new float[DIM];
        for(int i=0;i<5;i++) {
            int tip=4+4*i;
            v[i]=Signals.length(points,0,tip)/palm;
            if(i>0) v[i+4]=Signals.length(points,tip-4,tip)/palm;
        }
        return valid(v) ? v : null;
    }
    private static boolean valid(float[] v) {
        if(v==null || v.length!=DIM) return false;
        for(float f:v) if(!Float.isFinite(f) || f<0 || f>4) return false;
        return true;
    }
    static String encode(float[] v) {
        StringBuilder s=new StringBuilder();
        for(float f:v) { if(s.length()>0) s.append(','); s.append(f); }
        return s.toString();
    }
    static float[] decode(String s) {
        if(s==null) return null;
        String[] values=s.split(",",-1);
        if(values.length!=DIM) return null;
        float[] v=new float[DIM];
        try { for(int i=0;i<DIM;i++) v[i]=Float.parseFloat(values[i]); }
        catch(NumberFormatException e) { return null; }
        return valid(v) ? v : null;
    }
    static double distance(float[] a,float[] b) {
        if(a==null || b==null) return Double.POSITIVE_INFINITY;
        double sum=0;
        for(int i=0;i<DIM;i++) sum+=(a[i]-b[i])*(a[i]-b[i]);
        return Math.sqrt(sum/DIM);
    }
    static boolean usable(Signals.Hand h) {
        return h!=null && h.pose==Signals.Pose.OTHER && h.gap>.52f && valid(h.shape);
    }
    int match(Signals.Hand h) {
        if(!usable(h)) return -1;
        double a=distance(models[0],h.shape), b=distance(models[1],h.shape);
        if(Math.min(a,b)>.125 || Math.abs(a-b)<.065) return -1;
        return a<b ? 0 : 1;
    }
    static final class Trainer {
        final int slot;
        final float[][] samples=new float[DIM][N];
        int count;
        private long start=-1,previous=-1;
        private float[] first;
        Trainer(int slot) { this.slot=slot; }
        boolean add(Signals.Hand h,long now) {
            if(count>=N) return true;
            if(!usable(h)) { count=0; start=-1; return false; }
            if(start<0 || now-previous>240 || distance(first,h.shape)>.15) {
                count=0; start=now; first=h.shape;
            }
            if(count>0 && now-previous<55) return false;
            previous=now;
            if(now-start<350) return false;
            for(int i=0;i<DIM;i++) samples[i][count]=h.shape[i];
            return ++count==N;
        }
        float[] fit(float[] other) {
            if(count!=N) return null;
            float[] center=new float[DIM];
            for(int i=0;i<DIM;i++) {
                Arrays.sort(samples[i]);
                if(samples[i][N-3]-samples[i][2]>.24f) return null;
                center[i]=(samples[i][8]+samples[i][9])/2;
            }
            return distance(other,center)>.27 ? center : null;
        }
    }

    static final class Hold {
        private boolean armed;
        private int candidate=-1;
        private long start;
        float progress;
        void reset() { armed=false; candidate=-1; progress=0; }
        int sample(SessionOptions options,Signals.Hand hand,long now) {
            progress=0;
            if(hand==null) { reset(); return -1; }
            if(hand.pose==Signals.Pose.POINT && hand.gap>=options.pinch.release) armed=true;
            int match=armed ? options.poses.match(hand) : -1;
            if(match!=candidate) { candidate=match; start=now; }
            if(match<0) return -1;
            progress=Math.min(1,(now-start)/900f);
            if(progress>=1) armed=false;
            return match;
        }
    }
}
