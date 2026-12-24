package com.aura.touchless;

/** A parked ring is just a drawing. Never retain a click, progress or armed pose. */
final class CursorState {
    float x=.5f, y=.5f;
    private boolean shown;
    private Motion.Output tracking;

    void update(Motion.Output sample) {
        if (sample==null) { clear(); return; }
        if (!sample.visible) { park(); return; }
        x=sample.x;
        y=sample.y;
        tracking=sample;
        shown=true;
    }
    void park() {
        tracking=null;
        shown=true;
    }
    void clear() {
        tracking=null;
        x=y=.5f;
        shown=false;
    }
    boolean shown() { return shown; }
    boolean parked() { return shown && tracking==null; }
    Motion.Output live() { return tracking; }
    boolean canTap() { return tracking!=null && tracking.action==Motion.Action.TAP; }
}
