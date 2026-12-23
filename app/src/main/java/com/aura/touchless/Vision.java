package com.aura.touchless;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Matrix;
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
    }

    // Serialize native model teardown and creation across practice and live sessions.
    private static final ExecutorService WORKER=Executors.newSingleThreadExecutor();
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final Context app;
    private final Listener listener;
    private final Motion.Mode mode;
    private final int interval;
    private volatile boolean closed;
    private long previous;
    private ProcessCameraProvider provider;
    private ImageAnalysis analysis;
    private Preview preview;
    private HandLandmarker hand;
    private FaceLandmarker face;

    Vision(Context ctx, Motion.Mode mode, boolean saver, Listener listener) {
        this.app=ctx.getApplicationContext();
        this.mode=mode;
        this.listener=listener;
        interval=saver ? 84 : 50;
    }

    void start(LifecycleOwner owner, PreviewView view, int rotation) {
        WORKER.execute(() -> {
            if (closed) return;
            try {
                if (mode!=Motion.Mode.EYES) {
                    hand=HandLandmarker.createFromOptions(app,HandLandmarker.HandLandmarkerOptions.builder()
                            .setBaseOptions(model("hand")).setNumHands(1)
                            .setRunningMode(RunningMode.VIDEO).build());
                }
                if (mode!=Motion.Mode.HAND) {
                    face=FaceLandmarker.createFromOptions(app,FaceLandmarker.FaceLandmarkerOptions.builder()
                            .setBaseOptions(model("face")).setNumFaces(1)
                            .setRunningMode(RunningMode.VIDEO).build());
                }
                ui.post(() -> bind(owner,view,rotation));
            } catch (RuntimeException | LinkageError error) {
                fail("Model could not load. Check APK and device support.");
            }
        });
    }

    private static BaseOptions model(String name) {
        return BaseOptions.builder().setModelAssetPath(name+"_landmarker.task").build();
    }

    private void bind(LifecycleOwner owner, PreviewView view, int rotation) {
        if (closed) return;
        try {
            var future=ProcessCameraProvider.getInstance(app);
            future.addListener(() -> {
                if (closed) return;
                try {
                    provider=future.get();
                    analysis=new ImageAnalysis.Builder().setTargetRotation(rotation)
                            .setTargetResolution(new Size(640,480))
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build();
                    analysis.setAnalyzer(WORKER,this::analyze);
                    if (view==null) {
                        provider.bindToLifecycle(owner,CameraSelector.DEFAULT_FRONT_CAMERA,analysis);
                    } else {
                        preview=new Preview.Builder().setTargetRotation(rotation).build();
                        preview.setSurfaceProvider(view.getSurfaceProvider());
                        provider.bindToLifecycle(owner,CameraSelector.DEFAULT_FRONT_CAMERA,analysis,preview);
                    }
                } catch (Exception error) {
                    fail("Front camera unavailable. Close other camera apps and retry.");
                }
            }, ContextCompat.getMainExecutor(app));
        } catch (RuntimeException e) {
            fail("Unable to start CameraX.");
        }
    }

    private static float[] coords(List<NormalizedLandmark> points, float aspect) {
        float[] xy=new float[points.size()*2];
        int i=0;
        for (NormalizedLandmark p:points) {
            xy[i++]=p.x();
            xy[i++]=p.y()*aspect;
        }
        return xy;
    }

    private void analyze(ImageProxy frame) {
        Bitmap raw=null, rotated=null;
        try {
            long time=SystemClock.elapsedRealtime();
            if (closed || time-previous<interval) return;
            previous=time;
            raw=frame.toBitmap();
            Matrix m=new Matrix();
            m.setRotate(frame.getImageInfo().getRotationDegrees());
            rotated=Bitmap.createBitmap(raw,0,0,raw.getWidth(),raw.getHeight(),m,true);
            float aspect=(float)rotated.getHeight()/rotated.getWidth();
            var image=new BitmapImageBuilder(rotated).build();
            try {
                var hands=hand==null ? null : hand.detectForVideo(image,time).landmarks();
                var faces=face==null ? null : face.detectForVideo(image,time).faceLandmarks();
                Signals.Hand h=hands==null || hands.isEmpty() ? null :
                        Signals.hand(coords(hands.get(0),aspect),aspect);
                Signals.Eyes e=faces==null || faces.isEmpty() ? null :
                        Signals.eyes(coords(faces.get(0),aspect));
                ui.post(() -> {
                    if (closed) return;
                    // Slow inference is distinct from a dead camera. Discard stale
                    // gestures and clear intent even if new frames still arrive.
                    if (SystemClock.elapsedRealtime()-time>=425) listener.delayed();
                    else listener.sample(time,h,e);
                });
            } finally {
                image.close();
            }
        } catch (RuntimeException | LinkageError e) {
            fail("Tracking failed. Stop and try again in Hand mode.");
        } finally {
            frame.close();
            if (rotated!=null && !rotated.isRecycled()) rotated.recycle();
            if (raw!=null && raw!=rotated && !raw.isRecycled()) raw.recycle();
        }
    }

    private void fail(String message) {
        ui.post(() -> {
            if (!closed) {
                close();
                listener.failed(message);
            }
        });
    }

    @Override public void close() {
        if (closed) return;
        closed=true;
        if (analysis!=null) analysis.clearAnalyzer();
        if (provider!=null && analysis!=null) {
            if (preview!=null) provider.unbind(analysis,preview);
            else provider.unbind(analysis);
        }
        WORKER.execute(() -> {
            try { if (hand!=null) hand.close(); }
            finally { if (face!=null) face.close(); }
        });
    }
}
