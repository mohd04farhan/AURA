package com.aura.touchless;

import android.graphics.Canvas;
import android.graphics.Paint;

/** Image-space landmarks in a mirrored, center-cropped practice preview. */
final class Trace {
    private float[] hand,face;
    private float aspect,k,left,top;
    private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final int[] EYES={33,159,133,145,33,362,386,263,374,362};
    void set(float[] hand,float[] face,float aspect) {
        this.hand=hand; this.face=face; this.aspect=aspect;
    }
    private float x(float[] a,int i) { return left+(1-a[i*2])*k; }
    private float y(float[] a,int i) { return top+a[i*2+1]*k; }
    private void line(Canvas c,float[] a,int i,int j) {
        c.drawLine(x(a,i),y(a,i),x(a,j),y(a,j),pen);
    }
    void draw(Canvas c,float w,float h,float d) {
        if(aspect<=0) return;
        k=Math.max(w,h/aspect); left=(w-k)/2; top=(h-k*aspect)/2;
        pen.setStrokeCap(Paint.Cap.ROUND); pen.setStrokeWidth(1.6f*d);
        if(hand!=null && hand.length>=42) {
            pen.setStyle(Paint.Style.FILL);
            pen.setColor(0xbb75f8e8);
            for(int i=1;i<=20;i++) line(c,hand,i,i%4==1 ? (i==1 ? 0 : i-4) : i-1);
            line(c,hand,17,0);
            for(int i=0;i<=20;i++) {
                boolean tip=i!=0 && i%4==0;
                pen.setColor(tip ? 0xfff2fff8 : 0xff62ead5);
                c.drawCircle(x(hand,i),y(hand,i),d*(tip ? 4 : 2),pen);
            }
        }
        if(face!=null && face.length>=956) {
            pen.setStyle(Paint.Style.STROKE); pen.setColor(0xc56bffe0);
            for(int i=1;i<EYES.length;i++) if(i!=5) line(c,face,EYES[i-1],EYES[i]);
            pen.setColor(0xffffce79);
            for(int i=468;i<=473;i+=5) c.drawCircle(x(face,i),y(face,i),d*4,pen);
        }
    }
}
