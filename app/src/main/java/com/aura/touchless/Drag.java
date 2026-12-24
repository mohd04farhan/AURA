package com.aura.touchless;

/** An origin is a local marker only. No finger stays down while the user aims. */
final class Drag {
    private long deadline;
    private boolean picked;
    float x,y;
    void begin(long now) { clear(); deadline=now+12000; }
    boolean active(long now) {
        if (deadline!=0 && now>=deadline) clear();
        return deadline!=0;
    }
    boolean picked() { return picked; }
    void pick(float x,float y,long now) {
        if (!active(now)) return;
        this.x=x; this.y=y;
        picked=true;
        deadline=now+12000;
    }
    void clear() { deadline=0; picked=false; x=y=0; }
}
