package com.aura.touchless;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import java.util.ArrayList;

/** Ink only. Never renders the underlying camera, status UI or pointer to disk. */
final class Sketch {
    private static final int MAX=18000;
    final ArrayList<ArrayList<float[]>> strokes=new ArrayList<>();
    private ArrayList<float[]> line;
    private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
    private long last=-1;
    private int points;
    private boolean armed;
    float x=.5f,y=.5f;
    Sketch() {
        pen.setStrokeCap(Paint.Cap.ROUND);
        pen.setColor(Ui.MINT);
    }
    void lift() { line=null; last=-1; armed=false; }
    void undo() {
        lift();
        if(!strokes.isEmpty()) points-=strokes.remove(strokes.size()-1).size();
    }
    void clear() { lift(); strokes.clear(); points=0; }
    Motion.Output sample(long now, Signals.Hand h,PinchModel pinch,Reach reach) {
        if(last<0 || now-last>240) lift();
        if(h==null || h.pose==Signals.Pose.TWO || h.pose==Signals.Pose.FIST || h.pose==Signals.Pose.PALM) {
            lift();
            return new Motion.Output(x,y,0,false,false,"Point to resume",Motion.Action.NONE);
        }
        float tx=Math.max(0,Math.min(1,reach.x(h.x))), ty=Math.max(0,Math.min(1,reach.y(h.y)));
        if(last>=0 && Math.hypot(tx-x,ty-y)>.27) lift();
        float alpha=last<0 ? 1f : .61f;
        x+=alpha*(tx-x); y+=alpha*(ty-y);
        last=now;
        if(h.gap>=pinch.release) { line=null; armed=h.pose==Signals.Pose.POINT; }
        else if(armed && h.gap<=pinch.close && line==null && points<MAX) {
            line=new ArrayList<>(); strokes.add(line); armed=false;
        }
        if(line!=null && points<MAX) {
            line.add(new float[]{x,y}); points++;
        }
        return new Motion.Output(x,y,0,true,line!=null,points>=MAX ? "Canvas full • save or undo" :
                line==null ? "Point, then pinch to draw" : "Drawing • release to lift",Motion.Action.NONE);
    }
    void draw(Canvas c,int w,int h) {
        c.drawColor(Ui.BG);
        pen.setStrokeWidth(Math.max(3,Math.min(w,h)*.006f));
        for(var stroke:strokes) {
            float[] prev=null;
            for(float[] p:stroke) {
                if(prev==null) c.drawPoint(p[0]*w,p[1]*h,pen);
                else c.drawLine(prev[0]*w,prev[1]*h,p[0]*w,p[1]*h,pen);
                prev=p;
            }
        }
    }
    Bitmap bitmap(int w,int h) {
        float scale=Math.min(1,1920f/Math.max(w,h));
        Bitmap b=Bitmap.createBitmap(Math.max(1,(int)(w*scale)),Math.max(1,(int)(h*scale)),Bitmap.Config.ARGB_8888);
        draw(new Canvas(b),b.getWidth(),b.getHeight());
        return b;
    }
}
