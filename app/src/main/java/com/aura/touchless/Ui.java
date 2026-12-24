package com.aura.touchless;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

final class Ui {
    static int BG=0xff080e19, PANEL=0xff131e2e, EDGE=0xff25354c, MINT=0xff64f2cd,
            WHITE=0xfff3f7ff, MUTED=0xffacbed4, AMBER=0xffffcc89, RED=0xffffa0a8, BLUE=0xff89c5ff;

    static boolean light;
    static void theme(android.app.Activity a) {
        light=new Prefs(a).data.getBoolean("light",false);
        BG=light ? 0xffeaf3f7 : 0xff080e19;
        PANEL=light ? 0xfffaffff : 0xff131e2e;
        EDGE=light ? 0xffc4dce5 : 0xff25354c;
        WHITE=light ? 0xff102138 : 0xfff3f7ff;
        MINT=light ? 0xff00695c : 0xff64f2cd;
        MUTED=light ? 0xff435c72 : 0xffacbed4;
        AMBER=light ? 0xff8b4500 : 0xffffcc89;
        RED=light ? 0xff972037 : 0xffffa0a8;
        BLUE=light ? 0xff145095 : 0xff89c5ff;
        a.getWindow().getDecorView().setSystemUiVisibility(light ?
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR : 0);
    }
    static GradientDrawable glass(Context c,boolean hero) {
        int[] palette=light ? (hero ? new int[]{0xffc0f6e7,0xfff4ffff,0xffdbe6ff} :
                new int[]{0xeaffffff,0xdaf5fcff}) : (hero ? new int[]{0xff16414b,0xff102336,0xff212343} :
                new int[]{0xdf1e3244,0xe6111c2f});
        var d=new GradientDrawable(GradientDrawable.Orientation.TL_BR,palette);
        d.setCornerRadius(dp(c,24)); d.setStroke(dp(c,1),light ? 0xbdffffff : 0x4746dace);
        return d;
    }
    static int dp(Context c, float n) {
        return Math.round(n*c.getResources().getDisplayMetrics().density);
    }

    static GradientDrawable box(Context c, int fill, int border, int radius) {
        GradientDrawable drawable=new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(dp(c,radius));
        if (border!=0) drawable.setStroke(dp(c,1),border);
        return drawable;
    }

    static void safeInsets(View v) {
        ViewCompat.setOnApplyWindowInsetsListener(v,(view,insets) -> {
            var bars=insets.getInsets(WindowInsetsCompat.Type.systemBars()|WindowInsetsCompat.Type.displayCutout());
            view.setPadding(bars.left,bars.top,bars.right,bars.bottom);
            return insets;
        });
    }

    static TextView text(Context c, String s, int size, int color, boolean bold) {
        TextView t=new TextView(c);
        t.setText(s);
        t.setTextColor(color);
        t.setTextSize(size);
        t.setTypeface(Typeface.create(bold ? "sans-serif-medium" : "sans-serif",Typeface.NORMAL));
        t.setLineSpacing(dp(c,2),1);
        return t;
    }

    static Button button(Context c, String name, int color, View.OnClickListener click) {
        Button b=new Button(c);
        b.setText(name);
        b.setTextSize(15);
        b.setAllCaps(false);
        b.setLetterSpacing(0);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinimumHeight(dp(c,50));
        b.setPadding(dp(c,10),dp(c,8),dp(c,10),dp(c,8));
        b.setOnClickListener(click);
        skin(b,color);
        return b;
    }

    static void skin(Button b,int color) {
        boolean solid=color==MINT || color==RED;
        b.setTextColor(solid ? BG : WHITE);
        b.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x35658ca9),
                box(b.getContext(),color,solid ? 0 : EDGE,14),null));
    }

    static LinearLayout stack(Context c, int padding) {
        LinearLayout box=new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        int px=dp(c,padding);
        box.setPadding(px,px,px,px);
        return box;
    }

    static LinearLayout row(Context c) {
        LinearLayout row=new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    static void add(LinearLayout parent, View v, int top) {
        var lp=new LinearLayout.LayoutParams(-1,-2);
        lp.topMargin=dp(parent.getContext(),top);
        parent.addView(v,lp);
    }

    static void part(LinearLayout row,View child,float weight,int margin) {
        var lp=new LinearLayout.LayoutParams(0,-2,weight);
        lp.setMarginStart(dp(row.getContext(),margin));
        row.addView(child,lp);
    }

    static class Pointer extends View {
        final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
        final float density;
        final int size, colorChoice;
        final boolean cross;
        final CursorState cursor=new CursorState();
        long flash;
        Pointer(Context c) {
            super(c);
            var prefs=new Prefs(c).data;
            size=prefs.getInt("cursorSize",15);
            colorChoice=prefs.getInt("cursorColor",0xff64e9ff);
            cross=prefs.getBoolean("cross",false);
            density=c.getResources().getDisplayMetrics().density;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        void setCursor(Motion.Output value) {
            if (!cursor.shown() && value==null) return;
            if (value!=null && !value.visible && cursor.parked()) return;
            cursor.update(value);
            if (cursor.live()==null) flash=0;
            else if (cursor.canTap()) flash=android.os.SystemClock.elapsedRealtime()+220;
            invalidate();
        }
        void park() {
            if (cursor.parked()) return;
            cursor.park();
            flash=0;
            invalidate();
        }
        float px() { return Math.max(1,Math.min(getWidth()-2,cursor.x*getWidth())); }
        float py() { return Math.max(1,Math.min(getHeight()-2,cursor.y*getHeight())); }
        @Override protected void onDraw(Canvas canvas) {
            if (!cursor.shown() || getWidth()<=2 || getHeight()<=2) return;
            Motion.Output live=cursor.live();
            float x=px(), y=py(), radius=size*density;
            int color=live==null ? AMBER : (live.pinched || android.os.SystemClock.elapsedRealtime()<flash)
                    ? 0xff46ff91 : colorChoice;
            ink.setStyle(Paint.Style.FILL);
            ink.setColor(0x80112432);
            canvas.drawCircle(x,y,radius+density,ink);
            ink.setColor(color);
            if (live!=null) canvas.drawCircle(x,y,3*density,ink);
            ink.setStyle(Paint.Style.STROKE);
            ink.setStrokeWidth(2*density);
            if (live==null) {
                // Broken outline also distinguishes loss of tracking without color.
                for (int i=0;i<4;i++) canvas.drawArc(x-radius,y-radius,x+radius,y+radius,90*i+9,72,false,ink);
                return;
            }
            if(cross) {
                canvas.drawLine(x-radius,y,x+radius,y,ink);
                canvas.drawLine(x,y-radius,x,y+radius,ink);
            } else canvas.drawCircle(x,y,radius,ink);
            if (live.progress>0) {
                float d=radius+4*density;
                ink.setColor(AMBER);
                ink.setStrokeWidth(3*density);
                canvas.drawArc(x-d,y-d,x+d,y+d,-90,live.progress*360,false,ink);
            }
        }
    }
}
