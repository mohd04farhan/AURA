package com.aura.touchless;
import android.graphics.*;

/** Sample 48 locations twice per second. Allocate a corrected bitmap only for a dim frame. */
final class Exposure {
    private long next;
    private final Paint paint=new Paint();
    boolean active;
    Bitmap adjust(Bitmap src,long now) {
        int w=src.getWidth(), h=src.getHeight();
        if(now>=next) {
            next=now+500;
            int sum=0;
            for(int i=0;i<8;i++) for(int j=0;j<6;j++) {
                int p=src.getPixel((2*i+1)*w/16,(2*j+1)*h/12);
                sum+=(Color.red(p)+2*Color.green(p)+Color.blue(p))/4;
            }
            float f=FrameTuning.boost(sum/48);
            active=f>1.04f;
            if(active) {
                var m=new ColorMatrix(); m.setScale(f,f,f,1);
                paint.setColorFilter(new ColorMatrixColorFilter(m));
            }
        }
        if(!active) return src;
        var dst=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        new Canvas(dst).drawBitmap(src,0,0,paint);
        src.recycle();
        return dst;
    }
}
