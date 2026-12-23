package com.aura.touchless;

import android.Manifest;
import android.app.UiAutomation;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.os.SystemClock;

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
                assertEquals("com.aura.touchless.v2",a.getPackageName());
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

    private void awaitUi(BooleanSupplier condition) {
        long until=SystemClock.elapsedRealtime()+18000;
        AtomicBoolean ok=new AtomicBoolean();
        do {
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> ok.set(condition.getAsBoolean()));
            if (ok.get()) return;
            SystemClock.sleep(150);
        } while (SystemClock.elapsedRealtime()<until);
        fail("Timed out waiting on the emulator. "+TrackingService.lastMessage);
    }

    @Test public void emulatorSessionStartsPausesAndStops() {
        org.junit.Assume.assumeTrue("true".equals(InstrumentationRegistry.getArguments().getString("ciSession")));
        InstrumentationRegistry.getInstrumentation().getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
        try (var activity=ActivityScenario.launch(MainActivity.class)) {
            awaitUi(() -> AuraAccessibility.get()!=null);
            activity.onActivity(a -> {
                assertNotNull(AuraAccessibility.get());
                a.startForegroundService(new Intent(a,TrackingService.class).setAction(TrackingService.START));
            });
            awaitUi(() -> TrackingService.live!=null && TrackingService.live.active()
                    && TrackingService.live.summary().contains("fps"));
            activity.onActivity(a -> {
                assertFalse(AuraAccessibility.get().canAct()); // Dashboard is never an injection target.
                TrackingService.live.togglePause();
                assertFalse(TrackingService.live.active());
                TrackingService.live.togglePause();
                assertTrue(TrackingService.live.active());
            });
            awaitUi(() -> TrackingService.live!=null && TrackingService.live.summary().contains("fps"));
            activity.onActivity(a -> TrackingService.live.end("Stopped in emulator"));
            awaitUi(() -> TrackingService.live==null);
        }
    }
}
