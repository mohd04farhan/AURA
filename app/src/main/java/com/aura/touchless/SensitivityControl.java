package com.aura.touchless;

import android.content.Context;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import static com.aura.touchless.Ui.*;

/** Hand and eye aiming have independent gains. Hybrid uses the eye setting. */
final class SensitivityControl extends LinearLayout {
    private static final int STEP=5;
    private final Prefs prefs;
    private final TextView value, help;
    final SeekBar slider;
    final Button reset;
    private Motion.Mode mode;

    SensitivityControl(Context context) {
        super(context);
        prefs=new Prefs(context);
        setOrientation(VERTICAL);
        LinearLayout top=row(context);
        value=text(context,"",16,WHITE,true);
        part(top,value,1,0);
        reset=button(context,"Reset",BG,v -> select(Motion.DEFAULT_SENSITIVITY));
        reset.setTextSize(14);
        top.addView(reset);
        add(this,top,0);
        slider=new SeekBar(context);
        slider.setMax((Motion.MAX_SENSITIVITY-Motion.MIN_SENSITIVITY)/STEP);
        slider.setMinimumHeight(dp(context,48));
        slider.setKeyProgressIncrement(1);
        add(this,slider,0);
        LinearLayout scale=row(context);
        part(scale,text(context,"Precise  50%",12,MUTED,false),1,0);
        TextView fast=text(context,"200%  Fast",12,MUTED,false);
        fast.setGravity(Gravity.END);
        part(scale,fast,1,0);
        add(this,scale,0);
        help=text(context,"",14,MUTED,false);
        add(this,help,10);
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar,int progress,boolean fromUser) {
                if (fromUser) select(Motion.MIN_SENSITIVITY+progress*STEP);
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });
        bind(prefs.mode());
    }

    void bind(Motion.Mode current) {
        if (mode==current) return;
        mode=current;
        help.setText(mode==Motion.Mode.HEAD ? "Tune how far the cursor moves when you turn your head." :
                mode.manual() ? "Raise for less finger travel. Lower for fine control." :
                "Eyes and Hybrid share this setting. Calibrate first and start at 100%.");
        display(prefs.sensitivity(mode));
    }

    void select(int percent) {
        int bounded=Motion.boundedSensitivity(percent);
        prefs.saveSensitivity(mode,bounded);
        display(bounded);
        if (TrackingService.live!=null) TrackingService.live.refreshSensitivity();
    }

    private void display(int percent) {
        String label=(mode==Motion.Mode.TOUCH ? "Touch" : mode==Motion.Mode.HEAD ? "Head" : mode==Motion.Mode.AIR ? "Air mouse" : mode.manual() ? "Hand" : "Eye")+" sensitivity";
        value.setText(getContext().getString(R.string.aim_gain,label,percent));
        slider.setContentDescription(label+" "+percent+" percent");
        slider.setProgress((percent-Motion.MIN_SENSITIVITY)/STEP);
        reset.setEnabled(percent!=Motion.DEFAULT_SENSITIVITY);
    }
}
