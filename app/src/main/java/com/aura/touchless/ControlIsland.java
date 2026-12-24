package com.aura.touchless;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;

import static com.aura.touchless.Ui.*;

/** The same pill hosts Start on the dashboard and the live accessibility controls. */
final class ControlIsland extends LinearLayout {
    final Button header;
    final LinearLayout panel;
    private String title;
    private int tint;
    private boolean expanded;

    ControlIsland(Context context) {
        super(context);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);
        setBackground(box(context,light ? 0xfff9ffff : 0xff05090e,EDGE,26));
        setElevation(dp(context,6));
        header=button(context,"",0x00000000,v -> expand(!expanded));
        header.setSingleLine(true);
        header.setTextSize(14);
        header.setMinimumHeight(dp(context,48));
        header.setEllipsize(TextUtils.TruncateAt.END);
        int margin=dp(context,16);
        header.setPadding(margin,0,margin,0);
        header.setCompoundDrawablePadding(dp(context,4));
        header.setGravity(Gravity.CENTER);
        header.setBackground(box(context,0,0,24));
        add(this,header,0);
        panel=stack(context,0);
        int pad=dp(context,10);
        panel.setPadding(pad,0,pad,pad);
        panel.setVisibility(GONE);
        add(this,panel,0);
        state("Ready",MINT);
    }

    int width() {
        Context c=getContext();
        int screen=c.getResources().getDisplayMetrics().widthPixels;
        return Math.min(screen-dp(c,12),dp(c,expanded ? 344 : 186));
    }

    void state(String label,int color) {
        if (label.equals(title) && color==tint) return;
        title=label;
        if (tint!=color) {
            tint=color;
            if (isAttachedToWindow()) {
                header.animate().cancel();
                header.setAlpha(.76f);
                header.animate().alpha(1f).setDuration(155).start();
            }
            GradientDrawable dot=new GradientDrawable();
            dot.setShape(GradientDrawable.OVAL);
            dot.setColor(color);
            int size=dp(getContext(),10);
            dot.setSize(size,size);
            header.setCompoundDrawablesRelativeWithIntrinsicBounds(dot,null,null,null);
        }
        updateHeader();
    }

    private void updateHeader() {
        header.setText(getContext().getString(R.string.island_title,title,expanded ? "▴" : "▾"));
        header.setContentDescription("AURA, "+title+(expanded ? ", collapse controls" : ", expand controls"));
    }

    boolean expanded() { return expanded; }

    void expand(boolean value) {
        if (value==expanded) return;
        expanded=value;
        panel.animate().cancel();
        panel.setVisibility(expanded ? VISIBLE : GONE);
        if (expanded) {
            panel.setScaleX(.94f);
            panel.setAlpha(0f);
            panel.setTranslationY(-dp(getContext(),4));
            panel.animate().alpha(1f).scaleX(1f).translationY(0f).setDuration(205).start();
        }
        updateHeader();
        // Resize the actual touchable frame as well as the pill. An invisible
        // part of the previous expanded frame must never intercept other apps.
        var params=getLayoutParams();
        if (params==null) return;
        params.width=width();
        if (params instanceof WindowManager.LayoutParams && getParent()!=null)
            getContext().getSystemService(WindowManager.class).updateViewLayout(this,params);
        else setLayoutParams(params);
    }
}
