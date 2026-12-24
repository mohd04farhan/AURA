package com.aura.touchless;

import android.Manifest;
import android.app.UiAutomation;
import android.app.AlertDialog;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.view.KeyEvent;
import java.util.TreeMap;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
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

    private Button find(View root,String prefix) {
        if (root instanceof Button b && b.getText().toString().startsWith(prefix)) return b;
        if (root instanceof ViewGroup group) {
            for (int i=0;i<group.getChildCount();i++) {
                Button b=find(group.getChildAt(i),prefix);
                if (b!=null) return b;
            }
        }
        return null;
    }

    private void useIsland(ControlIsland pill,String label) {
        assertFalse(pill.expanded());
        Button key=find(pill.panel,label);
        assertNotNull("Missing island control "+label,key);
        assertFalse(key.isShown());
        assertTrue(pill.header.performClick());
        assertTrue(pill.expanded());
        assertTrue(key.isShown());
        assertTrue(key.isEnabled());
        assertTrue(key.performClick());
        android.util.Log.i("AuraDeviceTest","Island control "+label);
    }

    @Test public void typeByAimingAtKeys() {
        try (var activity=ActivityScenario.launch(MainActivity.class)) {
            var pad=new AtomicReference<TypingPad>();
            activity.onActivity(a -> {
                var keyboard=new TypingPad(a);
                a.addContentView(keyboard,new ViewGroup.LayoutParams(-1,-1));
                pad.set(keyboard);
            });
            awaitUi(() -> pad.get().getWidth()>0);
            activity.onActivity(a -> {
                TypingPad keyboard=pad.get();
                for (String key:new String[]{"Shift","A","Shift","u","r","a","Space","123","3","0","Del"}) {
                    Button b=find(keyboard,key);
                    assertNotNull(key,b);
                    int[] at=new int[2],origin=new int[2];
                    b.getLocationOnScreen(at);
                    keyboard.getLocationOnScreen(origin);
                    assertTrue(keyboard.tap(keyboard,at[0]-origin[0]+b.getWidth()*.5f,
                            at[1]-origin[1]+b.getHeight()*.5f));
                }
                assertEquals("Aura 3",keyboard.draft());
                assertFalse(keyboard.tap(keyboard,-10,-10));
                android.util.Log.i("AuraDeviceTest","Typing by cursor coordinates, Shift, numbers and delete passed");
            });
        }
    }

    @Test public void v4ModesSettingsAndProfiles() {
        var prefs=new Prefs(app);
        String profile="fixture.reader";
        String key=Prefs.assignment(profile,SessionOptions.Shortcut.LEFT);
        try (var activity=ActivityScenario.launch(MainActivity.class)) {
            activity.onActivity(a -> {
                View root=a.findViewById(android.R.id.content);
                assertTrue(find(root,"Air mouse").performClick());
                assertEquals(Motion.Mode.AIR,prefs.mode());
                assertTrue(find(root,"Head").performClick());
                assertEquals(Motion.Mode.HEAD,prefs.mode());
                assertTrue(find(root,"Calibrate head").isShown());
                assertTrue(find(root,"Tune").performClick());
                var dwell=(android.widget.Switch)find(root,"Dwell click");
                var reading=(android.widget.Switch)find(root,"Smart scroll");
                assertTrue(dwell.isShown() && reading.isShown());
                dwell.performClick();
                reading.performClick();
                assertTrue(dwell.isChecked() && reading.isChecked());
                assertTrue(prefs.options().dwell && prefs.options().reading);
                prefs.data.edit().putString(key,"HOME").apply();
                assertEquals(Motion.Action.HOME,prefs.options(profile).get(SessionOptions.Shortcut.LEFT));
                assertEquals(Motion.Action.BACK,prefs.options("fixture.notes").get(SessionOptions.Shortcut.LEFT));
                assertTrue(find(root,"Guide").performClick());
                android.util.Log.i("AuraDeviceTest","Air mouse, Head, Tune, Guide and profile isolation passed");
            });
        } finally {
            prefs.data.edit().remove(key).remove("dwell").remove("reading").remove("mode").apply();
        }
    }

    @Test public void personalControlsAreOptInAndPersist() {
        var prefs=new Prefs(app);
        try(var activity=ActivityScenario.launch(MainActivity.class)) {
            activity.onActivity(a -> {
                View root=a.findViewById(android.R.id.content);
                assertTrue(find(root,"Touch").performClick());
                assertEquals(Motion.Mode.TOUCH,prefs.mode());
                assertTrue(find(root,"Air drawing").isShown());
                assertTrue(find(root,"Tune").performClick());
                assertTrue(find(root,"My pose A").isShown());
                assertTrue(find(root,"My pose B").isShown());
                assertTrue(find(root,"Calibrate hand range").isShown());
                assertFalse(prefs.options().eyeScroll);
                assertFalse(prefs.expressions());
                find(root,"Eye scroll").performClick();
                assertTrue(new Prefs(a).options().eyeScroll);
                var key=SessionOptions.Shortcut.SHAPE_A;
                prefs.data.edit().putString("pose0","1,1,1,1,1,1,1,1,1")
                        .putString(Prefs.assignment("fixture.reader",key),"UP").apply();
                assertNotNull(prefs.options().poses.models[0]);
                prefs.clearPose(0,key);
                assertNull(prefs.options().poses.models[0]);
                assertEquals(Motion.Action.NONE,prefs.options("fixture.reader").get(key));
                find(root,"Guide").performClick();
                assertTrue(find(root,"Last session report").isShown());
            });
        } finally {
            prefs.data.edit().remove("mode").remove("eyeScroll").apply();
            prefs.clearPose(0,SessionOptions.Shortcut.SHAPE_A);
        }
    }

    @Test public void airInkExportsOnlyStrokesAndLossLiftsPen() {
        var s=new Sketch();
        var p=PinchModel.DEFAULT;
        var r=Reach.DEFAULT;
        var open=new Signals.Hand(.5f,.5f,.9f,Signals.Pose.POINT);
        var closed=new Signals.Hand(.5f,.5f,.15f,Signals.Pose.POINT);
        s.sample(100,open,p,r); s.sample(200,closed,p,r);
        s.sample(300,null,p,r); s.sample(400,closed,p,r);
        assertEquals(1,s.strokes.size());
        Bitmap b=s.bitmap(200,200);
        assertEquals(Ui.BG,b.getPixel(5,5));
        assertNotEquals(Ui.BG,b.getPixel(100,100));
        b.recycle();
        s.undo(); assertTrue(s.strokes.isEmpty());
        s.sample(500,open,p,r); s.sample(600,closed,p,r);
        assertFalse(s.strokes.isEmpty());
        s.clear(); assertTrue(s.strokes.isEmpty());
    }

    @Test public void dashboardOpensIdle() {
        try (var activity=ActivityScenario.launch(MainActivity.class)) {
            activity.onActivity(a -> {
                assertNull(TrackingService.live);
                assertNotNull(a.findViewById(android.R.id.content));
                assertEquals("com.aura.touchless.v60",a.getPackageName());
                assertTrue(a.island.header.isShown());
                assertFalse(a.island.expanded());
                assertFalse(find(a.island,"Start phone control").isShown());
                assertNull(find(a.findViewById(android.R.id.content),"Stop tracking"));
                assertTrue(a.island.header.performClick());
                assertTrue(find(a.island,"Start phone control").isShown());
                assertTrue(a.island.header.performClick());
                assertFalse(a.island.expanded());
            });
        }
    }

    @Test public void sliderStoresSeparateHandAndEyeValues() {
        org.junit.Assume.assumeTrue("true".equals(InstrumentationRegistry.getArguments().getString("ciSession")));
        var prefs=new Prefs(app);
        try (var activity=ActivityScenario.launch(MainActivity.class)) {
            activity.onActivity(a -> {
                var tuning=a.sensitivity;
                assertEquals(100,prefs.sensitivity(Motion.Mode.HAND));
                var slider=tuning.slider;
                int key=KeyEvent.KEYCODE_DPAD_RIGHT;
                assertTrue(slider.onKeyDown(key,new KeyEvent(KeyEvent.ACTION_DOWN,key)));
                assertEquals(105,new Prefs(app).sensitivity(Motion.Mode.HAND));
                tuning.bind(Motion.Mode.EYES);
                assertEquals(10,slider.getProgress());
                tuning.select(175);
                assertEquals(175,prefs.sensitivity(Motion.Mode.HYBRID));
                tuning.bind(Motion.Mode.HAND);
                assertEquals(11,slider.getProgress());
            });
            activity.recreate();
            activity.onActivity(a -> {
                assertEquals(11,a.sensitivity.slider.getProgress());
                assertTrue(a.sensitivity.reset.performClick());
                assertEquals(100,prefs.sensitivity(Motion.Mode.HAND));
                assertEquals(175,prefs.sensitivity(Motion.Mode.EYES));
                android.util.Log.i("AuraDeviceTest","Sensitivity slider, persistence and reset passed");
            });
        } finally {
            prefs.saveSensitivity(Motion.Mode.HAND,100);
            prefs.saveSensitivity(Motion.Mode.EYES,100);
        }
    }

    @Test public void chooseAppsSelectClearAndCancel() {
        TreeMap<String,String> names=new TreeMap<>();
        names.put("Reader","fixture.reader");
        names.put("Notes","fixture.notes");
        var saved=new AtomicReference<Set<String>>(Collections.emptySet());
        var dialog=new AtomicReference<AlertDialog>();
        try (var activity=ActivityScenario.launch(MainActivity.class)) {
            activity.onActivity(a -> dialog.set(AppPicker.show(a,names,saved.get(),saved::set)));
            activity.onActivity(a -> {
                var d=dialog.get();
                var list=d.getListView();
                var all=(CheckBox)find(d.getWindow().getDecorView(),"Select all apps");
                assertNotNull(all);
                all.performClick();
                assertTrue(list.isItemChecked(0) && list.isItemChecked(1));
                assertTrue(all.getText().toString().startsWith("Clear all"));
                all.performClick();
                assertFalse(list.isItemChecked(0) || list.isItemChecked(1));
                all.performClick();
                list.performItemClick(list.getChildAt(0),0,0L);
                assertFalse(all.isChecked());
                assertTrue(saved.get().isEmpty());
                d.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            });
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            assertEquals(Collections.singleton("fixture.reader"),saved.get());
            activity.onActivity(a -> {
                var d=AppPicker.show(a,names,saved.get(),saved::set);
                var all=(CheckBox)find(d.getWindow().getDecorView(),"Select all apps");
                all.performClick();
                d.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
            });
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            assertEquals(Collections.singleton("fixture.reader"),saved.get());
            android.util.Log.i("AuraDeviceTest","Select all, clear, manual choice, save and cancel passed");
        }
    }

    @Test public void assistantAndCustomizationAreAvailable() {
        try(var activity=ActivityScenario.launch(MainActivity.class)) {
            activity.onActivity(a -> {
                View root=a.findViewById(android.R.id.content);
                assertTrue(find(root,"Task assistant").isShown());
                find(root,"Tune").performClick();
                assertTrue(find(root,"Game points").isShown());
                assertTrue(find(root,"Cursor style").isShown());
                assertFalse(((android.widget.Switch)find(root,"Try GPU")).isChecked());
                assertFalse(((android.widget.Switch)find(root,"Pause on tracking")).isChecked());
            });
        }
        try(var activity=ActivityScenario.launch(TaskActivity.class)) {
            activity.onActivity(a -> {
                View root=a.findViewById(android.R.id.content);
                assertTrue(find(root,"Review steps").isShown());
                assertTrue(find(root,"Read screen").performClick());
                assertFalse(Lens.running());
            });
        }
    }

    @Test public void bundledTextRecognitionOnFixture() throws Exception {
        var b=Bitmap.createBitmap(720,240,Bitmap.Config.ARGB_8888);
        var c=new android.graphics.Canvas(b);
        c.drawColor(android.graphics.Color.WHITE);
        var ink=new android.graphics.Paint(1);
        ink.setTextSize(86); ink.setColor(android.graphics.Color.BLACK);
        c.drawText("Search",70,150,ink);
        var reader=com.google.mlkit.vision.text.TextRecognition.getClient(
                com.google.mlkit.vision.text.latin.TextRecognizerOptions.DEFAULT_OPTIONS);
        try {
            var output=com.google.android.gms.tasks.Tasks.await(
                    reader.process(com.google.mlkit.vision.common.InputImage.fromBitmap(b,0)),
                    50,java.util.concurrent.TimeUnit.SECONDS);
            assertTrue(output.getText(),Plan.normalized(output.getText()).contains("search"));
        } finally { reader.close(); b.recycle(); }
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
                .setNumFaces(1).setOutputFaceBlendshapes(true).setRunningMode(RunningMode.IMAGE).build());
        Bitmap b=photo("portrait");
        float aspect=(float)b.getHeight()/b.getWidth();
        var image=new BitmapImageBuilder(b).build();
        try {
            var detected=face.detect(image);
            var detections=detected.faceLandmarks();
            assertFalse(detections.isEmpty());
            Signals.Eyes eyes=Signals.eyes(Vision.coords(detections.get(0),aspect));
            assertNotNull(eyes);
            assertTrue(eyes.usable());
            var categories=detected.faceBlendshapes().get().get(0);
            Vision.expressions(eyes,categories);
            assertTrue(categories.stream().anyMatch(c -> "mouthSmileLeft".equals(c.categoryName())));
            assertTrue(categories.stream().anyMatch(c -> "browInnerUp".equals(c.categoryName())));
            assertTrue(eyes.smile>=0 && eyes.brow>=0);
            var head=Signals.head(Vision.coords(detections.get(0),aspect));
            assertNotNull(head);
            assertTrue(head.usable());
            android.util.Log.i("AuraDeviceTest","Head geometry valid on portrait");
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
        awaitUi(() -> AuraAccessibility.get()!=null && AuraAccessibility.get().canAct());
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
                useIsland(a.island,"Start phone control");
            });
            awaitUi(() -> TrackingService.live!=null && TrackingService.live.sawCameraFrame());
            activity.onActivity(a -> {
                android.util.Log.i("AuraDeviceTest",TrackingService.live.summary());
                AuraAccessibility.get().onInterrupt();
                assertTrue(TrackingService.live.active());
                assertFalse(AuraAccessibility.get().canAct()); // Dashboard is never an injection target.
                var access=AuraAccessibility.get();
                useIsland(access.control,"Pause");
                assertFalse(TrackingService.live.active());
                assertFalse(access.pointer.cursor.shown());
                useIsland(access.control,"Resume");
                assertTrue(TrackingService.live.active());
            });
            awaitUi(() -> TrackingService.live!=null && TrackingService.live.sawCameraFrame());
            // This test runs only on the disposable CI emulator. The second APK's
            // window must acknowledge the gestures at the expected coordinates.
            AtomicInteger drags=new AtomicInteger(), taps=new AtomicInteger(), scrolls=new AtomicInteger(), spreads=new AtomicInteger();
            AtomicInteger clicks=new AtomicInteger(), drafts=new AtomicInteger();
            AtomicInteger returned=new AtomicInteger(), focused=new AtomicInteger(), reverse=new AtomicInteger();
            ResultReceiver receiver=new ResultReceiver(null) {
                @Override protected void onReceiveResult(int code,Bundle data) {
                    if (code==1) taps.incrementAndGet();
                    if (code==2) scrolls.incrementAndGet();
                    if (code==3) spreads.incrementAndGet();
                    if (code==4) returned.incrementAndGet();
                    if (code==5) focused.incrementAndGet();
                    if (code==6) reverse.incrementAndGet();
                    if (code==7) drags.incrementAndGet();
                    if (code==8) clicks.incrementAndGet();
                    if (code==9) drafts.incrementAndGet();
                    android.util.Log.i("AuraDeviceTest","Target acknowledged "+code);
                }
            };
            Intent probe=new Intent().setClassName(target,TestSurface.class.getName())
                    .putExtra("report",receiver);
            activity.onActivity(a -> a.startActivity(probe));
            awaitTarget(focused,1);
            // A tap aimed at the pill must reach its own header, never the app underneath.
            var compactWidth=new AtomicInteger();
            var compactHeight=new AtomicInteger();
            instrumentation.runOnMainSync(() -> {
                var access=AuraAccessibility.get();
                var pill=access.control;
                compactWidth.set(pill.getWidth());
                compactHeight.set(pill.getHeight());
                int[] at=new int[2],origin=new int[2];
                pill.header.getLocationOnScreen(at);
                access.pointer.getLocationOnScreen(origin);
                float x=(at[0]+pill.header.getWidth()*.5f-origin[0])/access.pointer.getWidth();
                float y=(at[1]+pill.header.getHeight()*.5f-origin[1])/access.pointer.getHeight();
                TrackingService.live.deliver(new Motion.Output(x,y,0,true,true,"Tap",Motion.Action.TAP));
                assertTrue(pill.expanded());
            });
            awaitUi(() -> {
                var pill=AuraAccessibility.get().control;
                return pill.getHeight()>compactHeight.get() && pill.getWidth()>compactWidth.get();
            });
            instrumentation.runOnMainSync(() -> AuraAccessibility.get().control.header.performClick());
            awaitUi(() -> {
                var pill=AuraAccessibility.get().control;
                return pill.getHeight()==compactHeight.get() && pill.getWidth()==compactWidth.get();
            });
            SystemClock.sleep(650);
            awaitUi(() -> AuraAccessibility.get().canAct());
            assertEquals(0,taps.get());
            android.util.Log.i("AuraDeviceTest","Cursor expanded island and touchable window shrank after collapse");
            instrumentation.runOnMainSync(() -> {
                var access=AuraAccessibility.get();
                var live=TrackingService.live;
                var motion=new Motion(Motion.Mode.HAND,null);
                live.deliver(motion.update(0,new Signals.Hand(.62f,.36f,.8f,Signals.Pose.POINT),null));
                CursorState cursor=access.pointer.cursor;
                assertTrue(cursor.shown() && !cursor.parked());
                float x=cursor.x,y=cursor.y;
                live.deliver(motion.update(100,null,null));
                assertTrue(cursor.parked());
                assertFalse(access.perform(Motion.Action.TAP));
                live.delayed();
                assertTrue(cursor.parked());
                assertEquals(x,cursor.x,.0001f);
                assertEquals(y,cursor.y,.0001f);
                assertTrue(access.control.header.getText().toString().contains("Waiting"));
                android.util.Log.i("AuraDeviceTest","Missing hand and slow frame keep a non-clickable ring");
            });
            instrumentation.runOnMainSync(() -> {
                var pill=AuraAccessibility.get().control;
                useIsland(pill,"Assistant");
                assertTrue(find(pill.panel,"Play / pause").isShown());
                assertTrue(find(pill.panel,"Done").performClick());
                assertTrue(pill.header.performClick());
                android.util.Log.i("AuraDeviceTest","Media controls opened and closed without playback");
            });
            SystemClock.sleep(650);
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
            instrumentation.runOnMainSync(() -> {
                var access=AuraAccessibility.get();
                var service=TrackingService.live;
                useIsland(access.control,"Drag");
                service.deliver(new Motion.Output(.25f,.60f,0,true,true,"Pick",Motion.Action.TAP));
                assertTrue(access.drag.picked());
                service.deliver(new Motion.Output(.75f,.60f,0,true,true,"Drop",Motion.Action.TAP));
                assertFalse(access.drag.picked());
            });
            awaitUi(() -> drags.get()==1);
            android.util.Log.i("AuraDeviceTest","Second app confirmed a horizontal drag");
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
            instrumentation.runOnMainSync(() -> useIsland(AuraAccessibility.get().control,"Stop"));
            assertEquals(2,taps.get());
            assertEquals(1,spreads.get());
            assertEquals(1,scrolls.get());
            assertEquals(1,reverse.get());
            awaitUi(() -> TrackingService.live==null);
            assertTrue(prefs.data.getString("lastReport","").contains("camera retries"));
            awaitUi(() -> Lens.service!=null);
            var request=new Intent(app,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
            app.startActivity(request);
            awaitUi(() -> activity.getState()==androidx.lifecycle.Lifecycle.State.RESUMED);
            activity.onActivity(a -> {
                assertFalse(Lens.service.begin("com.example.bank",Plan.parse("Read screen")));
                assertTrue(Lens.service.begin(target,Plan.parse("tap search then type sample note")));
                a.startActivity(new Intent(probe).putExtra("agent",true));
            });
            awaitUi(() -> drafts.get()>0 || !Lens.running());
            assertEquals(Lens.outcome,1,clicks.get());
            assertEquals(Lens.outcome,1,drafts.get());
            android.util.Log.i("AuraDeviceTest","Agent verified Search and a single draft in the isolated app");
            instrumentation.runOnMainSync(() -> Lens.service.cancel("Test complete"));
        } finally {
            instrumentation.runOnMainSync(() -> {
                if (TrackingService.live!=null) TrackingService.live.end("Test cleanup");
            });
            prefs.data.edit().remove("apps").apply();
        }
    }
}
