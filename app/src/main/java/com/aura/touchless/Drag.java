package com.aura.touchless;

/** An origin is a local marker only. No finger stays down while the user aims. */
final class Drag {
    private long deadline, ignoreUntil;
    private boolean picked;
    float x,y;
    void begin(long now) { clear(); deadline=now+12000; }
    boolean active(long now) {
        if (deadline!=0 && now>=deadline) cancel(now);
        return deadline!=0;
    }
    boolean picked() { return picked; }
    void pick(float x,float y,long now) {
        if (!active(now)) return;
        this.x=x; this.y=y;
        picked=true;
        deadline=now+12000;
    }
    void cancel(long now) {
        if (deadline==0) return;
        clear();
        ignoreUntil=now+5000;
    }
    // A drop attempted shortly after tracking loss must never become a normal tap.
    boolean suppressTap(long now) {
        if (now>=ignoreUntil) return false;
        ignoreUntil=0;
        return true;
    }
    void clear() { deadline=ignoreUntil=0; picked=false; x=y=0; }
}
