package com.aura.touchless;

import java.util.Set;
import static com.aura.touchless.Motion.Action.*;
import static com.aura.touchless.Motion.Mode.*;
import static com.aura.touchless.Signals.Pose.*;
import org.junit.Test;

/** JVM tests for the control rules. Uses synthetic measurements only. */
public final class ControlTest {
    private static void check(boolean pass) {
        if (!pass) throw new AssertionError();
    }
    private static void eq(Object actual, Object expected) {
        if (!expected.equals(actual)) throw new AssertionError("Expected "+expected+" got "+actual);
    }
    private static Signals.Hand pose(Signals.Pose p,float gap) {
        return new Signals.Hand(.5f,.5f,gap,p);
    }
    private static Signals.Eyes gaze(float x,float y) {
        return new Signals.Eyes(x,y,.30f,.30f);
    }
    private static final Signals.Hand OPEN=pose(POINT,.75f), CLOSE=pose(POINT,.18f);
    private static final Signals.Eyes CENTER=gaze(0,0), WINK=new Signals.Eyes(0,0,.06f,.29f),
            SHUT=new Signals.Eyes(0,0,.06f,.06f);
    private static final Calibration CAL=Calibration.decode("0,0,-0.15,0.01,0.02,0.1,0.30,0.30");

    private Motion warm(Motion.Mode mode) {
        Motion m=new Motion(mode,mode==HAND ? null : CAL);
        for (int t=0;t<600;t+=100) eq(m.update(t,OPEN,CENTER).action,NONE);
        return m;
    }

    @Test public void pinchOneShotThenRelease() {
        Motion m=warm(HAND);
        eq(m.update(600,CLOSE,null).action,NONE);
        eq(m.update(700,CLOSE,null).action,TAP);
        for (int t=800;t<=2100;t+=100) eq(m.update(t,CLOSE,null).action,NONE);
        m.update(2200,OPEN,null);
        m.update(2300,CLOSE,null);
        eq(m.update(2400,CLOSE,null).action,TAP);
    }
    @Test public void curledPinchCannotBecomeHome() {
        Motion m=warm(HAND);
        m.update(600,CLOSE,null);
        eq(m.update(700,CLOSE,null).action,TAP);
        for (int t=800;t<2800;t+=100) eq(m.update(t,pose(FIST,.2f),null).action,NONE);
    }
    @Test public void noPinchAtStartup() {
        Motion m=new Motion(HAND,null);
        for (int t=0;t<1800;t+=100) eq(m.update(t,CLOSE,null).action,NONE);
    }
    @Test public void noDoubleFireDuringCooldown() {
        Motion m=warm(HAND);
        m.update(600,CLOSE,null); eq(m.update(700,CLOSE,null).action,TAP);
        m.update(800,OPEN,null); m.update(900,CLOSE,null);
        eq(m.update(1000,CLOSE,null).action,NONE);
        eq(m.update(1400,CLOSE,null).action,NONE);
    }
    @Test public void lossResetsPinch() {
        Motion m=warm(HAND);
        m.update(600,CLOSE,null);
        check(!m.update(700,null,null).visible);
        for (int i=800;i<2000;i+=100) eq(m.update(i,CLOSE,null).action,NONE);
    }
    @Test public void staleFrameAndWindowReset() {
        Motion m=warm(HAND); m.update(600,CLOSE,null);
        eq(m.update(1200,CLOSE,null).action,NONE);
        m.update(1600,OPEN,null); m.update(1750,CLOSE,null); m.reset();
        eq(m.update(1850,CLOSE,null).action,NONE);
    }
    @Test public void twoFingerDirections() {
        Motion.Action[] actions={DOWN,UP,BACK,RECENTS};
        float[][] positions={{.5f,.3f},{.5f,.7f},{.25f,.5f},{.75f,.5f}};
        for (int i=0;i<actions.length;i++) {
            Motion m=warm(HAND);
            m.update(600,pose(TWO,.8f),null);
            var moved=new Signals.Hand(positions[i][0],positions[i][1],.8f,TWO);
            eq(m.update(760,moved,null).action,actions[i]);
            for (int t=900;t<1900;t+=100) eq(m.update(t,moved,null).action,NONE);
        }
    }
    @Test public void spreadZoomDistinguishesSwipe() {
        for (boolean outward:new boolean[]{true,false}) {
            Motion m=warm(HAND);
            m.update(600,new Signals.Hand(.5f,.5f,.7f,TWO,outward ? .19f : .79f),null);
            var end=new Signals.Hand(.5f,.5f,.7f,TWO,outward ? .79f : .19f);
            eq(m.update(800,end,null).action,outward ? ZOOM_IN : ZOOM_OUT);
            eq(m.update(900,end,null).action,NONE);
        }
        Motion m=warm(HAND);
        m.update(600,new Signals.Hand(.5f,.5f,.7f,TWO,.1f),null);
        eq(m.update(800,new Signals.Hand(.5f,.3f,.7f,TWO,.7f),null).action,DOWN);
    }
    @Test public void intentionalHoldOnly() {
        for (var pose:new Signals.Pose[]{FIST,PALM}) {
            Motion m=new Motion(HAND,null,true);
            int events=0;
            for (int t=600;t<3500;t+=100) {
                var result=m.update(t,pose(pose,.8f),null);
                if (result.action!=NONE) {
                    eq(result.action,pose==FIST ? HOME : PAUSE);
                    check(t-600>=(pose==FIST ? 850 : 2200));
                    events++;
                }
            }
            eq(events,1);
        }
    }
    @Test public void calibratedAxesAndRoundTrip() {
        var fit=new Calibration.Fit();
        for (long t=0;t<20000 && fit.step<Calibration.TARGETS.length;t+=75) {
            var target=Calibration.TARGETS[fit.step];
            float u=target[0]-.5f, v=target[1]-.5f;
            fit.add(gaze(-.15f*u+.02f*v,.01f*u+.1f*v),t);
        }
        var cal=Calibration.decode(fit.result().encode());
        check(Math.abs(cal.x(gaze(-.06f,.004f))-.9)<.002);
        check(Math.abs(cal.y(gaze(-.06f,.004f))-.5)<.002);
    }
    @Test public void rejectsDegenerateCalibration() {
        var fit=new Calibration.Fit();
        for (int t=0;t<20000;t+=60) fit.add(CENTER,t);
        check(fit.result()==null && Calibration.decode("bad")==null);
        check(Calibration.decode("0,0,0,0,0,0,0.3,0.3")==null);
        check(Calibration.decode("NaN,0,0.1,0,0,0.2,0.3,0.3")==null);
    }
    @Test public void winkTapOnReleaseOnly() {
        Motion m=warm(EYES);
        for (int t=600;t<1200;t+=100) eq(m.update(t,null,WINK).action,NONE);
        eq(m.update(1200,null,CENTER).action,TAP);
        eq(m.update(1300,null,CENTER).action,NONE);
    }
    @Test public void naturalBlinkDoesNotTap() {
        Motion m=warm(EYES);
        m.update(600,null,WINK); eq(m.update(780,null,CENTER).action,NONE);
        m.update(880,null,SHUT); m.update(980,null,WINK);
        eq(m.update(1080,null,CENTER).action,NONE);
        for (int t=1200;t<2700;t+=100) eq(m.update(t,null,WINK).action,NONE);
        eq(m.update(2700,null,CENTER).action,NONE);
    }
    @Test public void bothEyesClosedPauses() {
        var m=new Motion(EYES,CAL,true);
        m.update(400,null,CENTER);
        for (int t=600;t<2800;t+=100) eq(m.update(t,null,SHUT).action,NONE);
        eq(m.update(2800,null,SHUT).action,PAUSE);
    }
    @Test public void hybridRequiresEyesAndFreshHand() {
        var m=warm(HYBRID);
        m.update(600,CLOSE,CENTER);
        check(!m.update(700,CLOSE,null).visible);
        for (int t=800;t<1800;t+=100) eq(m.update(t,CLOSE,CENTER).action,NONE);
        m.update(1800,OPEN,CENTER); m.update(1900,CLOSE,CENTER);
        eq(m.update(2000,CLOSE,CENTER).action,TAP);
        m.update(2100,null,CENTER);
        eq(m.update(2400,CLOSE,CENTER).action,NONE);
    }
    @Test public void onlyApprovedPackages() {
        var apps=Set.of("a.reader","com.android.settings","com.android.systemui","android","some.bank");
        check(Guard.allowed("a.reader",apps,false));
        check(!Guard.allowed("a.reader",apps,true));
        for (String x:new String[]{null,"other","android","some.bank","com.android.systemui",
                "com.android.settings","com.google.android.permissioncontroller"}) check(!Guard.allowed(x,apps,false));
    }
    @Test public void voiceCommandsAreExact() {
        eq(Motion.spoken(" Go HOME. "),HOME);
        eq(Motion.spoken("go back"),BACK);
        eq(Motion.spoken("recent apps"),RECENTS);
        eq(Motion.spoken("scroll down"),DOWN);
        eq(Motion.spoken("scroll up"),UP);
        eq(Motion.spoken("stop"),STOP);
        eq(Motion.spoken("zoom in"),ZOOM_IN);
        eq(Motion.spoken("zoom out"),ZOOM_OUT);
        eq(Motion.spoken("pause tracking"),PAUSE);
        eq(Motion.spoken("tap"),NONE);
        eq(Motion.spoken("don't go home"),NONE);
        eq(Motion.spoken(null),NONE);
    }
    @Test public void handScaleAndAspect() {
        float[] p=new float[42];
        p[2*9+1]=.4f; p[2*5]=.1f; p[2*5+1]=.4f;
        p[2*6]=.1f; p[2*6+1]=.6f; p[2*8]=.1f; p[2*8+1]=.92f;
        p[2*4]=.15f; p[2*4+1]=.92f;
        var a=Signals.hand(p,2);
        eq(a.pose,POINT);
        check(Math.abs(a.x-.9)<.001 && Math.abs(a.y-.46)<.001);
        for (int i=0;i<p.length;i++) p[i]*=.5f;
        check(Math.abs(Signals.hand(p,2).gap-a.gap)<.001);
        check(Signals.hand(new float[42],1)==null);
    }
    @Test public void eyeLandmarkGeometry() {
        float[] p=new float[956];
        for (int[] ids:new int[][]{{33,133,468,159,145},{362,263,473,386,374}}) {
            p[ids[1]*2]=.1f;
            p[ids[2]*2]=.06f;
            p[ids[4]*2+1]=.03f;
        }
        var e=Signals.eyes(p);
        check(e.usable() && Math.abs(e.x-.1f)<.001 && Math.abs(e.right-.3f)<.001);
        check(Signals.eyes(new float[900])==null);
    }
    @Test public void palmAndBlinkNeverPauseByDefault() {
        Motion hand=warm(HAND), eyes=warm(EYES);
        for (int t=600;t<70000;t+=100) {
            eq(hand.update(t,pose(PALM,.9f),null).action,NONE);
            eq(eyes.update(t,null,SHUT).action,NONE);
        }
    }
    @Test public void gestureNotConsumedDuringStartup() {
        Motion m=new Motion(HAND,null);
        m.update(0,pose(TWO,.7f),null);
        var moved=new Signals.Hand(.5f,.42f,.7f,TWO);
        eq(m.update(120,moved,null).action,NONE);
        eq(m.update(230,moved,null).action,DOWN);
        eq(m.update(320,moved,null).action,NONE);
    }
    @Test public void shorterSwipeWithOneUnclearFrame() {
        Motion m=warm(HAND);
        m.update(600,pose(TWO,.3f),null);
        m.update(650,pose(OTHER,.32f),null);
        eq(m.update(720,new Signals.Hand(.37f,.52f,.3f,TWO),null).action,BACK);
    }
    @Test public void slightHandShakeDoesNotScroll() {
        Motion m=warm(HAND);
        for (int t=600;t<1800;t+=60) {
            var sample=new Signals.Hand(.5f,.5f+(t%120==0 ? .014f : -.012f),.3f,TWO);
            eq(m.update(t,sample,null).action,NONE);
        }
    }
    @Test public void repeatedWindowEventDoesNotStarveGestures() {
        Guard.Focus focus=new Guard.Focus();
        var apps=Set.of("simple.reader");
        check(focus.update("simple.reader",10,100,apps));
        for (int t=150;t<1500;t+=50) {
            check(!focus.update("simple.reader",10,t,apps));
            if (t>=350) check(focus.ready(t));
        }
        check(focus.update("simple.reader",11,1510,apps));
        check(!focus.ready(1560));
        check(focus.update("com.android.systemui",12,1800,apps));
        check(!focus.ready(5000));
    }
    @Test public void framesTakenBeforeNewWindowSettlesCannotArmGestures() {
        Guard.Focus focus=new Guard.Focus();
        var apps=Set.of("simple.reader");
        focus.update("simple.reader",1,0,apps);
        check(focus.ready(500));
        focus.update("simple.reader",2,600,apps);
        check(!focus.ready(590));
        check(!focus.ready(805));
        check(focus.ready(860));
        check(!focus.ready(805)); // Older frame delivered late
    }
    @Test public void noAutoShutdownWhileFramesFlow() {
        StreamWatch watch=new StreamWatch();
        watch.begin(0);
        for (int t=100;t<600000;t+=100) {
            watch.frame(t);
            eq(watch.check(t),StreamWatch.Decision.OK);
        }
    }
    @Test public void stallClearsInputAndRetries() {
        StreamWatch watch=new StreamWatch();
        watch.begin(0); watch.frame(50);
        eq(watch.check(800),StreamWatch.Decision.CLEAR);
        eq(watch.check(5100),StreamWatch.Decision.CLEAR);
        eq(watch.check(5800),StreamWatch.Decision.RETRY);
        for (int t=6000;t<13000;t+=100) watch.frame(t);
        eq(watch.attempts(),0);
        eq(watch.check(13000),StreamWatch.Decision.OK);
    }
    @Test public void retriesAreBounded() {
        StreamWatch watch=new StreamWatch();
        watch.begin(0);
        int[] backoff={700,1700,3500};
        int t=10;
        for (int wait:backoff) {
            watch.fail(t);
            eq(watch.check(t+wait-1),StreamWatch.Decision.CLEAR);
            eq(watch.check(t+wait),StreamWatch.Decision.RETRY);
            t+=wait+20;
        }
        watch.fail(t);
        eq(watch.check(t),StreamWatch.Decision.PAUSE);
    }
    @Test public void handPointerMovesFastAndSuppressesTinyJitter() {
        var m=warm(HAND);
        var point=m.update(535,new Signals.Hand(.80f,.5f,.9f,POINT),null);
        check(point.x>.83f && point.x<=.91f);
        m.update(620,OPEN,null); m.update(720,OPEN,null); m.update(820,OPEN,null);
        var still=m.update(865,OPEN,null);
        var shake=m.update(910,new Signals.Hand(.5005f,.5f,.75f,POINT),null);
        check(Math.abs(shake.x-still.x)<.001f);
    }
    @Test public void isolatedGazeSpikeIgnored() {
        var m=warm(EYES);
        var p=m.update(560,null,gaze(-.06f,.004f));
        check(Math.abs(p.x-.5f)<.001f);
        var next=m.update(620,null,CENTER);
        check(Math.abs(next.x-.5f)<.001f);
    }
    @Test public void asymmetricCalibrationKeepsAllTargetsReachable() {
        var fit=new Calibration.Fit();
        var points=new Signals.Eyes[]{CENTER,gaze(.035f,0),gaze(-.075f,0),
                gaze(0,-.03f),gaze(0,.055f),CENTER};
        for (int t=0;t<20000 && fit.step<points.length;t+=60) fit.add(points[fit.step],t);
        var c=fit.result();
        check(c!=null);
        for (int i=0;i<points.length;i++) {
            check(Math.abs(c.x(points[i])-Calibration.TARGETS[i][0])<.002f);
            check(Math.abs(c.y(points[i])-Calibration.TARGETS[i][1])<.002f);
        }
    }
    @Test public void driftRejectedBeforeSaving() {
        var fit=new Calibration.Fit();
        var points=new Signals.Eyes[]{CENTER,gaze(.06f,0),gaze(-.06f,0),
                gaze(0,-.04f),gaze(0,.04f),gaze(.06f,0)};
        for (int t=0;t<20000 && fit.step<points.length;t+=60) fit.add(points[fit.step],t);
        check(fit.result()==null && fit.problem.contains("Center"));
    }
    @Test public void manualCenterCorrectsOffset() {
        var center=new Calibration.Center();
        var eye=gaze(.015f,-.004f);
        for (int t=0;t<5000;t+=60) if (center.add(eye,t)) break;
        var cal=center.apply(CAL);
        check(cal!=null && Math.abs(cal.x(eye)-.5f)<.001f && Math.abs(cal.y(eye)-.5f)<.001f);
    }
    @Test public void centerRestartsAfterFaceLeavesView() {
        var center=new Calibration.Center();
        for (int t=0;t<=1200;t+=60) check(!center.add(gaze(.07f,0),t));
        check(center.count>0);
        check(!center.add(null,1900));
        check(center.count==0);
        boolean done=false;
        for (int t=2100;t<=5200 && !done;t+=60) done=center.add(CENTER,t);
        check(done);
        var cal=center.apply(CAL);
        check(cal!=null && Math.abs(cal.x(CENTER)-.5f)<.001f);
    }
    @Test public void calibrationSurvivesOneBlink() {
        var fit=new Calibration.Fit();
        for (int t=0;t<1200;t+=80) fit.add(CENTER,t);
        int before=fit.count;
        fit.add(SHUT,1200); fit.add(CENTER,1280);
        check(before>0 && fit.count==before+1);
    }

    @Test public void parkedPointerKeepsAimButForgetsClick() {
        var pointer=new CursorState();
        var engine=warm(HAND);
        var point=new Signals.Hand(.66f,.32f,.7f,POINT);
        pointer.update(engine.update(600,point,null));
        float x=pointer.x, y=pointer.y;
        check(x>.6f && y<.4f && pointer.shown() && !pointer.parked());
        engine.update(700,CLOSE,null);
        pointer.update(engine.update(800,CLOSE,null));
        check(pointer.canTap());
        for (int t=900;t<12000;t+=100) {
            pointer.update(engine.update(t,null,null));
            check(pointer.parked() && !pointer.canTap() && pointer.live()==null);
            check(pointer.x==x && pointer.y==y);
        }
        pointer.update(engine.update(12000,CLOSE,null));
        check(!pointer.parked() && !pointer.canTap());
        pointer.update(engine.update(12100,OPEN,null));
        check(pointer.live()!=null && Math.abs(pointer.x-.5f)<.01f);
    }
    @Test public void repeatedEyeLossCannotReplayWink() {
        var pointer=new CursorState();
        var engine=warm(EYES);
        pointer.update(engine.update(600,null,CENTER));
        for (int t=700;t<6000;t+=300) {
            pointer.update(engine.update(t,null,WINK));
            pointer.update(engine.update(t+100,null,null));
            check(pointer.parked() && !pointer.canTap());
            pointer.update(engine.update(t+200,null,CENTER));
            check(!pointer.parked() && !pointer.canTap());
        }
    }
    @Test public void parkedPointerClearsAtSessionBoundary() {
        var pointer=new CursorState();
        check(!pointer.shown());
        pointer.update(warm(HAND).update(600,new Signals.Hand(.7f,.3f,.8f,POINT),null));
        pointer.park();
        check(pointer.parked() && pointer.live()==null && !pointer.canTap());
        pointer.update(null);
        check(!pointer.shown() && !pointer.parked() && !pointer.canTap());
        pointer.park();
        check(pointer.x==.5f && pointer.y==.5f);
    }
    private Motion.Output at(int percent,float x,float y) {
        var engine=new Motion(HAND,null);
        engine.sensitivity(percent);
        return engine.update(0,new Signals.Hand(.13f+x*.74f,.12f+y*.76f,.8f,POINT),null);
    }
    @Test public void sensitivityKeepsAllEdgesReachable() {
        for (int percent=50;percent<=200;percent+=5) {
            var a=at(percent,0,1);
            var b=at(percent,1,0);
            var c=at(percent,.5f,.5f);
            check(a.x<.001f && a.y>.999f && b.x>.999f && b.y<.001f);
            check(Math.abs(c.x-.5f)<.001f && Math.abs(c.y-.5f)<.001f);
            float prior=0;
            for (int i=0;i<=100;i++) {
                var p=at(percent,i/100f,.5f);
                check(p.x>=prior && p.x>=0 && p.x<=1);
                prior=p.x;
            }
        }
    }
    @Test public void sensitivityMovesHandAndBothEyeModes() {
        var fine=at(50,.6f,.4f); var normal=at(100,.6f,.4f); var fast=at(200,.6f,.4f);
        check(fine.x<normal.x && normal.x<fast.x && fine.y>normal.y && normal.y>fast.y);
        check(Math.abs(normal.x-.6f)<.001f && Math.abs(fast.x-.7f)<.001f);
        check(at(0,.6f,.4f).x==fine.x && at(999,.6f,.4f).x==fast.x);
        for (var mode:new Motion.Mode[]{EYES,HYBRID}) {
            var engine=new Motion(mode,CAL);
            var eye=gaze(-.015f,.001f);
            float baseline=engine.update(0,null,eye).x;
            engine.sensitivity(150);
            check(engine.update(100,null,eye).x>baseline+.04f);
        }
    }
    @Test public void sensitivityChangeDisarmsPinchWithoutChangingSwipes() {
        var m=warm(HAND);
        m.update(600,CLOSE,null);
        m.sensitivity(180);
        for (int t=700;t<1200;t+=100) eq(m.update(t,CLOSE,null).action,NONE);
        for (int gain:new int[]{50,100,200}) {
            m=new Motion(HAND,null);
            m.sensitivity(gain);
            for (int t=0;t<=400;t+=100) m.update(t,OPEN,null);
            m.update(500,pose(TWO,.8f),null);
            eq(m.update(620,new Signals.Hand(.33f,.5f,.8f,TWO),null).action,BACK);
        }
    }

    @Test public void verticalScrollRepeatsOnlyWhileHeld() {
        for (int sign:new int[]{-1,1}) {
            var engine=warm(HAND);
            engine.options.continuous=true;
            var moved=new Signals.Hand(.5f,.5f+sign*.14f,.8f,TWO);
            engine.update(600,pose(TWO,.8f),null);
            eq(engine.update(750,moved,null).action,sign<0 ? DOWN : UP);
            for (int t=850;t<1700;t+=100) eq(engine.update(t,moved,null).action,NONE);
            eq(engine.update(1700,moved,null).action,sign<0 ? DOWN : UP);
            for (int t=1800;t<2400;t+=100) eq(engine.update(t,moved,null).action,NONE);
            eq(engine.update(2400,moved,null).action,sign<0 ? DOWN : UP);
            engine.update(2500,null,null);
            for (int t=2600;t<4400;t+=100) eq(engine.update(t,moved,null).action,NONE);
        }
    }
    @Test public void returningToNeutralStopsScroll() {
        var m=warm(HAND);
        m.options.continuous=true;
        m.update(600,pose(TWO,.8f),null);
        var up=new Signals.Hand(.5f,.36f,.8f,TWO);
        eq(m.update(720,up,null).action,DOWN);
        m.update(820,pose(TWO,.8f),null);
        for (int t=900;t<=3000;t+=100) eq(m.update(t,up,null).action,NONE);
    }
    @Test public void horizontalRemapNeverAutoRepeats() {
        var m=warm(HAND);
        m.options.continuous=true;
        m.options.assign(SessionOptions.Shortcut.LEFT,"UP");
        var left=new Signals.Hand(.25f,.5f,.8f,TWO);
        m.update(600,pose(TWO,.8f),null);
        eq(m.update(710,left,null).action,UP);
        for (int t=810;t<=3000;t+=100) eq(m.update(t,left,null).action,NONE);
        m.options.assign(SessionOptions.Shortcut.LEFT,"TAP");
        eq(m.options.get(SessionOptions.Shortcut.LEFT),BACK);
        m.options.assign(SessionOptions.Shortcut.FIST,"NONE");
        for(int t=3100;t<=5100;t+=100) eq(m.update(t,pose(FIST,.7f),null).action,NONE);
    }
    @Test public void detectorRequiresPriorTrackingAndCooldown() {
        var d=new SessionOptions.ReturnDetector();
        check(!d.update(false,0) && !d.update(true,3000));
        check(!d.update(false,3500) && !d.update(true,3700));
        check(!d.update(false,4000) && d.update(true,6000));
        check(!d.update(false,6200) && !d.update(true,9800));
        d.update(false,29000); d.reset();
        check(!d.update(true,32000));
    }
    @Test public void rollingWindowDropsOldMeasurements() {
        var s=new SessionOptions.Stats();
        for(int i=0;i<30;i++) { s.add(true,50); s.add(false,30); }
        check(s.average()==40 && s.percent()==50);
        for(int i=0;i<60;i++) s.add(true,100);
        check(s.average()==100 && s.percent()==100);
    }
    @Test public void powerModesThrottleIdleAnalysis() {
        check(SessionOptions.Speed.FAST.interval(10000)==16);
        check(SessionOptions.Speed.SAVER.interval(0)==82);
        check(SessionOptions.Speed.SAVER.interval(3000)==170);
        check(SessionOptions.Speed.BALANCED.interval(3000)==100);
        check(SessionOptions.Speed.BALANCED.interval(0)==29);
    }
    @Test public void dragExpiresAndForgetsOrigin() {
        var drag=new Drag();
        drag.begin(1); drag.pick(100,200,6000);
        check(drag.picked() && drag.active(17000));
        check(!drag.active(18000) && !drag.picked() && drag.x==0);
        drag.begin(19000); drag.pick(150,200,20000); drag.clear();
        check(!drag.active(20500) && !drag.picked());
    }
    @Test public void hybridKeepsAimDuringClosingPinch() {
        var m=warm(HYBRID);
        m.update(600,CLOSE,gaze(-.04f,0));
        var o=m.update(700,CLOSE,gaze(-.04f,0));
        eq(o.action,TAP);
        check(Math.abs(o.x-.5f)<.001f);
    }

    @Test public void interruptedDropCannotBecomeTap() {
        var drag=new Drag();
        drag.begin(1000); drag.pick(11,20,1300); drag.cancel(2000);
        check(!drag.picked() && drag.suppressTap(2400));
        check(!drag.suppressTap(3000));
        drag.begin(4000); drag.cancel(4500);
        check(!drag.suppressTap(10000));
    }
    @Test public void fingertipShakeRejectedWithoutSlowingLargeSteps() {
        var m=new Motion(HAND,null);
        double sum=0;
        for (int i=0;i<120;i++) {
            float jitter=i<20 ? 0 : (i%2==0 ? -.006f : .006f);
            var out=m.update(i*33,new Signals.Hand(.5f+jitter,.5f,.9f,POINT),null);
            if (i>=20) sum+=Math.abs(out.x-.5);
        }
        check(sum/100<.001f);
        var right=new Signals.Hand(.796f,.5f,.9f,POINT);
        m.update(120*33,right,null);
        check(m.update(121*33,right,null).x>=.86f);
    }

    @Test public void longGapCannotConfirmPinchOrWink() {
        var h=warm(HAND);
        h.update(600,CLOSE,null);
        eq(h.update(990,CLOSE,null).action,NONE);
        var e=warm(EYES);
        e.update(600,null,WINK);
        e.update(800,null,WINK);
        eq(e.update(1170,null,CENTER).action,NONE);
    }
    @Test public void dwellRequiresMovementAndRelease() {
        var h=warm(HAND);
        h.options.dwell=true;
        for(int t=600;t<3000;t+=100) eq(h.update(t,OPEN,null).action,NONE);
        var p=new Signals.Hand(.7f,.5f,.8f,POINT);
        int clicks=0;
        for(int t=3000;t<8000;t+=100) if (h.update(t,p,null).action==TAP) clicks++;
        eq(clicks,1);
        for(int t=8000;t<10500;t+=100) if (h.update(t,OPEN,null).action==TAP) clicks++;
        eq(clicks,2);
    }
    @Test public void missingMeasurementCancelsDwell() {
        var m=new AimAssist();
        m.sample(0,.5f,.5f,true,false);
        for(int t=100;t<=1200;t+=100) eq(m.sample(t,.7f,.5f,true,false),NONE);
        for(int t=1700;t<=4000;t+=100) eq(m.sample(t,.7f,.5f,true,false),NONE);
    }
    @Test public void readingHasPriorityAndRequiresFreshAim() {
        for(int dir:new int[]{-1,1}) {
            var m=new AimAssist();
            m.sample(0,.5f,.5f,true,true);
            int count=0;
            for(int t=100;t<=3800;t+=100) {
                var act=m.sample(t,.5f,.5f+dir*.43f,true,true);
                if(act!=NONE) { eq(act,dir<0 ? UP : DOWN); count++; }
            }
            eq(count,2);
            for(int t=3900;t<6500;t+=100) eq(m.sample(t,.5f,.5f,false,true),NONE);
        }
    }
    @Test public void airMouseClutchAndReacquisitionDoNotMovePointer() {
        var m=new Motion(AIR,null);
        var p=m.update(0,OPEN,null);
        var right=m.update(100,new Signals.Hand(.59f,.5f,.8f,POINT),null);
        check(right.x>p.x);
        m.update(200,pose(PALM,.75f),null);
        var returned=m.update(300,OPEN,null);
        check(Math.abs(returned.x-right.x)<.001f);
        m.update(400,null,null);
        check(Math.abs(m.update(500,OPEN,null).x-right.x)<.001f);
    }
    @Test public void headSignalIsTranslationAndScaleInvariant() {
        float[] p=new float[956];
        p[66]=.2f; p[526]=.8f; p[266]=.35f; p[724]=.65f;
        p[2]=.54f; p[3]=.17f; p[145*2+1]=.05f; p[374*2+1]=.05f;
        var a=Signals.head(p);
        check(a!=null && a.usable());
        for(int i=0;i<p.length;i++) p[i]=p[i]*.7f+.1f;
        var b=Signals.head(p);
        check(Math.abs(a.x-b.x)<.001f && Math.abs(a.y-b.y)<.001f);
        p[2]+=.03f;
        check(Signals.head(p).x>b.x);
        check(Signals.head(new float[956])==null);
    }
    @Test public void headWinkAndNoTapOutsideBounds() {
        var h=warm(HEAD);
        for(int t=600;t<1200;t+=100) eq(h.update(t,null,WINK).action,NONE);
        eq(h.update(1200,null,CENTER).action,TAP);
        for(int t=1300;t<1900;t+=100) h.update(t,null,WINK);
        eq(h.update(1900,null,gaze(.5f,.5f)).action,NONE);
    }
    @Test public void personalPinchLearnsTwoDistinctPoses() {
        var trainer=new PinchModel.Trainer();
        for(int t=0;t<5000 && trainer.step<2;t+=50)
            trainer.add(trainer.step==0 ? pose(POINT,.70f) : pose(POINT,.09f),t);
        var model=trainer.fit();
        check(model!=null && model.close<.27f && model.release>model.close+.13f);
        var m=warm(HAND);
        m.options.pinch=model;
        for(int t=600;t<1000;t+=100) eq(m.update(t,pose(POINT,.25f),null).action,NONE);
        m.update(1000,pose(POINT,.1f),null);
        eq(m.update(1100,pose(POINT,.1f),null).action,TAP);
    }
    @Test public void ambiguousTrainingRejected() {
        var trainer=new PinchModel.Trainer();
        for(int t=0;t<5000 && trainer.step<2;t+=50)
            trainer.add(trainer.step==0 ? pose(POINT,.51f) : pose(POINT,.34f),t);
        check(trainer.step==2 && trainer.fit()==null);
    }
    @Test public void thermalLimitsAndReconnect() {
        check(SessionOptions.Speed.FAST.interval(0,0)==16);
        check(SessionOptions.Speed.FAST.interval(0,3)>=100);
        check(SessionOptions.Speed.SAVER.interval(3000,4)>=200);
        var w=new StreamWatch();
        w.begin(0); w.frame(100);
        eq(w.check(3500),StreamWatch.Decision.CLEAR);
        eq(w.check(4200),StreamWatch.Decision.RETRY);
        eq(w.check(12200),StreamWatch.Decision.CLEAR);
        eq(w.check(13900),StreamWatch.Decision.RETRY);
        w.frame(14100); eq(w.check(14200),StreamWatch.Decision.OK);
    }

    @Test public void slowInferenceDoesNotRestartACameraStillSendingFrames() {
        var watch=new StreamWatch();
        watch.begin(0); watch.frame(300);
        eq(watch.check(4000,330),StreamWatch.Decision.CLEAR);
        check(!watch.reconnecting());
        watch.frame(4200);
        eq(watch.check(4250),StreamWatch.Decision.OK);
        eq(watch.check(14200,4400),StreamWatch.Decision.CLEAR);
        check(watch.reconnecting());
    }

    @Test public void recoveredStreamSkipsUnnecessaryRebind() {
        var watch=new StreamWatch();
        watch.begin(0); watch.frame(30);
        eq(watch.check(3500),StreamWatch.Decision.CLEAR);
        check(watch.acceptsRecovery());
        watch.frame(3810);
        eq(watch.check(4200),StreamWatch.Decision.OK);
        eq(watch.attempts(),0);
        watch.fail(4300); watch.frame(4400);
        check(!watch.acceptsRecovery());
        eq(watch.check(5000),StreamWatch.Decision.RETRY);
    }

    @Test public void sustainedLoadAndRecoveryAffectOnlyBalancedPacing() {
        var pace=new Telemetry.Pace();
        for(int i=0;i<16;i++) pace.record(90);
        check(pace.interval(SessionOptions.Speed.BALANCED,0,0)>90);
        eq(pace.interval(SessionOptions.Speed.FAST,0,0),16);
        for(int i=0;i<30;i++) pace.record(15);
        eq(pace.interval(SessionOptions.Speed.BALANCED,0,0),29);
        eq(pace.interval(SessionOptions.Speed.BALANCED,0,4),200);
    }

    @Test public void reportOmitsPausedTimeAndCountsLossOnce() {
        Telemetry d=new Telemetry();
        d.begin(0); d.frame(100,21,true,1,false); d.frame(200,45,false,2,true);
        d.frame(300,24,false,1,false); d.late(); d.retry(); d.end(1000);
        d.begin(5000); d.end(6000);
        String report=d.report("HAND",9000);
        check(report.contains("2 s camera") && report.contains("33% detected") &&
                report.contains("30 ms mean") && report.contains("1 tracking gaps") &&
                report.contains("1 camera retries") && report.contains("1 too late"));
    }
    private Signals.Hand shape(float f) {
        var hand=pose(OTHER,.9f);
        hand.shape=new float[9];
        java.util.Arrays.fill(hand.shape,f);
        return hand;
    }
    @Test public void learnedPosesRejectSimilarSamplesAndCorruptData() {
        var t=new PoseBank.Trainer(0);
        for(int i=0;i<40;i++) t.add(shape(.84f+i%2*.02f),i*70);
        var bank=new PoseBank();
        check(t.fit(shape(.86f).shape)==null);
        bank.models[0]=PoseBank.decode(PoseBank.encode(t.fit(null)));
        eq(bank.match(shape(.88f)),0);
        eq(bank.match(OPEN),-1);
        eq(bank.match(shape(1.5f)),-1);
        bank.models[1]=shape(.87f).shape;
        eq(bank.match(shape(.86f)),-1);
        check(PoseBank.decode("NaN,1,1,1,1,1,1,1,1")==null);
    }
    @Test public void customHoldRequiresPointAndCannotRepeatOnLoss() {
        var m=new Motion(HAND,null);
        var h=shape(.9f);
        m.options.poses.models[0]=h.shape;
        m.options.assign(SessionOptions.Shortcut.SHAPE_A,"BACK");
        for(int t=0;t<1200;t+=100) eq(m.update(t,h,null).action,NONE);
        m.update(1200,OPEN,null);
        for(int t=1300;t<3000;t+=100) eq(m.update(t,h,null).action,t==2200 ? BACK : NONE);
        m.update(3000,null,null);
        for(int t=3100;t<4600;t+=100) eq(m.update(t,h,null).action,NONE);
    }
    @Test public void facialActionsNeedNeutralHoldAndRelease() {
        for(int s=0;s<2;s++) {
            var m=new Motion(EYES,CAL);
            m.options.assign(s==0 ? SessionOptions.Shortcut.SMILE : SessionOptions.Shortcut.BROW,"UP");
            var e=gaze(0,0);
            if(s==0) e.smile=.95f; else e.brow=.95f;
            for(int t=0;t<1000;t+=100) eq(m.update(t,null,e).action,NONE);
            for(int t=1000;t<1600;t+=100) m.update(t,null,CENTER);
            for(int t=1600;t<2500;t+=100) eq(m.update(t,null,e).action,NONE);
            eq(m.update(2500,null,CENTER).action,UP);
            eq(m.update(2600,null,CENTER).action,NONE);
        }
    }
    @Test public void ambiguousExpressionsAndBlinksCancel() {
        var m=warm(EYES);
        m.options.assign(SessionOptions.Shortcut.SMILE,"BACK");
        var e=gaze(0,0); e.smile=.94f; e.brow=.91f;
        for(int t=600;t<1200;t+=100) m.update(t,null,CENTER);
        for(int t=1200;t<2100;t+=100) m.update(t,null,e);
        eq(m.update(2100,null,CENTER).action,NONE);
        e.brow=0;
        for(int t=2200;t<3000;t+=100) m.update(t,null,e);
        m.update(3000,null,SHUT);
        eq(m.update(3100,null,CENTER).action,NONE);
    }
    @Test public void touchPlaneNeedsStableAimPushAndRetreat() {
        Motion m=warm(TOUCH);
        var forward=new Signals.Hand(.53f,.53f,.8f,POINT,0,.31f);
        eq(m.update(600,forward,null).action,NONE);
        var hit=m.update(700,forward,null);
        eq(hit.action,TAP);
        check(Math.abs(hit.x-.5f)<.001);
        for(int t=800;t<1800;t+=100) eq(m.update(t,forward,null).action,NONE);
        m.update(1800,null,null);
        eq(m.update(1900,forward,null).action,NONE);
        eq(m.update(2000,forward,null).action,NONE);
    }
    @Test public void scaleJumpWhileMovingCannotTap() {
        var m=warm(TOUCH);
        for(int t=600;t<1800;t+=100) eq(m.update(t,new Signals.Hand(.7f,.6f,.8f,POINT,0,.32f),null).action,NONE);
    }
    @Test public void eyeScrollToleratesDriftAndStopsInMiddle() {
        var a=new AimAssist();
        a.sample(0,.5f,.5f,false,true,true);
        int count=0;
        for(int t=100;t<2300;t+=100) {
            var action=a.sample(t,.5f,t%200==0 ? .77f : .83f,false,true,true);
            if(action!=NONE) { eq(action,DOWN); count++; }
        }
        eq(count,1);
        for(int t=2300;t<4500;t+=100) eq(a.sample(t,.5f,.5f,false,true,true),NONE);
    }
    @Test public void voiceTapNeedsFreshSteadyAimAndIsSingleUse() {
        eq(Motion.spoken("Tap here."),TAP);
        eq(Motion.spoken("Do not click here"),NONE);
        var a=new IntentGate.VoiceAim();
        for(int t=0;t<=400;t+=100) a.sample(t,.5f,.5f,true);
        eq(a.tap(500).action,TAP); check(a.tap(510)==null);
        for(int t=600;t<=1100;t+=100) a.sample(t,.5f,.5f,true);
        check(a.tap(1600)==null);
        for(int t=1700;t<2300;t+=100) a.sample(t,.5f,.5f,true);
        a.sample(2300,.1f,.2f,true); check(a.tap(2350)==null);
    }
    @Test public void handReachRequiresSeparatedCorners() {
        Reach.Trainer t=new Reach.Trainer();
        for(int i=0;i<25;i++) t.add(new Signals.Hand(.23f,.20f,.8f,POINT),i*80);
        check(t.step==1 && t.result()==null);
        for(int i=25;i<55;i++) t.add(new Signals.Hand(.75f,.8f,.8f,POINT),i*80);
        Reach r=Reach.decode(t.result().encode());
        check(Math.abs(r.x(.49f)-.5f)<.001 && r.y(.8f)==1);
        check(Reach.decode("0,0,0.1,0.9")==Reach.DEFAULT);
    }
    @Test public void missedFramesCancelGestureWithoutLateFire() {
        Motion m=warm(HAND);
        eq(m.update(600,CLOSE,null).action,NONE);
        for(int t=900;t<=1800;t+=100) eq(m.update(t,CLOSE,null).action,NONE);
    }
    @Test public void constrainedTaskGrammarAndDraft() {
        var plan=Plan.parse("Please tap Search then type Hello World");
        eq(plan.steps.size(),2); eq(plan.steps.get(1).text,"Hello World");
        eq(Plan.parse("Search for SQL").steps.size(),2);
        eq(Plan.parse("neeche jao phir screen padho").steps.get(1).kind,Plan.Kind.READ);
        eq(Plan.parse("Scroll up then scroll down then tap Library then read screen").steps.size(),4);
    }
    @Test public void unsupportedPlansCannotPartiallyExecute() {
        for(String s:new String[]{"Tap Send","tap Pay","tap Delete","tap Home then type password",
                "Tap Search then type 123456","type draft then tap Search","tap Search\nthen type word",
                "click Search now","scroll up then scroll up then scroll up then scroll up then read screen",
                "read screen then scroll down","Search for ","tap Search then delete","type abc\u202edef"}) check(Plan.parse(s)==null);
    }
    @Test public void sensitiveSurfaceAndAppChecks() {
        check(!Plan.allowedTarget("com.bank.secret") && !Plan.allowedTarget("com.foo.vault"));
        check(Plan.allowedTarget("dev.aura.controltest"));
        check(Plan.sensitive("Enter your PIN") && Plan.sensitive("Verify OTP"));
        check(!Plan.sensitive("Library"));
        check(Plan.matchesLabel("search","SEARCH",null));
        check(!Plan.matchesLabel("search","Search","Send"));
    }
    @Test public void holdThenAwayOnlyAfterFirstMeasurement() {
        var a=new FrameTuning.Absence();
        check(!a.pause(0,false) && !a.pause(30000,false));
        check(!a.pause(30500,true) && !a.pause(31000,false) && !a.pause(45000,false));
        check(a.pause(46000,false));
        a.reset(); check(!a.pause(80000,false));
    }
    @Test public void predictionIsBoundedAndCancelledByReversals() {
        var f=new FrameTuning();
        f.predict(.5f,.5f,.46f,.5f,30); eq(f.x,.5f);
        f.predict(.54f,.5f,.5f,.5f,30);
        check(f.x>.54f && f.x<.562f);
        f.predict(.5f,.5f,.54f,.5f,30); eq(f.x,.5f);
        f.predict(.46f,.5f,.5f,.5f,150); eq(f.x,.46f);
        f.reset(); f.predict(.36f,.5f,.46f,.5f,30); eq(f.x,.36f);
        eq(FrameTuning.boost(185),1f); check(FrameTuning.boost(20)<=1.55f && FrameTuning.boost(20)>1);
    }
    @Test public void distinctVoiceAndGestureActions() {
        eq(Motion.spoken("volume up"),LOUDER); eq(Motion.spoken("open favorite"),FAVORITE);
        eq(Motion.spoken("dimmer"),DIMMER); eq(Motion.spoken("don't open favorite"),NONE);
        var m=warm(HAND);
        m.options.assign(SessionOptions.Shortcut.LEFT,"PAD_A");
        m.update(600,pose(TWO,.8f),null);
        eq(m.update(750,new Signals.Hand(.23f,.5f,.8f,TWO),null).action,PAD_A);
        eq(m.update(950,new Signals.Hand(.19f,.5f,.8f,TWO),null).action,NONE);
    }
}
