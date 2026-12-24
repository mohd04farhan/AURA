package com.aura.touchless;

/** Per-session watchdog. It has no authority to start a stopped or paused camera. */
final class StreamWatch {
    enum Decision { OK, CLEAR, RETRY, PAUSE }
    private long started, last=-1, freshSince=-1, next=-1;
    private int attempts;
    private boolean broken;

    void begin(long now) {
        started=now; last=freshSince=next=-1; broken=false; attempts=0;
    }

    void frame(long now) {
        if (broken) return;
        if (last<0 || now-last>1200) freshSince=now;
        last=now;
        if (now-freshSince>=6000) attempts=0;
    }

    void fail(long now) {
        if (broken) return;
        broken=true;
        next=now+(attempts==0 ? 700 : attempts==1 ? 1700 : 3500);
    }

    Decision check(long now) { return check(now,-1); }

    Decision check(long now,long analyzingSince) {
        // A slow worker can still be receiving camera input. Never dispatch stale
        // measurements but allow a bounded grace period before replacing its stream.
        if (!broken && analyzingSince>=0 && now-analyzingSince<9500 && last>=0 && now-last>650)
            return Decision.CLEAR;
        if (!broken && ((last<0 && now-started>=(attempts==0 ? 25000 : 8000)) || (last>=0 && now-last>=3400))) fail(now);
        if (broken) {
            if (attempts>=3) return Decision.PAUSE;
            if (now>=next) {
                attempts++;
                last=freshSince=next=-1; started=now; broken=false;
                return Decision.RETRY;
            }
            return Decision.CLEAR;
        }
        return last>=0 && now-last>650 ? Decision.CLEAR : Decision.OK;
    }

    boolean reconnecting() { return broken; }
    int attempts() { return attempts; }
}
