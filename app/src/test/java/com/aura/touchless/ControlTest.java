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
            Motion m=warm(HAND);
            int events=0;
            for (int t=600;t<3500;t+=100) {
                var result=m.update(t,pose(pose,.8f),null);
                if (result.action!=NONE) {
                    eq(result.action,pose==FIST ? HOME : PAUSE);
                    check(t-600>=(pose==FIST ? 1300 : 1100));
                    events++;
                }
            }
            eq(events,1);
        }
    }
    @Test public void calibratedAxesAndRoundTrip() {
        var fit=new Calibration.Fit();
        for (long t=0;t<20000 && fit.step<5;t+=75) {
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
        var m=warm(EYES);
        for (int t=600;t<2600;t+=100) eq(m.update(t,null,SHUT).action,NONE);
        eq(m.update(2600,null,SHUT).action,PAUSE);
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
}
