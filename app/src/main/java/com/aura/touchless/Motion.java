package com.aura.touchless;

import java.util.Locale;
import static com.aura.touchless.Signals.Pose.*;

/** One state machine per session. No timers can inject an action between frames. */
final class Motion {
    enum Mode { HAND, EYES, HYBRID }
    enum Action { NONE, TAP, UP, DOWN, ZOOM_IN, ZOOM_OUT, BACK, HOME, RECENTS, PAUSE, STOP }

    static final class Output {
        final float x, y, progress;
        final boolean visible, pinched;
        final String label;
        final Action action;
        Output(float x, float y, float progress, boolean visible, boolean pinched,
               String label, Action action) {
            this.x=x; this.y=y; this.progress=progress; this.visible=visible;
            this.pinched=pinched; this.label=label; this.action=action;
        }
    }

    final Mode mode;
    final Calibration cal;
    private final boolean pauseGestures;
    static final int MIN_SENSITIVITY=50, MAX_SENSITIVITY=200, DEFAULT_SENSITIVITY=100;
    private float gain=1f;
    SessionOptions options=new SessionOptions();
    private int scrollDirection;
    private long nextScroll;
    private float targetX,targetY;
    private long dt=40, poseLost=-1;
    private float lastGazeX, lastGazeY;
    private boolean gazeHistory;
    private float beforeX,beforeY;
    private long last=-1, ready, allowed, poseAt, pinchAt=-1, blinkAt=-1, shutAt=-1;
    private boolean tracked, armed, held, acted, eyesOpen;
    private int winkSide;
    private float x=.5f, y=.5f, anchorX, anchorY, anchorSpan;
    private Signals.Pose lastPose;
    private Action action;
    private String label;
    private float progress;

    Motion(Mode mode, Calibration cal) {
        this(mode,cal,false);
    }

    Motion(Mode mode,Calibration cal,boolean pauseGestures) {
        this.pauseGestures=pauseGestures;
        this.mode=mode;
        this.cal=cal;
        if (mode!=Mode.HAND && cal==null) throw new IllegalArgumentException("Calibrate eyes first");
    }

    static int boundedSensitivity(int value) {
        return Math.max(MIN_SENSITIVITY,Math.min(MAX_SENSITIVITY,value));
    }

    void sensitivity(int percent) {
        float next=boundedSensitivity(percent)/100f;
        if (gain==next) return;
        gain=next;
        reset();
    }

    // Lower sensitivity gives finer aiming near the center. Ramp up towards
    // the edges so the entire display stays reachable even at 50 percent.
    private float aim(float target) {
        if (gain==1f) return clamp(target);
        float d=clamp(target)*2-1;
        float scale=gain<1f ? gain+(1f-gain)*d*d : gain;
        return clamp(.5f+.5f*d*scale);
    }

    void reset() {
        last=-1;
        tracked=false;
        eyesOpen=false; gazeHistory=false;
        blinkAt=shutAt=-1;
        winkSide=0;
        releaseHand();
    }

    private void releaseHand() {
        armed=held=acted=false;
        lastPose=null; poseLost=-1; scrollDirection=0;
        pinchAt=-1;
    }

    private static float clamp(float value) { return Math.max(0, Math.min(1,value)); }

    private boolean emit(Action a, long now) {
        if (now < ready || (a!=Action.PAUSE && now < allowed) || action!=Action.NONE) return false;
        action=a;
        allowed=now+(a==Action.TAP ? 430 : 490);
        return true;
    }

    private Output output() {
        return new Output(x,y,progress,tracked,held || pinchAt>=0,label,action);
    }

    private static float median(float a,float b,float c) {
        return Math.max(Math.min(a,b),Math.min(Math.max(a,b),c));
    }

    // A time-based filter responds consistently when the camera frame rate changes.
    // Only gaze needs a three-frame median to remove isolated landmark jumps.
    private void smooth(float tx,float ty) {
        tx=aim(tx); ty=aim(ty);
        boolean gaze=mode!=Mode.HAND;
        if (gaze) {
            float rawX=tx, rawY=ty;
            if (gazeHistory) {
                tx=median(tx,lastGazeX,beforeX);
                ty=median(ty,lastGazeY,beforeY);
            }
            beforeX=gazeHistory ? lastGazeX : tx; beforeY=gazeHistory ? lastGazeY : ty;
            lastGazeX=rawX; lastGazeY=rawY; gazeHistory=true;
        }
        // Reduce shake around a stationary target without slowing directed sweeps.
        float vx=tx-x, vy=ty-y;
        float distance=(float)Math.hypot(vx,vy);
        boolean reversing=tracked && (targetX-x)*vx+(targetY-y)*vy<0;
        targetX=tx; targetY=ty;
        float fast=clamp(distance/(gaze ? .17f : .08f));
        float tau=gaze ? 132-96*fast : 55-39*fast;
        float alpha=tracked ? (float)(1-Math.exp(-Math.min(dt,95)/tau)) : 1f;
        if (reversing && distance<(gaze ? .044f : .023f)) alpha*=.38f;
        if (tracked && distance<(gaze ? .010f : .0035f)) alpha=0;
        x+=alpha*(tx-x); y+=alpha*(ty-y);
        tracked=true;
    }

    Output update(long now, Signals.Hand hand, Signals.Eyes eyes) {
        action=Action.NONE;
        progress=0;
        if (last<0 || now<=last || now-last>450) {
            reset();
            ready=now+210;
        }
        dt=last<0 ? 40 : now-last;
        last=now;
        if ((mode==Mode.HAND && hand==null) || (mode!=Mode.HAND && eyes==null)) {
            reset();
            label=mode==Mode.HAND ? "Show one hand" : "Face the camera";
            return output();
        }

        if (mode!=Mode.HAND) {
            if (blinking(eyes,now)) {
                releaseHand();
                return output();
            }
            float tx=cal.x(eyes), ty=cal.y(eyes);
            if (tx<-.45f || tx>1.45f || ty<-.45f || ty>1.45f) {
                reset();
                label="Look back at screen";
                return output();
            }
            if (action!=Action.TAP && !(mode==Mode.HYBRID && hand!=null &&
                    (pinchAt>=0 || (armed && hand.gap<.39f)))) smooth(tx,ty);
            label=mode==Mode.EYES ? "Wink to tap" : "Pinch to tap";
            if (mode==Mode.EYES || hand==null) {
                releaseHand();
                return output();
            }
        }

        Signals.Pose pose=hand.pose;
        // A curled index can look like a fist while the thumb is still touching it.
        // Require release before interpreting a held pinch as a navigation gesture.
        if (held && hand.gap<.48f) {
            label="Release pinch";
            return output();
        }
        if (mode==Mode.HAND) {
            // Freeze the last aim during a closing pinch to avoid a drifting tap.
            if (!tracked || (hand.gap>.39f && !held && pose!=TWO && pose!=FIST)) {
                smooth((hand.x-.13f)/.74f,(hand.y-.12f)/.76f);
            }
            label="Point to aim";
        }

        // Allow a single uncertain classification without losing a swipe anchor.
        // Missing hands and changes to a distinct pose still reset immediately.
        if (pose==OTHER && (lastPose==TWO || lastPose==FIST)) {
            if (poseLost<0) poseLost=now;
            if (now-poseLost<115) {
                label="Hold your pose";
                return output();
            }
        }
        poseLost=-1;
        if (pose!=lastPose) {
            scrollDirection=0;
            lastPose=pose;
            poseAt=now;
            acted=false;
            anchorX=hand.x; anchorY=hand.y; anchorSpan=hand.span;
        }
        long elapsed=now-poseAt;
        if (pose==FIST || pose==TWO || (pose==PALM && hand.gap>.46f)) {
            armed=false; pinchAt=-1; held=false;
            if (pose==TWO) {
                label=acted ? "Lower fingers to repeat" : "Two fingers • slide";
                float dx=hand.x-anchorX, dy=hand.y-anchorY;
                float limit=Math.max(.050f,Math.min(.09f,hand.scale*.29f));
                if (scrollDirection!=0) {
                    if (dy*scrollDirection<limit*.68f || Math.abs(dx)>Math.abs(dy)) {
                        scrollDirection=0;
                    } else {
                        label="Scrolling • lower to stop";
                        if (now>=nextScroll && emit(scrollDirection<0 ? Action.DOWN : Action.UP,now))
                            nextScroll=now+700;
                    }
                }
                if (elapsed>=65 && !acted) {
                    Action choice=Action.NONE;
                    if (Math.abs(dy)>limit && Math.abs(dy)>1.10f*Math.abs(dx)) {
                        choice=dy<0 ? Action.DOWN : Action.UP;
                    } else if (Math.abs(dx)>limit*1.55f && Math.abs(dx)>1.17f*Math.abs(dy)) {
                        choice=options.get(dx<0 ? SessionOptions.Shortcut.LEFT : SessionOptions.Shortcut.RIGHT);
                        if (choice==Action.NONE) acted=true;
                    } else if (Math.abs(hand.span-anchorSpan)>.34f && Math.hypot(dx,dy)<.065f) {
                        choice=hand.span>anchorSpan ? Action.ZOOM_IN : Action.ZOOM_OUT;
                    }
                    if (choice!=Action.NONE) {
                        if (now<allowed) {
                            // Never replay a swipe that was made during a previous action.
                            anchorX=hand.x; anchorY=hand.y; anchorSpan=hand.span; poseAt=now;
                        } else {
                            acted=emit(choice,now);
                            if (acted && options.continuous && Math.abs(dy)>limit &&
                                    Math.abs(dy)>1.10f*Math.abs(dx) && (choice==Action.DOWN || choice==Action.UP)) {
                                scrollDirection=dy<0 ? -1 : 1;
                                nextScroll=now+950;
                            }
                        }
                    }
                }
            } else if (pose==PALM && !pauseGestures) {
                label="Point with one finger";
            } else {
                Action mapped=pose==PALM ? Action.PAUSE : options.get(SessionOptions.Shortcut.FIST);
                if (mapped==Action.NONE) { label="Fist disabled"; return output(); }
                label=pose==PALM ? "Hold to pause" : "Hold for "+SessionOptions.name(mapped);
                progress=clamp(elapsed/(pose==PALM ? 2200f : 850f));
                if (!acted && progress>=1) acted=emit(mapped,now);
            }
        } else if (hand.gap>=.48f) {
            held=false; pinchAt=-1;
            if (pose==POINT || mode==Mode.HYBRID) armed=true;
        } else if (hand.gap<=.27f && armed && !held) {
            if (pinchAt<0) pinchAt=now;
            label="Pinch";
            if (now-pinchAt>=68) {
                emit(Action.TAP,now);
                armed=false; held=true; pinchAt=-1;
            }
        } else {
            if (hand.gap>.34f) pinchAt=-1;
            if (held) label="Release pinch";
        }
        return output();
    }

    private boolean blinking(Signals.Eyes eyes, long now) {
        float r=eyes.right/cal.right, l=eyes.left/cal.left;
        if (r>.60f && l>.60f) {
            long duration=now-blinkAt;
            if (mode==Mode.EYES && tracked && blinkAt>=0 && winkSide>0
                    && duration>=460 && duration<=1150) emit(Action.TAP,now);
            if (blinkAt>=0 || shutAt>=0) gazeHistory=false;
            eyesOpen=true; blinkAt=shutAt=-1; winkSide=0;
            return false;
        }
        if (r<.55f && l<.55f) {
            blinkAt=-1; winkSide=0; eyesOpen=false;
            if (shutAt<0) shutAt=now;
            label=pauseGestures ? "Hold eyes closed to pause" : "Open both eyes";
            progress=pauseGestures ? clamp((now-shutAt)/2200f) : 0;
            if (progress>=1 && tracked) emit(Action.PAUSE,now);
        } else if (mode==Mode.EYES && eyesOpen && ((r<.50f && l>.75f) || (l<.50f && r>.75f))) {
            int side=r<l ? 1 : 2;
            if (blinkAt<0) { blinkAt=now; winkSide=side; }
            if (side!=winkSide) winkSide=-1;
            label="Open both eyes";
            progress=clamp((now-blinkAt)/460f);
            shutAt=-1;
        } else {
            shutAt=-1;
            label="Open both eyes";
        }
        return true;
    }

    static Action spoken(String phrase) {
        if (phrase==null) return Action.NONE;
        switch (phrase.toLowerCase(Locale.ROOT).trim().replaceAll("[.!?]+$", "")) {
            case "home": case "go home": return Action.HOME;
            case "back": case "go back": return Action.BACK;
            case "scroll up": return Action.UP;
            case "scroll down": return Action.DOWN;
            case "zoom in": return Action.ZOOM_IN;
            case "zoom out": return Action.ZOOM_OUT;
            case "recents": case "recent apps": return Action.RECENTS;
            case "pause": case "pause tracking": return Action.PAUSE;
            case "stop": case "stop tracking": return Action.STOP;
            default: return Action.NONE;
        }
    }
}
