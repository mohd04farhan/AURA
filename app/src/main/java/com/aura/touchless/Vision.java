package com.aura.touchless;

import android.content.Context;
import android.graphics.Bitmap;
import android.view.Surface;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Size;

import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.LifecycleOwner;

import com.google.mediapipe.framework.image.BitmapImageBuilder;
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark;
import com.google.mediapipe.tasks.core.BaseOptions;
import com.google.mediapipe.tasks.vision.core.RunningMode;
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker;
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** CameraX owns frame delivery. Only measurements live past the frame callback. */
final class Vision implements AutoCloseable {
    interface Listener {
        void sample(long time, Signals.Hand hand, Signals.Eyes eyes);
        void failed(String message);
        void delayed();
        void waiting(String message);
    }

    // Serialize native model teardown and creation across practice and live sessions.
    private static final ExecutorService WORKER=Executors.newSingleThreadExecutor();
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final Context app;
    private final Listener listener;
    private final Motion.Mode mode;
    private final SessionOptions.Speed speed;
    final Trace trace=new Trace();
    private final boolean showTrace, boost;
    volatile boolean gpu;
    final Exposure exposure=new Exposure();
    private final boolean expressions;
    private final Telemetry.Pace pace=new Telemetry.Pace();
    int retries, heat;
    boolean limited;
    private long absent=-1;
    private final StreamWatch watchdog=new StreamWatch();
    private LifecycleOwner owner;
    private PreviewView view;
    private int rotation;
    private volatile int generation;
    private volatile boolean closed;
    private boolean ready, retrying;
    private int lastSize;
    private String reason="No camera frames";
    private long previous,thermalAt;
    private int thermal;
    private volatile long newest, analyzingSince=-1;
    private volatile int rotationId;
    private ProcessCameraProvider provider;
    private ImageAnalysis analysis;
    private Preview preview;
    private HandLandmarker hand;
    private FaceLandmarker face;

    Vision(Context ctx, Motion.Mode mode, SessionOptions.Speed speed, Listener listener) {
        this.app=ctx.getApplicationContext();
        this.mode=mode;
        var settings=new Prefs(ctx).data;
        showTrace=ctx instanceof PracticeActivity && settings.getBoolean("mesh",true);
        boost=settings.getBoolean("boost",false);
        gpu=settings.getBoolean("gpu",false);
        expressions=!mode.manual() && new Prefs(ctx).expressions();
        this.listener=listener;
        this.speed=speed;
    }

    void start(LifecycleOwner owner, PreviewView view, int rotation) {
        this.owner=owner;
        this.view=view;
        this.rotation=rotation;
        watchdog.begin(SystemClock.elapsedRealtime());
        ui.postDelayed(watch,300);
        WORKER.execute(() -> {
            if (closed) return;
            try {
                try { loadModels(); }
                catch(RuntimeException | LinkageError unsupported) {
                    if(!gpu) throw unsupported;
                    releaseModels(); gpu=false; loadModels();
                }
                ui.post(() -> {
                    if (closed) return;
                    ready=true;
                    watchdog.begin(SystemClock.elapsedRealtime());
                    bind();
                });
            } catch (RuntimeException | LinkageError error) {
                ui.post(() -> fatal("Model could not load. Check device support."));
            }
        });
    }

    private void loadModels() {
        if (!mode.wink()) {
            hand=HandLandmarker.createFromOptions(app,HandLandmarker.HandLandmarkerOptions.builder()
                    .setBaseOptions(model("hand")).setNumHands(1)
                    .setRunningMode(RunningMode.VIDEO).build());
        }
        if (!mode.manual()) {
            face=FaceLandmarker.createFromOptions(app,FaceLandmarker.FaceLandmarkerOptions.builder()
                    .setBaseOptions(model("face")).setNumFaces(1).setOutputFaceBlendshapes(expressions)
                    .setRunningMode(RunningMode.VIDEO).build());
        }
    }

    private void releaseModels() {
        var oldHand=hand; var oldFace=face;
        hand=null; face=null;
        try { if(oldHand!=null) oldHand.close(); }
        finally { if(oldFace!=null) oldFace.close(); }
    }

    private BaseOptions model(String name) {
        var b=BaseOptions.builder().setModelAssetPath(name+"_landmarker.task");
        if(gpu) b.setDelegate(com.google.mediapipe.tasks.core.Delegate.GPU);
        return b.build();
    }

    void rotate(int target) {
        rotationId++;
        rotation=target;
        if (analysis!=null) analysis.setTargetRotation(target);
        if (preview!=null) preview.setTargetRotation(target);
    }

    int width() { return lastSize; }

    private void bind() {
        if (closed) return;
        int id=++generation;
        try {
            var future=ProcessCameraProvider.getInstance(app);
            future.addListener(() -> {
                if (closed || id!=generation) return;
                try {
                    provider=future.get();
                    boolean small=mode.manual() || retrying;
                    boolean portrait=rotation==Surface.ROTATION_0 || rotation==Surface.ROTATION_180;
                    int w=small ? 480 : 640, h=small ? 360 : 480;
                    // The front sensor is portrait on typical phones after CameraX rotation.
                    var request=new ImageAnalysis.Builder().setTargetRotation(rotation)
                            .setTargetResolution(portrait ? new Size(h,w) : new Size(w,h))
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST);
                    // CameraX's native conversion path avoids a second rotated bitmap.
                    // A failed stream falls back to its default format on rebind.
                    if (!retrying) request.setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888);
                    analysis=request.setOutputImageRotationEnabled(true).build();
                    analysis.setAnalyzer(WORKER,frame -> analyze(frame,id));
                    if (view==null) {
                        provider.bindToLifecycle(owner,CameraSelector.DEFAULT_FRONT_CAMERA,analysis);
                    } else {
                        preview=new Preview.Builder().setTargetRotation(rotation).build();
                        preview.setSurfaceProvider(view.getSurfaceProvider());
                        provider.bindToLifecycle(owner,CameraSelector.DEFAULT_FRONT_CAMERA,analysis,preview);
                    }
                } catch (Exception problem) {
                    recover("Front camera busy",id);
                }
            }, ContextCompat.getMainExecutor(app));
        } catch (RuntimeException problem) {
            recover("CameraX unavailable",id);
        }
    }

    private void unbind() {
        generation++;
        if (analysis!=null) analysis.clearAnalyzer();
        if (provider!=null && analysis!=null) {
            if (preview!=null) provider.unbind(analysis,preview);
            else provider.unbind(analysis);
        }
        analysis=null; preview=null;
    }

    private void recover(String message,int id) {
        if (closed || id!=generation) return;
        reason=message;
        unbind();
        watchdog.fail(SystemClock.elapsedRealtime());
        listener.waiting(message+" • reconnecting");
    }

    private final Runnable watch=new Runnable() {
        @Override public void run() {
            if (closed) return;
            switch (watchdog.check(SystemClock.elapsedRealtime(),analyzingSince)) {
                case CLEAR:
                    listener.waiting(watchdog.reconnecting() ? reason+" • reconnecting" : "Waiting for camera");
                    break;
                case RETRY:
                    if (!ready) { fatal("Model startup timed out"); return; }
                    unbind();
                    retrying=true; retries++;
                    listener.waiting("Reconnecting camera "+watchdog.attempts()+"/3");
                    bind();
                    break;
                case PAUSE:
                    fatal(reason+". Close other camera apps and retry.");
                    return;
                default: break;
            }
            if (!closed) ui.postDelayed(this,300);
        }
    };

    static float[] coords(List<NormalizedLandmark> points, float aspect) {
        float[] xy=new float[points.size()*2];
        int i=0;
        for (NormalizedLandmark p:points) {
            xy[i++]=p.x();
            xy[i++]=p.y()*aspect;
        }
        return xy;
    }

    static void expressions(Signals.Eyes eyes, List<com.google.mediapipe.tasks.components.containers.Category> scores) {
        float left=0,right=0;
        for(var category:scores) {
            switch(category.categoryName()) {
                case "mouthSmileLeft" -> left=category.score();
                case "mouthSmileRight" -> right=category.score();
                case "browInnerUp" -> eyes.brow=category.score();
            }
        }
        eyes.smile=Math.min(left,right);
    }

    private void analyze(ImageProxy frame,int id) {
        Bitmap bitmap=null;
        try {
            long time=SystemClock.elapsedRealtime();
            if (closed || id!=generation) return;
            int orientation=rotationId;
            if (android.os.Build.VERSION.SDK_INT>=29 && time>=thermalAt) {
                thermalAt=time+5000;
                try { thermal=app.getSystemService(android.os.PowerManager.class).getCurrentThermalStatus(); }
                catch (RuntimeException ignored) { thermal=0; }
            }
            long away=absent<0 ? 0 : time-absent;
            int interval=pace.interval(speed,away,thermal);
            if (time-previous<interval) return;
            int currentHeat=thermal;
            previous=time;
            analyzingSince=time;
            bitmap=frame.toBitmap();
            if(boost && currentHeat<2) bitmap=exposure.adjust(bitmap,time);
            int width=bitmap.getWidth();
            float aspect=(float)bitmap.getHeight()/width;
            var image=new BitmapImageBuilder(bitmap).build();
            try {
                var hands=hand==null ? null : hand.detectForVideo(image,time).landmarks();
                var result=face==null ? null : face.detectForVideo(image,time);
                var faces=result==null ? null : result.faceLandmarks();
                float[] handPoints=hands==null || hands.isEmpty() ? null : coords(hands.get(0),aspect);
                Signals.Hand h=Signals.hand(handPoints,aspect);
                float[] facePoints=faces==null || faces.isEmpty() ? null : coords(faces.get(0),aspect);
                Signals.Eyes e=mode==Motion.Mode.HEAD ? Signals.head(facePoints) : Signals.eyes(facePoints);
                if(e!=null && expressions && result.faceBlendshapes().isPresent()) {
                    var scores=result.faceBlendshapes().get();
                    if(!scores.isEmpty()) expressions(e,scores.get(0));
                }
                if (mode.manual() ? h!=null : e!=null) absent=-1;
                else if (absent<0) absent=time;
                pace.record(SystemClock.elapsedRealtime()-time);
                newest=time;
                ui.post(() -> {
                    if (closed || generation!=id || orientation!=rotationId || newest!=time || (watchdog.reconnecting() && !watchdog.acceptsRecovery())) return;
                    long delivered=SystemClock.elapsedRealtime();
                    watchdog.frame(delivered);
                    lastSize=width;
                    heat=currentHeat;
                    limited=interval>speed.ms;
                    reason="No camera frames";
                    if (delivered-time>=250) listener.delayed();
                    else {
                        if(showTrace) trace.set(handPoints,facePoints,aspect);
                        listener.sample(time,h,e);
                    }
                });
            } finally { image.close(); }
        } catch (RuntimeException e) {
            if(gpu && !closed && id==generation) {
                gpu=false;
                try { releaseModels(); loadModels(); }
                catch(RuntimeException | LinkageError error) { ui.post(() -> fatal("CPU fallback failed")); return; }
            }
            ui.post(() -> recover("Camera analysis interrupted",id));
        } catch (LinkageError error) {
            ui.post(() -> fatal("Vision library unavailable on this device"));
        } finally {
            analyzingSince=-1;
            frame.close();
            if (bitmap!=null && !bitmap.isRecycled()) bitmap.recycle();
        }
    }

    private void fatal(String message) {
        if (closed) return;
        close();
        listener.failed(message);
    }

    @Override public void close() {
        if (closed) return;
        closed=true;
        ui.removeCallbacks(watch);
        unbind();
        owner=null; view=null;
        WORKER.execute(this::releaseModels);
    }
}
