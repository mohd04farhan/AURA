package com.aura.touchless;

import java.util.Locale;
import static com.aura.touchless.Signals.Pose.*;

/** One state machine per session. No timers can inject an action between frames. */
final class Motion {
    enum Mode {
        HAND, EYES, HYBRID, HEAD, AIR, TOUCH;
        boolean manual() { return this==HAND || this==AIR || this==TOUCH; }
        boolean wink() { return this==HEAD || this==EYES; }
    }
    enum Action { NONE, TAP, UP, DOWN, ZOOM_IN, ZOOM_OUT, BACK, HOME, RECENTS, PAUSE, STOP, LOUDER, QUIETER, BRIGHTER, DIMMER, FAVORITE, PAD_A, PAD_B }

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
    boolean blockReading, aimingOnly;
    final PoseBank.Hold poseHold=new PoseBank.Hold();
    final IntentGate.Plane plane=new IntentGate.Plane();
    final IntentGate.Expression faceGate=new IntentGate.Expression();
    private float shake;
    private final FrameTuning prediction=new FrameTuning();
    private boolean special;
    boolean reading() { return options.reading || (options.eyeScroll && (mode==Mode.EYES || mode==Mode.HYBRID)); }
    boolean stableAim(Signals.Hand h, Signals.Eyes e) {
        return tracked && !special && !held && pinchAt<0 && !plane.locked() && (mode.manual()
                ? h!=null && h.pose==POINT && h.gap>=options.pinch.release
                : e!=null && eyesOpen && blinkAt<0 && shutAt<0 && e.right>cal.right*.65f
                    && e.left>cal.left*.65f && (mode!=Mode.HYBRID || h==null));
    }
    SessionOptions options=new SessionOptions();
    private final AimAssist assist=new AimAssist();
    private float airX,airY;
    private boolean anchored;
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
        if (!mode.manual() && cal==null) throw new IllegalArgumentException("Calibrate eyes first");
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
        assist.reset(); anchored=false;
        prediction.reset(); shake=0; plane.reset(); poseHold.reset(); faceGate.reset();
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
        if (a==Action.NONE || now < ready || (a!=Action.PAUSE && now < allowed) || action!=Action.NONE) return false;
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
        boolean gaze=!mode.manual();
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
        if(mode==Mode.HAND && options.predict && tracked) {
            prediction.predict(tx,ty,targetX,targetY,dt);
            tx=prediction.x; ty=prediction.y;
        }
        float vx=tx-x, vy=ty-y;
        float distance=(float)Math.hypot(vx,vy);
        boolean reversing=tracked && (targetX-x)*vx+(targetY-y)*vy<0;
        float priorX=targetX, priorY=targetY;
        targetX=tx; targetY=ty;
        float fast=clamp(distance/(gaze ? .17f : .08f));
        // Large moves settle quickly. Near target, repeated reversals are likely shake.
        float tau=gaze ? 138-105*fast : 56-43*fast;
        float alpha=tracked ? (float)(1-Math.exp(-Math.min(dt,95)/tau)) : 1f;
        if (reversing && distance<(gaze ? .044f : .023f)) alpha*=gaze ? .27f : .24f;
        // Repeated small reversals estimate local noise. Fast sweeps bypass this correction.
        float zone=gaze ? .049f : .024f;
        shake=distance>zone ? 0 : .8f*shake+(reversing ? .2f : 0);
        if(reversing && distance<zone && Math.hypot(priorX-x,priorY-y)<zone) {
            float weight=.5f*Math.min(1f,shake*2);
            tx+=(priorX-tx)*weight; ty+=(priorY-ty)*weight;
        }
        if (tracked && distance<(gaze ? .010f : .0035f)*(1+shake*.7f)) alpha=0;
        x+=alpha*(tx-x); y+=alpha*(ty-y);
        tracked=true;
    }

    Output update(long now, Signals.Hand hand, Signals.Eyes eyes) {
        special=false;
        Output o=recognize(now,hand,eyes);
        if (aimingOnly) { assist.reset(); return o; }
        if (mode==Mode.TOUCH || (!options.dwell && !reading())) return o;
        boolean aim=stableAim(hand,eyes);
        if (!o.visible || !aim || o.pinched || o.action!=Action.NONE || o.progress>0) {
            assist.reset();
            return o;
        }
        Action auto=assist.sample(now,x,y,options.dwell,reading() && !blockReading,options.eyeScroll && (mode==Mode.EYES || mode==Mode.HYBRID));
        progress=assist.progress;
        if (auto!=Action.NONE) emit(auto,now);
        if (progress>0) label=assist.scrolling() ? "Reading • move to stop" : "Hold to tap";
        return output();
    }

    private Output recognize(long now, Signals.Hand hand, Signals.Eyes eyes) {
        action=Action.NONE;
        progress=0;
        if (last<0 || now<=last || now-last>250) {
            reset();
            ready=now+210;
        }
        dt=last<0 ? 40 : now-last;
        last=now;
        if ((mode.manual() && hand==null) || (!mode.manual() && eyes==null)) {
            reset();
            label=mode.manual() ? "Show one hand" : "Face the camera";
            return output();
        }

        if (!mode.manual()) {
            if (blinking(eyes,now)) {
                faceGate.reset();
                releaseHand();
                return output();
            }
            float tx=cal.x(eyes), ty=cal.y(eyes);
            if (!Float.isFinite(tx+ty) || tx<-.45f || tx>1.45f || ty<-.45f || ty>1.45f) {
                reset();
                action=Action.NONE;
                label="Look back at screen";
                return output();
            }
            if (options.expressions() && action==Action.NONE && hand==null) {
                int result=faceGate.sample(now,eyes.smile,eyes.brow);
                if(result!=0 || faceGate.holding()) {
                    special=true; releaseHand();
                    progress=faceGate.progress;
                    label="Relax face to confirm";
                    if(result!=0) emit(options.get(result==1 ? SessionOptions.Shortcut.SMILE : SessionOptions.Shortcut.BROW),now);
                    return output();
                }
            } else faceGate.reset();
            if (action!=Action.TAP && !(mode==Mode.HYBRID && hand!=null &&
                    (pinchAt>=0 || (armed && hand.gap<.39f)))) smooth(tx,ty);
            label=mode.wink() ? "Wink to tap" : "Pinch to tap";
            if (mode.wink() || hand==null) {
                releaseHand();
                return output();
            }
        }

        Signals.Pose pose=hand.pose;
        if(mode==Mode.TOUCH) {
            boolean tap=plane.sample(now,hand);
            if(pose!=POINT || hand.gap<.48f || hand.scale<.10f) {
                tracked=false;
                label="Point with thumb apart";
                return output();
            }
            if(!plane.locked()) smooth(options.reach.x(hand.x),options.reach.y(hand.y));
            if(tap) emit(Action.TAP,now);
            label=tap ? "Pull back" : plane.locked() ? "Press • pull back" :
                    plane.ready() ? "Push toward camera" : "Aim and steady your hand";
            return output();
        }
        if(mode.manual() && !held) {
            int match=poseHold.sample(options,hand,now);
            if(match>=0) {
                var mapped=options.get(match==0 ? SessionOptions.Shortcut.SHAPE_A : SessionOptions.Shortcut.SHAPE_B);
                if(mapped!=Action.NONE) {
                    special=true; releaseHand(); anchored=false;
                    progress=poseHold.progress;
                    label="Hold for "+SessionOptions.name(mapped);
                    if(progress>=1) emit(mapped,now);
                    return output();
                }
            }
        }
        // A curled index can look like a fist while the thumb is still touching it.
        // Require release before interpreting a held pinch as a navigation gesture.
        if (held && hand.gap<options.pinch.release) {
            label="Release pinch";
            return output();
        }
        if (mode.manual()) {
            // Freeze the last aim during a closing pinch to avoid a drifting tap.
            if (mode==Mode.AIR) {
                if (pose==POINT && hand.gap>=options.pinch.release && !held) {
                    if (anchored) {
                        float dx=hand.x-airX,dy=hand.y-airY;
                        float dist=(float)Math.hypot(dx,dy);
                        if (dist>.0025f && dist<.22f) {
                            float speed=(1.12f+Math.min(1.25f,dist*32))*gain;
                            x=clamp(x+dx*speed); y=clamp(y+dy*speed);
                        }
                    }
                    airX=hand.x; airY=hand.y; anchored=true;
                } else anchored=false;
                tracked=true;
            } else if (!tracked || (hand.gap>.39f && !held && pose!=TWO && pose!=FIST)) {
                smooth(options.reach.x(hand.x),options.reach.y(hand.y));
            }
            label=mode==Mode.AIR ? "Point to move • palm to clutch" : "Point to aim";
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
        } else if (hand.gap>=options.pinch.release) {
            held=false; pinchAt=-1;
            if (pose==POINT || mode==Mode.HYBRID) armed=true;
        } else if (hand.gap<=options.pinch.close && armed && !held) {
            if (pinchAt<0) pinchAt=now;
            label="Pinch";
            if (now-pinchAt>240) pinchAt=now;
            if (now-pinchAt>=68) {
                emit(Action.TAP,now);
                armed=false; held=true; pinchAt=-1;
            }
        } else {
            if (hand.gap>options.pinch.close+.05f) pinchAt=-1;
            if (held) label="Release pinch";
        }
        return output();
    }

    private boolean blinking(Signals.Eyes eyes, long now) {
        float r=eyes.right/cal.right, l=eyes.left/cal.left;
        if (dt>250) { blinkAt=-1; winkSide=0; eyesOpen=false; }
        if (r>.60f && l>.60f) {
            long duration=now-blinkAt;
            if (mode.wink() && tracked && blinkAt>=0 && winkSide>0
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
        } else if (mode.wink() && eyesOpen && ((r<.50f && l>.75f) || (l<.50f && r>.75f))) {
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
            case "tap here": case "click here": return Action.TAP;
            case "volume up": return Action.LOUDER;
            case "volume down": return Action.QUIETER;
            case "brighter": return Action.BRIGHTER;
            case "dimmer": return Action.DIMMER;
            case "open favorite": case "open favourite": return Action.FAVORITE;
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
