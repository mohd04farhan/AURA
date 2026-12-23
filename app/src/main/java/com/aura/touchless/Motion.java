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
    private final Calibration cal;
    private long last=-1, ready, allowed, poseAt, pinchAt=-1, blinkAt=-1, shutAt=-1;
    private boolean tracked, armed, held, acted, eyesOpen;
    private int winkSide;
    private float x=.5f, y=.5f, anchorX, anchorY, anchorSpan;
    private Signals.Pose lastPose;
    private Action action;
    private String label;
    private float progress;

    Motion(Mode mode, Calibration cal) {
        this.mode=mode;
        this.cal=cal;
        if (mode!=Mode.HAND && cal==null) throw new IllegalArgumentException("Calibrate eyes first");
    }

    void reset() {
        last=-1;
        tracked=false;
        eyesOpen=false;
        blinkAt=shutAt=-1;
        winkSide=0;
        releaseHand();
    }

    private void releaseHand() {
        armed=held=acted=false;
        lastPose=null;
        pinchAt=-1;
    }

    private static float clamp(float value) { return Math.max(0, Math.min(1,value)); }

    private void emit(Action a, long now) {
        if (now < ready || (a!=Action.PAUSE && now < allowed) || action!=Action.NONE) return;
        action=a;
        allowed=now+(a==Action.TAP ? 520 : 680);
    }

    private Output output() {
        return new Output(x,y,progress,tracked,held || pinchAt>=0,label,action);
    }

    private void smooth(float tx, float ty) {
        tx=clamp(tx); ty=clamp(ty);
        float d=(float)Math.hypot(tx-x,ty-y);
        float alpha=mode==Mode.HAND ? .32f : .16f;
        if (!tracked) alpha=1;
        else if (d < (mode==Mode.HAND ? .005f : .018f)) alpha=0;
        else if (d > .14f) alpha+=.18f;
        x+=alpha*(tx-x); y+=alpha*(ty-y);
        tracked=true;
    }

    Output update(long now, Signals.Hand hand, Signals.Eyes eyes) {
        action=Action.NONE;
        progress=0;
        if (last<0 || now<=last || now-last>450) {
            reset();
            ready=now+500;
        }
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
            if (action!=Action.TAP) smooth(tx,ty);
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

        if (pose!=lastPose) {
            lastPose=pose;
            poseAt=now;
            acted=false;
            anchorX=hand.x; anchorY=hand.y; anchorSpan=hand.span;
        }
        long elapsed=now-poseAt;
        if (pose==FIST || pose==TWO || (pose==PALM && hand.gap>.46f)) {
            armed=false; pinchAt=-1; held=false;
            if (pose==TWO) {
                label="Slide to scroll or go back";
                float dx=hand.x-anchorX, dy=hand.y-anchorY;
                if (elapsed>=110 && !acted) {
                    if (Math.abs(hand.span-anchorSpan)>.34f && Math.hypot(dx,dy)<.08f) {
                        emit(hand.span>anchorSpan ? Action.ZOOM_IN : Action.ZOOM_OUT,now);
                        acted=true;
                    } else if (Math.abs(dx)>.19f && Math.abs(dx)>1.45f*Math.abs(dy)) {
                        emit(dx<0 ? Action.BACK : Action.RECENTS,now);
                        acted=true;
                    } else if (Math.abs(dy)>.105f && Math.abs(dy)>1.35f*Math.abs(dx)) {
                        emit(dy<0 ? Action.DOWN : Action.UP,now);
                        acted=true;
                    }
                }
            } else {
                label=pose==PALM ? "Hold to pause" : "Hold for Home";
                progress=clamp(elapsed/(pose==PALM ? 1100f : 1300f));
                if (!acted && progress>=1) {
                    emit(pose==PALM ? Action.PAUSE : Action.HOME,now);
                    acted=true;
                }
            }
        } else if (hand.gap>=.48f) {
            held=false; pinchAt=-1;
            if (pose==POINT || mode==Mode.HYBRID) armed=true;
        } else if (hand.gap<=.27f && armed && !held) {
            if (pinchAt<0) pinchAt=now;
            label="Pinch";
            if (now-pinchAt>=85) {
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
        if (r>.70f && l>.70f) {
            long duration=now-blinkAt;
            if (mode==Mode.EYES && tracked && blinkAt>=0 && winkSide>0
                    && duration>=460 && duration<=1150) emit(Action.TAP,now);
            eyesOpen=true; blinkAt=shutAt=-1; winkSide=0;
            return false;
        }
        if (r<.55f && l<.55f) {
            blinkAt=-1; winkSide=0; eyesOpen=false;
            if (shutAt<0) shutAt=now;
            label="Hold eyes closed to pause";
            progress=clamp((now-shutAt)/2000f);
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
