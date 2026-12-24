package com.aura.touchless;

import java.util.Locale;

/** Session totals only. The report contains no coordinates, words, images or app identities. */
final class Telemetry {
    private long opened=-1, elapsed, frames, detected, totalAge, late, gaps, last=-1;
    private int worst, retries, peakThermal, throttled;
    private boolean found;
    void begin(long time) { if (opened<0) opened=time; }
    void end(long time) {
        if (opened>=0) elapsed+=Math.max(0,time-opened);
        opened=last=-1; found=false;
    }
    void retry() { retries++; }
    void late() { late++; }
    void frame(long time,int age,boolean valid,int heat,boolean limited) {
        frames++;
        totalAge+=age;
        worst=Math.max(worst,age);
        if (valid) detected++;
        if ((found && !valid) || (last>=0 && time-last>650)) gaps++;
        found=valid;
        last=time;
        peakThermal=Math.max(peakThermal,heat);
        if (limited) throttled++;
    }
    String report(String mode,long time) {
        long ms=elapsed+(opened<0 ? 0 : Math.max(0,time-opened));
        String rates=frames==0 ? "No usable frames" : String.format(Locale.ROOT,
                "%.1f fps · %d%% detected\nAnalysis to UI  %d ms mean · %d ms max",
                frames*1000.0/Math.max(1,ms),Math.round(100.0*detected/frames),totalAge/frames,worst);
        return mode+"  ·  "+ms/1000+" s camera session\n"+rates+"\n"+frames+" frames · "+late+" too late\n"+
                gaps+" tracking gaps · "+retries+" camera retries\nPeak thermal status "+peakThermal+
                " · "+throttled+" paced frames\n"+
                (frames==0 ? "Check camera access and retry." :
                 peakThermal>=3 ? "Pause and let the phone cool." :
                 late>0 || totalAge/frames>100 ? "Try Hand mode alone and close busy apps." :
                 detected*10<frames*7 ? "Try steady lighting and keep the target in view." :
                 "Try a short practice run to check aim.");
    }

    /** Balanced mode reserves idle time after sustained high inference cost. */
    static final class Pace {
        private double mean;
        private int samples;
        private boolean busy;
        void record(long cost) {
            double sample=Math.min(250,Math.max(1,cost));
            mean=samples++==0 ? sample : mean*.875+sample*.125;
            if (samples>=8 && mean>58) busy=true;
            else if (mean<42) busy=false;
        }
        int interval(SessionOptions.Speed speed,long away,int heat) {
            int floor=speed.interval(away,heat);
            return speed==SessionOptions.Speed.BALANCED && busy
                    ? Math.max(floor,Math.min(175,(int)Math.ceil(mean*1.18))) : floor;
        }
    }
}
