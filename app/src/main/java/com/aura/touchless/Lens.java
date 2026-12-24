package com.aura.touchless;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.os.*;
import android.view.Gravity;
import android.view.WindowManager;
import android.view.accessibility.*;
import android.widget.*;
import android.text.InputType;
import java.util.ArrayDeque;
import java.util.ArrayList;
import static com.aura.touchless.Ui.*;
import static android.view.accessibility.AccessibilityNodeInfo.*;

/** Separate, explicitly enabled service. Never combines screen reading with camera control. */
public final class Lens extends AccessibilityService {
    static Lens service;
    static String outcome="No active task";
    private final Handler ui=new Handler(Looper.getMainLooper());
    private int token, index, attempts;
    private String pkg;
    private Plan plan;
    private boolean started, confirmed, finished;
    private long start;
    private LinearLayout panel;
    private TextView progress;
    private Button stop;
    private int awaiting=-1;
    private boolean observed;
    private static final int LIMIT=360;
    static boolean running() { return service!=null && service.plan!=null; }
    @Override protected void onServiceConnected() { service=this; }
    @Override public void onInterrupt() { cancel("Interrupted"); }
    @Override public boolean onUnbind(Intent i) { disconnect(); return super.onUnbind(i); }
    @Override public void onDestroy() { disconnect(); super.onDestroy(); }
    private void disconnect() {
        cancel("Service disconnected");
        if(service==this) service=null;
    }
    private boolean unlocked() {
        return getSystemService(PowerManager.class).isInteractive() &&
            !getSystemService(KeyguardManager.class).isKeyguardLocked();
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        if(plan==null || finished) return;
        int type=e.getEventType();
        if(type==AccessibilityEvent.TYPE_TOUCH_INTERACTION_START && started) {
            cancel("Manual control resumed"); return;
        }
        if(pkg.contentEquals(e.getPackageName()==null ? "" : e.getPackageName())) {
            if(type==awaiting) observed=true;
        } else if(started && type==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && !foreground()) {
            cancel("App changed");
        }
    }
    boolean begin(String target,Plan reviewed) {
        if(plan!=null || reviewed==null || !Plan.allowedTarget(target) || !unlocked() ||
                !new Prefs(this).selected().contains(target) || TrackingService.live!=null) return false;
        pkg=target; plan=reviewed; index=attempts=0; started=confirmed=finished=false;
        awaiting=-1; observed=false; token++;
        start=SystemClock.elapsedRealtime();
        outcome="Waiting for chosen app";
        try {
            panel=stack(this,10);
            panel.setBackground(box(this,0xff0b1422,0xff55e6cd,22));
            LinearLayout top=row(this);
            progress=text(this,outcome,14,0xffeafffa,true);
            part(top,progress,1,4);
            stop=button(this,"Stop",RED,v -> cancel(finished ? outcome : "Stopped"));
            top.addView(stop);
            add(panel,top,0);
            var wm=getSystemService(WindowManager.class);
            int width=Math.min(dp(this,355),getResources().getDisplayMetrics().widthPixels-dp(this,16));
            var lp=new WindowManager.LayoutParams(width,-2,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_SECURE,
                    PixelFormat.TRANSLUCENT);
            lp.gravity=Gravity.TOP|Gravity.CENTER_HORIZONTAL; lp.y=dp(this,12);
            wm.addView(panel,lp);
            ui.postDelayed(this::guard,240);
            ui.postDelayed(this::advance,850);
            return true;
        } catch(RuntimeException error) { cancel("Overlay unavailable"); return false; }
    }
    private boolean foreground() {
        if(plan==null || !unlocked() || TrackingService.live!=null) return false;
        var root=getRootInActiveWindow();
        if(!belongs(root)) return false;
        var w=root.getWindow();
        return w!=null && w.isActive() && w.isFocused() &&
                w.getType()==AccessibilityWindowInfo.TYPE_APPLICATION &&
                (Build.VERSION.SDK_INT<30 || w.getDisplayId()==0);
    }
    private boolean belongs(AccessibilityNodeInfo n) {
        return n!=null && n.getPackageName()!=null && pkg.contentEquals(n.getPackageName());
    }
    private void guard() {
        if(plan==null) return;
        if(!unlocked() || TrackingService.live!=null || (started && !foreground())) { cancel("Focus lost"); return; }
        if(SystemClock.elapsedRealtime()-start>45000) { cancel(finished ? outcome : "Task timed out"); return; }
        ui.postDelayed(this::guard,240);
    }
    void cancel(String message) {
        if(plan==null) return;
        token++; plan=null; pkg=null; outcome=message;
        ui.removeCallbacksAndMessages(null);
        if(panel!=null && panel.isAttachedToWindow()) {
            try { getSystemService(WindowManager.class).removeViewImmediate(panel); }
            catch(RuntimeException ignored) {}
        }
        panel=null; progress=null; stop=null;
    }
    private void finishTask(String title,String detail) {
        if(plan==null || finished) return;
        finished=true; outcome=title;
        progress.setText(title); stop.setText("Close");
        if(detail!=null) {
            ScrollView box=new ScrollView(this);
            box.addView(text(this,detail,15,0xffe8f5ff,false));
            panel.addView(box,-1,Math.min(dp(this,240),getResources().getDisplayMetrics().heightPixels/3));
        }
        ui.postDelayed(() -> cancel(title),detail==null ? 2500 : 18000);
    }
    private void waitFor(String why) {
        if(++attempts>12) finishTask(why,null);
        else ui.postDelayed(this::advance,350);
    }
    private void advance() {
        if(plan==null || finished) return;
        if(!foreground()) {
            if(started) cancel("App changed"); else waitFor("Chosen app not ready");
            return;
        }
        started=true;
        if(awaiting!=-1) {
            if(!observed) { waitFor("Could not verify last action"); return; }
            awaiting=-1; attempts=0;
        }
        if(index==plan.steps.size()) { finishTask("Task complete",null); return; }
        Plan.Step step=plan.steps.get(index);
        progress.setText((index+1)+" / "+plan.steps.size()+"   "+step.describe());
        var root=getRootInActiveWindow();
        if(!belongs(root)) { cancel("App changed"); return; }
        var items=new ArrayList<AccessibilityNodeInfo>();
        var q=new ArrayDeque<AccessibilityNodeInfo>(); q.add(root);
        while(!q.isEmpty()) {
            var n=q.removeFirst();
            if(!n.isVisibleToUser()) continue;
            if(!belongs(n) || sensitive(n)) { cancel("Private or unsupported screen"); return; }
            items.add(n);
            if(items.size()+q.size()+n.getChildCount()>LIMIT) { cancel("Screen too complex"); return; }
            for(int i=0;i<n.getChildCount();i++) {
                var child=n.getChild(i);
                if(child!=null) q.add(child);
            }
        }
        if(step.kind==Plan.Kind.READ) {
            int id=token, window=root.getWindowId();
            StringBuilder labels=new StringBuilder();
            for(var n:items) if(n.getText()!=null && !n.isEditable() && labels.length()<1100)
                labels.append(n.getText()).append('\n');
            String fallback=labels.toString().trim();
            if(Build.VERSION.SDK_INT<34) { present(fallback,"Accessible text"); return; }
            progress.setText("Reading on device…");
            WindowText.read(this,window,s -> {
                if(token!=id || plan==null || finished) return;
                var current=getRootInActiveWindow();
                if(!foreground() || !belongs(current) || current.getWindowId()!=window) { cancel("Screen changed"); return; }
                if(s==null || s.trim().isEmpty()) present(fallback,"Accessible text");
                else present(s,"On-device OCR");
            });
            return;
        }
        AccessibilityNodeInfo target=null;
        int action=0;
        Bundle args=null;
        boolean draft=step.kind==Plan.Kind.DRAFT;
        for(var n:items) {
            if(!n.isEnabled()) continue;
            AccessibilityNodeInfo hit=null;
            if(step.kind==Plan.Kind.TAP) {
                if(!step.text.equals(Plan.normalized(n.getText())) &&
                   !step.text.equals(Plan.normalized(n.getContentDescription()))) continue;
                hit=n;
                if(!hit.isClickable()) hit=hit.getParent();
                if(!belongs(hit) || !hit.isEnabled() || !hit.isClickable() || !hit.isVisibleToUser() ||
                        !Plan.matchesLabel(step.text,hit.getText(),hit.getContentDescription())) continue;
                action=ACTION_CLICK;
            } else if(draft) {
                if(!n.isFocused() || !n.isEditable() || (n.getInputType()&InputType.TYPE_MASK_CLASS)!=InputType.TYPE_CLASS_TEXT ||
                        (!n.isShowingHintText() && n.getText()!=null && n.getText().length()!=0)) continue;
                action=ACTION_SET_TEXT; hit=n;
                args=new Bundle(); args.putCharSequence(ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,step.text);
            } else {
                action=step.kind==Plan.Kind.UP ? ACTION_SCROLL_BACKWARD : ACTION_SCROLL_FORWARD;
                if(n.isScrollable() && (n.getActions()&action)!=0) hit=n;
            }
            if(hit==null) continue;
            if(target!=null && !target.equals(hit)) { finishTask("Multiple matches • stopped",null); return; }
            target=hit;
        }
        if(target==null) { waitFor(draft ? "Need a focused empty text field" : "No unique control found"); return; }
        if(!foreground() || !target.refresh() || !belongs(target) || sensitive(target) ||
                !target.isEnabled() || !target.isVisibleToUser() || target.getWindowId()!=root.getWindowId()) {
            cancel("Target changed"); return;
        }
        if(draft && (!target.isFocused() || !target.isEditable() ||
                (!target.isShowingHintText() && target.getText()!=null && target.getText().length()>0))) {
            cancel("Field changed"); return;
        }
        awaiting=draft ? -1 : action==ACTION_CLICK ? AccessibilityEvent.TYPE_VIEW_CLICKED : AccessibilityEvent.TYPE_VIEW_SCROLLED;
        observed=false;
        if(!target.performAction(action,args)) { finishTask("Action unavailable",null); return; }
        if(draft) {
            boolean wrote=target.refresh() && target.getText()!=null && step.text.contentEquals(target.getText());
            finishTask(wrote ? "Draft inserted • review in app" : "Check field • draft unverified",null);
            return;
        }
        index++; attempts=0;
        ui.postDelayed(this::advance,680);
    }
    private void present(String s,String title) {
        if(s.isEmpty() || Plan.sensitive(s)) finishTask("No readable non-sensitive text",null);
        else finishTask(title,s.substring(0,Math.min(s.length(),1200)));
    }
    private static boolean sensitive(AccessibilityNodeInfo n) {
        if(n.isPassword() || Plan.sensitive(n.getText()) || Plan.sensitive(n.getContentDescription()) ||
                Plan.sensitive(n.getHintText())) return true;
        int type=n.getInputType();
        if((type&InputType.TYPE_MASK_CLASS)==InputType.TYPE_CLASS_TEXT) {
            int variation=type&InputType.TYPE_MASK_VARIATION;
            return variation==InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                    variation==InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                    variation==InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD;
        }
        return n.isEditable() && (type&InputType.TYPE_MASK_CLASS)==InputType.TYPE_CLASS_NUMBER;
    }
}
