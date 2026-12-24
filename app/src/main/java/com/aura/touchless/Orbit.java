package com.aura.touchless;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Small vector instrument in the mode header. */
final class Orbit extends View {
    private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path wave=new Path();
    private int index;
    Orbit(Context context) { super(context); setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); }
    @Override public void onWindowFocusChanged(boolean focused) { super.onWindowFocusChanged(focused); if(focused) invalidate(); }
    void mode(int n) { if (index!=n) { index=n; invalidate(); } }
    @Override protected void onDraw(Canvas canvas) {
        float d=Math.min(getWidth(),getHeight())/100f;
        if (d<=0) return;
        float t=(android.os.SystemClock.uptimeMillis()%8000)/8000f;
        canvas.save();
        canvas.translate(getWidth()/2f,getHeight()/2f);
        canvas.scale(d,d);
        pen.setStyle(Paint.Style.FILL);
        pen.setColor(Ui.light ? 0x33009081 : 0x2167ffd9);
        canvas.drawCircle(0,0,38+4*(float)Math.sin(t*6.283),pen);
        pen.setStyle(Paint.Style.STROKE);
        pen.setStrokeCap(Paint.Cap.ROUND);
        pen.setStrokeWidth(1.3f);
        pen.setColor(0x664de6ce);
        for(int r=15;r<=45;r+=10) canvas.drawCircle(0,0,r,pen);
        pen.setColor(Ui.BLUE);
        pen.setStrokeWidth(3f);
        canvas.drawArc(-45,-45,45,45,205+index*24+t*360,86,false,pen);
        pen.setColor(Ui.MINT);
        canvas.drawArc(-35,-35,35,35,20+index*20-t*360,72,false,pen);
        wave.reset();
        for(int i=-46;i<=46;i++) {
            float height=(float)(-21*Math.sin(i*(.18+index*.03)+t*12.566)*Math.exp(-i*i/480f));
            if(i==-46) wave.moveTo(i,height); else wave.lineTo(i,height);
        }
        canvas.drawPath(wave,pen);
        canvas.restore();
        if(isShown() && hasWindowFocus() && android.animation.ValueAnimator.areAnimatorsEnabled())
            postInvalidateDelayed(50);
    }
}
