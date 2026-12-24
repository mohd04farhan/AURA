package com.aura.touchless;

import android.app.Activity;
import android.os.Bundle;
import android.os.ResultReceiver;
import android.view.MotionEvent;
import android.view.View;

/** Independent test APK window. Reports only a central tap, spread or upward swipe on itself. */
public final class TestSurface extends Activity {
    private float downX,downY, initialDistance;
    private boolean multi;
    private ResultReceiver report;
    private boolean reportedFocus;
    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused && report!=null && !reportedFocus) {
            View root=getWindow().getDecorView();
            root.postOnAnimation(() -> {
                if (root.hasWindowFocus() && root.isShown() && !reportedFocus) {
                    reportedFocus=true;
                    report.send(5,null);
                }
            });
        }
    }

    @Override protected void onDestroy() {
        if (isFinishing() && report!=null) report.send(4,null);
        super.onDestroy();
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        report=getIntent().getParcelableExtra("report");
        if (report==null) { finish(); return; }
        if(getIntent().getBooleanExtra("agent",false)) {
            var body=new android.widget.LinearLayout(this);
            body.setOrientation(android.widget.LinearLayout.VERTICAL);
            var title=new android.widget.TextView(this);
            title.setText("AURA fixture");
            title.setTextSize(30);
            var button=new android.widget.Button(this);
            button.setText("Search");
            var field=new android.widget.EditText(this);
            field.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
            field.setVisibility(View.GONE);
            field.setShowSoftInputOnFocus(false);
            field.addTextChangedListener(new android.text.TextWatcher() {
                public void afterTextChanged(android.text.Editable value) {
                    if(value.toString().equals("sample note")) report.send(9,null);
                }
                public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
                public void onTextChanged(CharSequence s,int start,int before,int count) {}
            });
            button.setOnClickListener(v -> {
                field.setVisibility(View.VISIBLE);
                field.requestFocus();
                report.send(8,null);
            });
            body.addView(title); body.addView(button); body.addView(field);
            setContentView(body); return;
        }
        View surface=new View(this) {
            @Override public boolean onTouchEvent(MotionEvent event) {
                int action=event.getActionMasked();
                if (action==MotionEvent.ACTION_DOWN) {
                    downY=event.getY(); downX=event.getX();
                    multi=false;
                }
                if (action==MotionEvent.ACTION_POINTER_DOWN && event.getPointerCount()==2) {
                    multi=true;
                    initialDistance=Math.abs(event.getX(0)-event.getX(1));
                }
                if (action==MotionEvent.ACTION_POINTER_UP && event.getPointerCount()==2 && multi) {
                    float finalDistance=Math.abs(event.getX(0)-event.getX(1));
                    if (finalDistance-initialDistance>getWidth()*.25f) report.send(3,null);
                }
                if (action==MotionEvent.ACTION_UP && !multi) {
                    if (downX<getWidth()*.35f && event.getX()>getWidth()*.65f &&
                            Math.abs(downY-event.getY())<15 && event.getEventTime()-event.getDownTime()>400) {
                        report.send(7,null);
                        return true;
                    }
                    if (Math.abs(event.getX()/getWidth()-.5f)>.12f) return true;
                    if (Math.abs(event.getY()/getHeight()-.5f)<.14f && Math.abs(downY-event.getY())<10) {
                        performClick();
                        report.send(1,null);
                    } else if (downY-event.getY()>.20f*getHeight()) {
                        report.send(2,null);
                    } else if (event.getY()-downY>.20f*getHeight()) {
                        report.send(6,null);
                    }
                }
                return true;
            }
            @Override public boolean performClick() { super.performClick(); return true; }
        };
        surface.setBackgroundColor(0xff152433);
        setContentView(surface);
    }
}
