package com.aura.touchless;

import static com.aura.touchless.Motion.Action;

/** Settings are snapshotted at the start of a session. */
final class SessionOptions {
    enum Speed {
        SAVER("Battery saver",82), BALANCED("Balanced",29), FAST("Performance",16);
        final String title;
        final int ms;
        Speed(String title,int ms) { this.title=title; this.ms=ms; }
        int interval(long absentMs,int thermal) {
            int minimum=thermal>=4 ? 200 : thermal>=3 ? 100 : thermal>=2 ? 48 : 0;
            return Math.max(minimum,interval(absentMs));
        }
        int interval(long absentMs) {
            if (this==FAST || absentMs<2000) return ms;
            return this==SAVER ? 170 : 100;
        }
    }

    enum Shortcut {
        LEFT("Two fingers left",Action.BACK),
        RIGHT("Two fingers right",Action.RECENTS),
        FIST("Closed fist",Action.HOME),
        SHAPE_A("My pose A",Action.NONE), SHAPE_B("My pose B",Action.NONE),
        SMILE("Smile",Action.NONE), BROW("Raised brows",Action.NONE);
        final String label;
        final Action standard;
        Shortcut(String label,Action action) { this.label=label; standard=action; }
    }
    static final Action[] CHOICES={Action.BACK,Action.HOME,Action.RECENTS,Action.UP,Action.DOWN,
            Action.ZOOM_IN,Action.ZOOM_OUT,Action.LOUDER,Action.QUIETER,Action.BRIGHTER,Action.DIMMER,
            Action.FAVORITE,Action.PAD_A,Action.PAD_B,Action.NONE};
    static String name(Action action) {
        return switch(action) {
            case UP -> "Scroll up"; case DOWN -> "Scroll down";
            case BACK -> "Back"; case HOME -> "Home"; case RECENTS -> "Recents";
            case ZOOM_IN -> "Zoom in"; case ZOOM_OUT -> "Zoom out";
            case LOUDER -> "Volume +"; case QUIETER -> "Volume −";
            case BRIGHTER -> "Brightness +"; case DIMMER -> "Brightness −";
            case FAVORITE -> "Open favorite from Home";
            case PAD_A -> "Game point A"; case PAD_B -> "Game point B";
            default -> "Off";
        };
    }
    private final Action[] map=new Action[Shortcut.values().length];
    boolean continuous, dwell, reading, eyeScroll, predict;
    final PoseBank poses=new PoseBank();
    boolean expressions() { return get(Shortcut.SMILE)!=Action.NONE || get(Shortcut.BROW)!=Action.NONE; }
    Reach reach=Reach.DEFAULT;
    PinchModel pinch=PinchModel.DEFAULT;
    SessionOptions() {
        for (Shortcut key:Shortcut.values()) map[key.ordinal()]=key.standard;
    }
    void assign(Shortcut key,String value) {
        for (Action a:CHOICES) if (a.name().equals(value)) { map[key.ordinal()]=a; return; }
        map[key.ordinal()]=key.standard;
    }
    Action get(Shortcut key) { return map[key.ordinal()]; }

    // Trigger a fresh center target only after a sustained measured loss.
    static final class ReturnDetector {
        private long missing=-1, next;
        private boolean seen;
        void reset() { missing=-1; seen=false; }
        boolean update(boolean found,long time) {
            if (!found) {
                if (seen && missing<0) missing=time;
                return false;
            }
            boolean trigger=missing>=0 && time-missing>=1800 && time>=next;
            missing=-1;
            seen=true;
            if (trigger) next=time+20000;
            return trigger;
        }
    }
    static final class Stats {
        private final int[] delays=new int[60];
        private final boolean[] detected=new boolean[60];
        private int index, total, seen, count;
        void add(boolean valid,int age) {
            total-=delays[index];
            if (detected[index]) seen--;
            total+=delays[index]=Math.max(0,Math.min(10000,age));
            detected[index]=valid;
            if (valid) seen++;
            count=Math.min(count+1,delays.length);
            index=(index+1)%delays.length;
        }
        int percent() { return count==0 ? 0 : Math.round(100f*seen/count); }
        int average() { return count==0 ? 0 : Math.round((float)total/count); }
        String display(float fps) {
            return Math.round(fps)+" fps  ·  "+average()+" ms  ·  "+percent()+"% detected";
        }
    }
}
