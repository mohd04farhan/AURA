package com.aura.touchless;

import android.Manifest;
import android.app.UiAutomation;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.SystemClock;
import android.os.ResultReceiver;
import android.os.Bundle;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicInteger;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.mediapipe.framework.image.BitmapImageBuilder;
import com.google.mediapipe.tasks.core.BaseOptions;
import com.google.mediapipe.tasks.vision.core.RunningMode;
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker;
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class DeviceTest {
    private final Context app=InstrumentationRegistry.getInstrumentation().getTargetContext();

    @Test public void dashboardOpensIdle() {
        try (var activity=ActivityScenario.launch(MainActivity.class)) {
            activity.onActivity(a -> {
                assertNull(TrackingService.live);
                assertNotNull(a.findViewById(android.R.id.content));
                assertEquals("com.aura.touchless.v21",a.getPackageName());
            });
        }
    }

    @Test public void packagedPermissionBoundary() throws Exception {
        var info=app.getPackageManager().getPackageInfo(app.getPackageName(),PackageManager.GET_PERMISSIONS);
        var permissions=Arrays.asList(info.requestedPermissions);
        assertFalse(permissions.contains(Manifest.permission.INTERNET));
        assertFalse(permissions.contains(Manifest.permission.SYSTEM_ALERT_WINDOW));
        assertTrue(permissions.contains(Manifest.permission.CAMERA));
    }

    @Test public void realModelsAcceptBlankFrame() {
        var image=new BitmapImageBuilder(Bitmap.createBitmap(320,240,Bitmap.Config.ARGB_8888)).build();
        try {
            var hand=HandLandmarker.createFromOptions(app,HandLandmarker.HandLandmarkerOptions.builder()
                    .setBaseOptions(BaseOptions.builder().setModelAssetPath("hand_landmarker.task").build())
                    .setRunningMode(RunningMode.VIDEO).build());
            try { assertTrue(hand.detectForVideo(image,100).landmarks().isEmpty()); }
            finally { hand.close(); }
            var face=FaceLandmarker.createFromOptions(app,FaceLandmarker.FaceLandmarkerOptions.builder()
                    .setBaseOptions(BaseOptions.builder().setModelAssetPath("face_landmarker.task").build())
                    .setRunningMode(RunningMode.VIDEO).build());
            try { assertTrue(face.detectForVideo(image,100).faceLandmarks().isEmpty()); }
            finally { face.close(); }
        } finally { image.close(); }
    }

    private Bitmap photo(String name) throws Exception {
        var assets=InstrumentationRegistry.getInstrumentation().getContext().getAssets();
        try (var in=assets.open(name+".jpg")) {
            Bitmap bitmap=BitmapFactory.decodeStream(in);
            assertNotNull(bitmap);
            return bitmap;
        }
    }

    @Test public void knownImagesExercisePoseAndIrisGeometry() throws Exception {
        var hand=HandLandmarker.createFromOptions(app,HandLandmarker.HandLandmarkerOptions.builder()
                .setBaseOptions(BaseOptions.builder().setModelAssetPath("hand_landmarker.task").build())
                .setNumHands(1).setRunningMode(RunningMode.IMAGE).build());
        try {
            String[] names={"pointing_up","victory","fist"};
            Signals.Pose[] poses={Signals.Pose.POINT,Signals.Pose.TWO,Signals.Pose.FIST};
            for (int i=0;i<names.length;i++) {
                Bitmap b=photo(names[i]);
                float aspect=(float)b.getHeight()/b.getWidth();
                var image=new BitmapImageBuilder(b).build();
                try {
                    var detections=hand.detect(image).landmarks();
                    assertFalse(names[i],detections.isEmpty());
                    var result=Signals.hand(Vision.coords(detections.get(0),aspect),aspect);
                    assertNotNull(result);
                    android.util.Log.i("AuraDeviceTest",names[i]+" -> "+result.pose);
                    assertEquals(names[i],poses[i],result.pose);
                } finally { image.close(); }
            }
        } finally { hand.close(); }
        var face=FaceLandmarker.createFromOptions(app,FaceLandmarker.FaceLandmarkerOptions.builder()
                .setBaseOptions(BaseOptions.builder().setModelAssetPath("face_landmarker.task").build())
                .setNumFaces(1).setRunningMode(RunningMode.IMAGE).build());
        Bitmap b=photo("portrait");
        float aspect=(float)b.getHeight()/b.getWidth();
        var image=new BitmapImageBuilder(b).build();
        try {
            var detections=face.detect(image).faceLandmarks();
            assertFalse(detections.isEmpty());
            Signals.Eyes eyes=Signals.eyes(Vision.coords(detections.get(0),aspect));
            assertNotNull(eyes);
            assertTrue(eyes.usable());
            android.util.Log.i("AuraDeviceTest","Portrait iris coordinates and eyelid ratios valid");
        } finally { image.close(); face.close(); }
    }

    // Replay timed measurement sequences through the same recognizer used for live input.
    private void replay(Motion.Action expected) {
        Motion engine=new Motion(Motion.Mode.HAND,null);
        Signals.Hand point=new Signals.Hand(.5f,.5f,.8f,Signals.Pose.POINT);
        for (int i=0;i<500;i+=100) engine.update(i,point,null);
        Motion.Output out;
        if (expected==Motion.Action.TAP) {
            var closed=new Signals.Hand(.5f,.5f,.18f,Signals.Pose.POINT);
            engine.update(500,closed,null);
            out=engine.update(595,closed,null);
        } else if (expected==Motion.Action.HOME) {
            var fist=new Signals.Hand(.5f,.5f,.6f,Signals.Pose.FIST);
            for (int i=500;i<1390;i+=100) engine.update(i,fist,null);
            out=engine.update(1400,fist,null);
        } else {
            engine.update(500,new Signals.Hand(.5f,.5f,.65f,Signals.Pose.TWO,.3f),null);
            out=engine.update(650,new Signals.Hand(expected==Motion.Action.BACK ? .33f : .5f,
                    expected==Motion.Action.DOWN ? .40f : expected==Motion.Action.UP ? .60f : .5f,.65f,Signals.Pose.TWO,
                    expected==Motion.Action.ZOOM_IN ? .8f : .3f),null);
        }
        assertEquals(expected,out.action);
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            assertTrue(AuraAccessibility.get().canAct());
            assertTrue(TrackingService.live.active());
            TrackingService.live.deliver(out);
            android.util.Log.i("AuraDeviceTest","Replayed "+expected);
        });
    }

    private void awaitUi(BooleanSupplier condition) {
        long until=SystemClock.elapsedRealtime()+30000;
        AtomicBoolean ok=new AtomicBoolean();
        do {
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> ok.set(condition.getAsBoolean()));
            if (ok.get()) return;
            SystemClock.sleep(150);
        } while (SystemClock.elapsedRealtime()<until);
        StringBuilder state=new StringBuilder();
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            var access=AuraAccessibility.get();
            state.append(TrackingService.live==null ? TrackingService.lastMessage : TrackingService.live.summary());
            state.append(" • ").append(access==null ? "no service" : access.canAct() ? "allowed" : "blocked");
        });
        fail("Timed out waiting on the emulator. "+state);
    }

    private void awaitTarget(AtomicInteger focused,int launch) {
        // A window event can describe the starting window. Wait until the real
        // target has focus and has drawn, then allow the replayed aiming time.
        awaitUi(() -> focused.get()==launch && AuraAccessibility.get().canAct());
        SystemClock.sleep(595);
        awaitUi(() -> AuraAccessibility.get().canAct());
    }

    @Test public void emulatorSessionStartsPausesAndStops() {
        org.junit.Assume.assumeTrue("true".equals(InstrumentationRegistry.getArguments().getString("ciSession")));
        var instrumentation=InstrumentationRegistry.getInstrumentation();
        String target=instrumentation.getContext().getPackageName();
        assertEquals("dev.aura.controltest",target);
        Prefs prefs=new Prefs(app);
        prefs.data.edit().putStringSet("apps",Collections.singleton(target)).apply();
        try (var activity=ActivityScenario.launch(MainActivity.class)) {
            instrumentation.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
            android.util.Log.i("AuraDeviceTest","FixtureReady");
            awaitUi(() -> AuraAccessibility.get()!=null);
            activity.onActivity(a -> {
                assertNotNull(AuraAccessibility.get());
                a.startForegroundService(new Intent(a,TrackingService.class).setAction(TrackingService.START));
            });
            awaitUi(() -> TrackingService.live!=null && TrackingService.live.sawCameraFrame());
            activity.onActivity(a -> {
                android.util.Log.i("AuraDeviceTest",TrackingService.live.summary());
                AuraAccessibility.get().onInterrupt();
                assertTrue(TrackingService.live.active());
                assertFalse(AuraAccessibility.get().canAct()); // Dashboard is never an injection target.
                TrackingService.live.togglePause();
                assertFalse(TrackingService.live.active());
                TrackingService.live.togglePause();
                assertTrue(TrackingService.live.active());
            });
            awaitUi(() -> TrackingService.live!=null && TrackingService.live.sawCameraFrame());
            // This test runs only on the disposable CI emulator. The second APK's
            // window must acknowledge the gestures at the expected coordinates.
            AtomicInteger taps=new AtomicInteger(), scrolls=new AtomicInteger(), spreads=new AtomicInteger();
            AtomicInteger returned=new AtomicInteger(), focused=new AtomicInteger(), reverse=new AtomicInteger();
            ResultReceiver receiver=new ResultReceiver(null) {
                @Override protected void onReceiveResult(int code,Bundle data) {
                    if (code==1) taps.incrementAndGet();
                    if (code==2) scrolls.incrementAndGet();
                    if (code==3) spreads.incrementAndGet();
                    if (code==4) returned.incrementAndGet();
                    if (code==5) focused.incrementAndGet();
                    if (code==6) reverse.incrementAndGet();
                    android.util.Log.i("AuraDeviceTest","Target acknowledged "+code);
                }
            };
            Intent probe=new Intent().setClassName(target,TestSurface.class.getName())
                    .putExtra("report",receiver);
            activity.onActivity(a -> a.startActivity(probe));
            awaitTarget(focused,1);
            replay(Motion.Action.TAP);
            awaitUi(() -> taps.get()==1);
            SystemClock.sleep(650);
            replay(Motion.Action.ZOOM_IN);
            awaitUi(() -> spreads.get()==1);
            SystemClock.sleep(650);
            replay(Motion.Action.DOWN);
            awaitUi(() -> scrolls.get()==1);
            SystemClock.sleep(650);
            replay(Motion.Action.UP);
            awaitUi(() -> reverse.get()==1);
            android.util.Log.i("AuraDeviceTest","Test app received tap, zoom and both scroll directions");
            SystemClock.sleep(650);
            replay(Motion.Action.BACK);
            awaitUi(() -> returned.get()==1 && !AuraAccessibility.get().canAct());
            android.util.Log.i("AuraDeviceTest","Back returned to dashboard and input blocked");
            instrumentation.runOnMainSync(() -> assertFalse(AuraAccessibility.get().perform(Motion.Action.TAP)));
            SystemClock.sleep(650);
            activity.onActivity(a -> a.startActivity(probe));
            awaitTarget(focused,2);
            replay(Motion.Action.TAP);
            awaitUi(() -> taps.get()==2);
            SystemClock.sleep(650);
            replay(Motion.Action.HOME);
            awaitUi(() -> AuraAccessibility.get().atHome());
            android.util.Log.i("AuraDeviceTest","Home reached the launcher");
            instrumentation.runOnMainSync(() -> TrackingService.live.end("Stopped in emulator"));
            assertEquals(2,taps.get());
            assertEquals(1,spreads.get());
            assertEquals(1,scrolls.get());
            assertEquals(1,reverse.get());
            awaitUi(() -> TrackingService.live==null);
        } finally {
            instrumentation.runOnMainSync(() -> {
                if (TrackingService.live!=null) TrackingService.live.end("Test cleanup");
            });
            prefs.data.edit().remove("apps").apply();
        }
    }
}
