package com.aura.touchless;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.app.KeyguardManager;
import android.content.Intent;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.util.Set;
import java.util.ArrayList;
import static com.aura.touchless.Ui.*;

/** All entry points, including window events and gesture dispatch, run on the main looper. */
public final class AuraAccessibility extends AccessibilityService {
    private static WeakReference<AuraAccessibility> current=new WeakReference<>(null);
    static AuraAccessibility get() { return current.get(); }

    private TrackingService session;
    private WindowManager windows;
    Pointer pointer;
    ControlIsland control;
    private TextView status;
    private Button pause, mic;
    private LinearLayout primary, assistant;
    private void page(boolean more) {
        primary.setVisibility(more ? View.GONE : View.VISIBLE);
        assistant.setVisibility(more ? View.VISIBLE : View.GONE);
    }
    private final ArrayList<Button> shortcuts=new ArrayList<>();
    private Guard.Focus focus;
    private long dispatched;
    private int requestId;
    private long pendingUntil;
    private final ArrayList<Button> navigation=new ArrayList<>();
    private Set<String> allowed;
    private boolean atTop=true;
    final Drag drag=new Drag();

    @Override protected void onServiceConnected() {
        super.onServiceConnected();
        current=new WeakReference<>(this);
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if (session==null || event.getEventType()!=AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        CharSequence pkg=event.getPackageName();
        if (!focus.update(pkg==null ? null : pkg.toString(),event.getWindowId(),
                SystemClock.elapsedRealtime(),allowed)) return;
        requestId++;
        pendingUntil=0;
        drag.clear();
        pointer.setCursor(null);
        session.windowChanged();
        session.useProfile(focus.changing() && pkg!=null ? pkg.toString() : null);
        control.expand(false);
        updateStatus(idleReason(),!session.active());
    }

    boolean unlocked() {
        return getSystemService(PowerManager.class).isInteractive()
                && !getSystemService(KeyguardManager.class).isKeyguardLocked();
    }

    boolean windowReady(long sampleTime) {
        return session!=null && focus.ready(sampleTime);
    }

    boolean windowReady() { return windowReady(SystemClock.elapsedRealtime()); }

    String idleReason() {
        if (focus.changing()) return "Switching apps";
        if (focus.dashboard(getPackageName())) return "Open Home to start";
        return "Idle • open Home or a chosen app";
    }

    boolean atHome() {
        String home=Prefs.launcher(this);
        return home!=null && windowReady() && focus.dashboard(home);
    }

    boolean canAct() { return windowReady() && unlocked(); }

    // Keep island controls reachable by dwell even while edge scrolling is on.
    boolean blockReading(long now) {
        if (control.expanded() || drag.active(now)) return true;
        if (pointer.cursor.live()==null) return false;
        float x=pointer.px(), y=pointer.py();
        int margin=dp(this,14);
        return Math.abs(x-pointer.getWidth()*.5f)<=control.getWidth()*.5f+margin &&
                (atTop ? y : pointer.getHeight()-y)<=control.getHeight()+margin;
    }

    private WindowManager.LayoutParams params(int width, int height, boolean touchable) {
        int flags=WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE |
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED;
        if (!touchable) flags|=WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        var p=new WindowManager.LayoutParams(width,height,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,flags,PixelFormat.TRANSLUCENT);
        p.gravity=Gravity.TOP|Gravity.START;
        return p;
    }

    void attach(TrackingService service, Set<String> apps, boolean voice, boolean gaze) {
        if (session!=null) throw new IllegalStateException("Session already open");
        session=service;
        focus=new Guard.Focus();
        focus.update(getPackageName(),-1,SystemClock.elapsedRealtime(),apps);
        dispatched=0; pendingUntil=0;
        allowed=apps;
        windows=getSystemService(WindowManager.class);
        pointer=new Pointer(this);
        control=new ControlIsland(this);
        control.header.setOnClickListener(v -> {
            drag.clear();
            page(false);
            control.expand(!control.expanded());
        });
        shortcuts.add(control.header);
        status=text(this,"Starting camera",13,MINT,true);
        status.setGravity(Gravity.CENTER);
        status.setMaxLines(2);
        add(control.panel,status,0);
        LinearLayout buttons=row(this);
        Button move=button(this,"↕",PANEL,v -> {
            atTop=!atTop;
            place();
        });
        move.setContentDescription("Move controls to opposite edge");
        part(buttons,move,1,0);
        pause=button(this,"Pause",PANEL,v -> {
            service.togglePause();
            if (control!=null) control.expand(false);
        });
        part(buttons,pause,1.65f,3);
        if (voice) {
            mic=button(this,"Mic",PANEL,v -> { control.expand(false); service.listen(); });
            part(buttons,mic,1.15f,3);
        }
        part(buttons,button(this,"Stop",RED,v -> service.end("Tracking stopped")),1.4f,3);
        add(control.panel,buttons,8);
        primary=stack(this,0);
        assistant=stack(this,0);
        add(control.panel,primary,0);
        add(control.panel,assistant,0);
        page(false);
        LinearLayout nav=row(this);
        navKey(nav,"Back",Motion.Action.BACK);
        navKey(nav,"Home",Motion.Action.HOME);
        navKey(nav,"↑",Motion.Action.UP);
        navKey(nav,"↓",Motion.Action.DOWN);
        if (gaze) {
            Button center=button(this,"Center",PANEL,v -> { control.expand(false); service.recenter(); });
            center.setTextSize(13);
            part(nav,center,1.3f,3);
            shortcuts.add(center);
            navigation.add(center);
        }
        add(primary,nav,4);
        Button dragKey=button(this,"Drag",EDGE,v -> {
            if (!session.active() || !canAct()) return;
            control.expand(false);
            drag.begin(SystemClock.elapsedRealtime());
            control.state("Pick",AMBER);
        });
        navigation.add(dragKey);
        shortcuts.add(dragKey);
        var actions=row(this);
        part(actions,dragKey,1,0);
        quick(actions,"Assistant",v -> page(true));
        add(primary,actions,4);
        var transport=row(this);
        quick(transport,"Previous",v -> media(android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS));
        quick(transport,"Play / pause",v -> media(android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE));
        quick(transport,"Next",v -> media(android.view.KeyEvent.KEYCODE_MEDIA_NEXT));
        add(assistant,transport,4);
        var volume=row(this);
        quick(volume,"Vol −",v -> media(-1));
        quick(volume,"Vol +",v -> media(1));
        quick(volume,"Reading",v -> { service.toggleReading(); control.expand(false); });
        quick(volume,"Done",v -> page(false));
        add(assistant,volume,4);
        for (int i=0;i<buttons.getChildCount();i++) shortcuts.add((Button)buttons.getChildAt(i));
        atTop=true;
        var p=params(control.width(),-2,true);
        p.gravity=Gravity.TOP|Gravity.CENTER_HORIZONTAL;
        p.y=dp(this,8);
        windows.addView(control,p);
        // Draw the cursor on top of shortcuts while letting real touches pass through.
        windows.addView(pointer,params(-1,-1,false));
    }

    private void quick(LinearLayout row,String title,View.OnClickListener onClick) {
        Button key=button(this,title,PANEL,onClick);
        key.setTextSize(13);
        key.setPadding(dp(this,3),0,dp(this,3),0);
        part(row,key,1,row.getChildCount()==0 ? 0 : 3);
        shortcuts.add(key);
        navigation.add(key);
    }

    private void media(int command) {
        if (!canAct() || !session.active()) return;
        var manager=getSystemService(android.media.AudioManager.class);
        try {
            if (command==1 || command==-1) {
                manager.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC,command,0);
            } else {
                long t=SystemClock.uptimeMillis();
                manager.dispatchMediaKeyEvent(new android.view.KeyEvent(t,t,android.view.KeyEvent.ACTION_DOWN,command,0));
                manager.dispatchMediaKeyEvent(new android.view.KeyEvent(t,t,android.view.KeyEvent.ACTION_UP,command,0));
            }
        } catch (RuntimeException unavailable) { session.hint("Media unavailable"); }
    }

    private void navKey(LinearLayout row, String label, Motion.Action action) {
        Button key=button(this,label,PANEL,v -> {
            if (!perform(action) && session!=null) session.hint("Action unavailable");
        });
        key.setTextSize(14);
        key.setContentDescription(action.name());
        part(row,key,label.length()>1 ? 1.2f : .8f,row.getChildCount()==0 ? 0 : 3);
        navigation.add(key);
        shortcuts.add(key);
    }

    private boolean shortcutAt(float x, float y) {
        int[] origin=new int[2];
        for (Button b:shortcuts) {
            b.getLocationOnScreen(origin);
            if (b.isShown() && b.isEnabled() && x>=origin[0] && x<origin[0]+b.getWidth()
                    && y>=origin[1] && y<origin[1]+b.getHeight()) {
                // Dispatch to our own controls directly. Never touch the app underneath.
                return b.performClick();
            }
        }
        return false;
    }

    @Override public void onConfigurationChanged(android.content.res.Configuration config) {
        super.onConfigurationChanged(config);
        drag.clear();
        place();
    }

    private void place() {
        if (control==null || control.getParent()==null) return;
        var p=(WindowManager.LayoutParams)control.getLayoutParams();
        p.width=control.width();
        p.gravity=(atTop ? Gravity.TOP : Gravity.BOTTOM)|Gravity.CENTER_HORIZONTAL;
        windows.updateViewLayout(control,p);
    }

    void render(Motion.Output current, String message, boolean paused) {
        if (session==null) return;
        if (paused || !windowReady()) drag.clear();
        else if (current==null || !current.visible) drag.cancel(SystemClock.elapsedRealtime());
        pointer.setCursor(paused || !windowReady() ? null : current);
        updateStatus(message,paused);
    }

    void waiting(String message,boolean park) {
        if (session==null) return;
        drag.cancel(SystemClock.elapsedRealtime());
        if (park && session.active() && canAct()) pointer.park();
        else pointer.setCursor(null);
        updateStatus(message,!session.active());
    }

    private void updateStatus(String message,boolean paused) {
        if (!message.contentEquals(status.getText())) status.setText(message);
        String next=paused ? "Resume" : "Pause";
        if (!next.contentEquals(pause.getText())) pause.setText(next);
        if (mic!=null) mic.setEnabled(!paused);
        boolean enabled=!paused && windowReady();
        if (paused) control.state("Paused",AMBER);
        else if (!enabled) control.state("Idle",MUTED);
        else if (drag.active(SystemClock.elapsedRealtime())) control.state(drag.picked() ? "Drop" : "Pick",AMBER);
        else if (message.startsWith("Look at the center")) control.state("Center",AMBER);
        else if (message.startsWith("Reading") || message.startsWith("Scrolling")) control.state("Scroll",MINT);
        else if (pointer.cursor.parked()) control.state("Waiting",AMBER);
        else if (!pointer.cursor.shown()) control.state("Standby",MUTED);
        else if (message.startsWith("Two fingers")) control.state("Slide",MINT);
        else if (message.startsWith("Hold for ")) control.state("Hold",AMBER);
        else control.state("Live",MINT);
        for (Button b:navigation) if (b.isEnabled()!=enabled) {
            b.setEnabled(enabled);
            b.setAlpha(enabled ? 1f : .45f);
        }
    }

    boolean perform(Motion.Action action) {
        long now=SystemClock.elapsedRealtime();
        if (!canAct() || !session.active() || now-dispatched<365 || now<pendingUntil || !pointer.isAttachedToWindow()
                || pointer.getHeight()<=2 || pointer.getWidth()<=2) return false;
        if (action!=Motion.Action.TAP) { dispatched=now; drag.clear(); }
        switch (action) {
            case LOUDER: case QUIETER:
                media(action==Motion.Action.LOUDER ? 1 : -1); return true;
            case BRIGHTER: case DIMMER:
                return Shortcuts.brightness(this,action==Motion.Action.BRIGHTER);
            case FAVORITE:
                if(!atHome()) return false;
                return Shortcuts.launch(this);
            case PAD_A: case PAD_B:
                if(control.expanded() || atHome()) return false;
                String pkg=focus.current();
                if(pkg==null || !allowed.contains(pkg)) return false;
                int point=new Prefs(this).data.getInt(Shortcuts.key(pkg,Prefs.rotation(this),action==Motion.Action.PAD_A),-1);
                if(point<0) return false;
                int[] origin=new int[2],pill=new int[2];
                pointer.getLocationOnScreen(origin); control.getLocationOnScreen(pill);
                float px=origin[0]+pointer.getWidth()*(point/100)/100f;
                float py=origin[1]+pointer.getHeight()*(point%100)/100f;
                if(new Rect(pill[0],pill[1],pill[0]+control.getWidth(),pill[1]+control.getHeight()).contains((int)px,(int)py))
                    return false;
                Path pad=new Path(); pad.moveTo(px,py);
                return sendGesture(new GestureDescription.Builder()
                        .addStroke(new GestureDescription.StrokeDescription(pad,0,55)).build());
            case HOME: return performGlobalAction(GLOBAL_ACTION_HOME);
            case BACK: return performGlobalAction(GLOBAL_ACTION_BACK);
            case RECENTS: return performGlobalAction(GLOBAL_ACTION_RECENTS);
            case TAP: case UP: case DOWN: case ZOOM_IN: case ZOOM_OUT: break;
            default: return false;
        }
        int[] at=new int[2];
        pointer.getLocationOnScreen(at);
        Path path=new Path();
        boolean tap=action==Motion.Action.TAP;
        Rect bar=new Rect();
        int[] barAt=new int[2];
        control.getLocationOnScreen(barAt);
        bar.set(barAt[0],barAt[1],barAt[0]+control.getWidth(),barAt[1]+control.getHeight());
        bar.inset(-dp(this,4),-dp(this,4));
        if (tap) {
            if (!pointer.cursor.canTap()) return false;
            float x=at[0]+pointer.px(), y=at[1]+pointer.py();
            if (bar.contains((int)x,(int)y)) {
                boolean handled=shortcutAt(x,y);
                dispatched=now;
                return handled;
            }
            if (drag.active(now)) {
                if (!drag.picked()) {
                    drag.pick(x,y,now);
                    control.state("Drop",AMBER);
                    return true;
                }
                float sx=drag.x,sy=drag.y;
                drag.clear();
                if (Math.hypot(x-sx,y-sy)<dp(this,12) || bar.contains((int)sx,(int)sy)) return false;
                dispatched=now;
                path.moveTo(sx,sy);
                path.lineTo(x,y);
                return sendGesture(new GestureDescription.Builder()
                        .addStroke(new GestureDescription.StrokeDescription(path,0,560)).build());
            }
            if (drag.suppressTap(now)) return false;
            dispatched=now;
            path.moveTo(x,y);
        } else {
            float x=at[0]+pointer.getWidth()*.5f;
            float top=Math.max(at[1]+pointer.getHeight()*.25f,atTop ? bar.bottom+1 : 0);
            float bottom=Math.min(at[1]+pointer.getHeight()*.75f,
                    atTop ? Float.MAX_VALUE : bar.top-1);
            if (bottom-top < dp(this,40)) return false;
            if (action==Motion.Action.ZOOM_IN || action==Motion.Action.ZOOM_OUT) {
                boolean spread=action==Motion.Action.ZOOM_IN;
                float y=(top+bottom)/2;
                float near=.055f*pointer.getWidth(), far=.27f*pointer.getWidth();
                GestureDescription.Builder zoom=new GestureDescription.Builder();
                for (int side=-1;side<=1;side+=2) {
                    Path finger=new Path();
                    finger.moveTo(x+side*(spread ? near : far),y);
                    finger.lineTo(x+side*(spread ? far : near),y);
                    zoom.addStroke(new GestureDescription.StrokeDescription(finger,0,350));
                }
                return sendGesture(zoom.build());
            }
            boolean down=action==Motion.Action.DOWN;
            path.moveTo(x,down ? bottom : top);
            path.lineTo(x,down ? top : bottom);
        }
        GestureDescription.StrokeDescription stroke=new GestureDescription.StrokeDescription(path,0,tap ? 55 : 245);
        return sendGesture(new GestureDescription.Builder().addStroke(stroke).build());
    }

    private boolean sendGesture(GestureDescription gesture) {
        int id=++requestId;
        pendingUntil=SystemClock.elapsedRealtime()+900;
        boolean sent=dispatchGesture(gesture,new GestureResultCallback() {
            @Override public void onCompleted(GestureDescription description) {
                if (requestId==id) pendingUntil=0;
            }
            @Override public void onCancelled(GestureDescription description) {
                if (requestId!=id || session==null) return;
                pendingUntil=0;
                if (session.active()) session.hint("Cancelled • try again");
            }
        },null);
        if (!sent) pendingUntil=0;
        return sent;
    }

    void detach(TrackingService source) {
        if (session!=source) return;
        session=null;
        drag.clear();
        focus=null; requestId++; navigation.clear();
        allowed=null;
        shortcuts.clear();
        remove(control);
        remove(pointer);
        primary=assistant=null;
        control=null; status=null; pause=null; mic=null; pointer=null;
    }

    private void remove(View v) {
        if (v!=null && v.getParent()!=null) {
            try { windows.removeViewImmediate(v); } catch (IllegalArgumentException ignored) {}
        }
    }

    @Override public void onInterrupt() {
        // An interruption cancels feedback. Only unbind or destroy means access was lost.
        if (session!=null) {
            session.windowChanged();
            if (session.active()) waiting("Reacquiring tracking",true);
        }
    }
    private void disconnect() {
        if (get()==this) current.clear();
        if (session!=null) session.end("Accessibility disconnected");
    }
    @Override public boolean onUnbind(Intent i) {
        disconnect();
        return super.onUnbind(i);
    }
    @Override public void onDestroy() {
        disconnect();
        super.onDestroy();
    }
}
