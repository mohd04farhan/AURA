package com.aura.touchless;

import android.content.pm.PackageManager;
import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import androidx.core.content.ContextCompat;
import androidx.lifecycle.LifecycleService;

import java.util.Set;

/** Only Start on the visible dashboard can start an active session. */
public final class TrackingService extends LifecycleService implements Vision.Listener {
    static final String START="com.aura.touchless.START";
    private static final String STOP="com.aura.touchless.STOP";
    private static final String PAUSE="com.aura.touchless.PAUSE";
    static final String CHANNEL="tracking";
    private static final int ID=71;
    static TrackingService live;
    static String lastMessage="Ready to practice";
    private final Handler ui=new Handler(Looper.getMainLooper());
    private ForegroundGuard screen;
    private AuraAccessibility access;
    private Vision vision;
    private Motion motion;
    private Prefs prefs;
    private Voice voice;
    private final IntentGate.VoiceAim spokenAim=new IntentGate.VoiceAim();
    private final Telemetry report=new Telemetry();
    private void saveReport() {
        if(prefs!=null && motion!=null)
            prefs.data.edit().putString("lastReport",report.report(motion.mode.name(),now())).apply();
    }
    private boolean paused, ending, voiceEnabled;
    private long lastFrame, pauseAt, voiceAt, hintUntil, switched, centeredAt, statsAt;
    private String stats="", pauseReason="Paused", cameraState;
    private Calibration.Center center;
    private boolean needsRotation;
    private int age;
    private int rotation;
    private String hint;
    private float fps;
    private SessionOptions.Stats measurements=new SessionOptions.Stats();
    private final SessionOptions.ReturnDetector returning=new SessionOptions.ReturnDetector();
    private boolean automatic, autoCenter;
    String diagnostic() { return measurements.display(fps)+(vision==null ? "" : vision.gpu ? " · GPU" : " · CPU"); }
    private boolean delayed, pauseAway;
    private final FrameTuning.Absence away=new FrameTuning.Absence();

    private long now() { return SystemClock.elapsedRealtime(); }
    boolean active() { return live==this && !paused && !ending; }
    boolean sawCameraFrame() { return active() && lastFrame!=0; }
    String summary() {
        if (active() && cameraState!=null) return cameraState;
        if (active() && needsRotation) return "Return to calibrated orientation";
        if (active() && delayed) return "Slow frame • waiting";
        return paused ? pauseReason :
                motion.mode+"  •  "+(lastFrame==0 ? "Starting camera" : Math.round(fps)+" fps • "+age+" ms");
    }

    static void channel(Context ctx) {
        NotificationChannel channel=new NotificationChannel(CHANNEL,"Touchless controls",
                NotificationManager.IMPORTANCE_LOW);
        channel.setDescription("Stop or pause a running AURA session");
        ctx.getSystemService(NotificationManager.class).createNotificationChannel(channel);
    }

    @Override public int onStartCommand(Intent intent,int flags,int startId) {
        super.onStartCommand(intent,flags,startId);
        String action=intent==null ? null : intent.getAction();
        if (STOP.equals(action)) end("Tracking stopped");
        else if (PAUSE.equals(action) && live==this) {
            if (active()) togglePause();
        } else if (START.equals(action) && live==null && !ending) {
            try { begin(); }
            catch (RuntimeException e) { end("Start failed. Check camera, notification and accessibility access."); }
        } else if (live==null) stopSelf();
        return START_NOT_STICKY;
    }

    private void begin() {
        prefs=new Prefs(this);
        access=AuraAccessibility.get();
        rotation=Prefs.rotation(this);
        voiceEnabled=prefs.voice() && Voice.available(this)
                && checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED;
        channel(this);
        Notification notification=notice();
        if (Build.VERSION.SDK_INT>=30) {
            int types=ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA;
            if (voiceEnabled) types|=ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE;
            startForeground(ID,notification,types);
        } else startForeground(ID,notification);
        if (Lens.running() || access==null || !access.unlocked() || checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED) {
            end("Unlock phone and check camera and accessibility access.");
            return;
        }
        motion=prefs.controller(prefs.mode(),prefs.cal(rotation));
        Set<String> allowed=prefs.selected();
        String home=Prefs.launcher(this);
        if (Guard.selectable(home)) allowed.add(home);
        if (allowed.isEmpty()) {
            end("Select at least one app or set a default launcher.");
            return;
        }
        live=this;
        screen=new ForegroundGuard();
        ContextCompat.registerReceiver(this,screen,new IntentFilter(Intent.ACTION_SCREEN_OFF),
                ContextCompat.RECEIVER_NOT_EXPORTED);
        access.attach(this,allowed,voiceEnabled,!motion.mode.manual());
        startCamera();
        ui.postDelayed(check,350);
    }

    private void startCamera() {
        motion.reset();
        measurements=new SessionOptions.Stats();
        away.reset(); pauseAway=prefs.data.getBoolean("away",false);
        autoCenter=prefs.autoCenter() && !motion.mode.manual();
        returning.reset();
        delayed=false; cameraState=null; lastFrame=0; fps=0; switched=now(); statsAt=0;
        stats=""; hintUntil=0; center=null;
        report.begin(now());
        vision=new Vision(this,motion.mode,prefs.speed(),this);
        vision.start(this,null,rotation);
        access.render(null,"AURA  •  Starting",false);
    }

    private void stopCamera() {
        if (vision!=null) {
            for(int i=0;i<vision.retries;i++) report.retry();
            report.end(now());
            saveReport();
            vision.close();
        }
        vision=null; center=null;
        cancelVoice();
        if (motion!=null) motion.reset();
    }

    void togglePause() { togglePause("Paused • camera off"); }

    private void togglePause(String reason) {
        if (ending || live!=this) return;
        if (!access.unlocked()) { end("Phone locked"); return; }
        paused=!paused;
        if (paused) {
            pauseReason=reason; pauseAt=now();
            stopCamera();
            access.render(null,pauseReason,true);
        } else {
            startCamera();
        }
        getSystemService(NotificationManager.class).notify(ID,notice());
    }

    private PendingIntent serviceIntent(int code,String action) {
        return PendingIntent.getService(this,code,new Intent(this,TrackingService.class).setAction(action),
                PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private Notification notice() {
        PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder b=new Notification.Builder(this,CHANNEL)
                .setSmallIcon(R.drawable.ic_pointer).setOngoing(true).setOnlyAlertOnce(true)
                .setContentTitle(paused ? "AURA paused" : "AURA is using the front camera")
                .setContentText(paused ? "Resume from AURA or stop this session" :
                        (voiceEnabled ? "Mic listens only when pressed" : "Touchless controls are active"))
                .setContentIntent(open).setCategory(Notification.CATEGORY_SERVICE)
                .addAction(new Notification.Action.Builder((android.graphics.drawable.Icon)null,"Stop",
                        serviceIntent(1,STOP)).build());
        if (!paused) b.addAction(new Notification.Action.Builder((android.graphics.drawable.Icon)null,
                "Pause",serviceIntent(2,PAUSE)).build());
        if (Build.VERSION.SDK_INT>=31) b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        return b.build();
    }

    private Boolean readingOverride;
    void toggleReading() {
        readingOverride=!motion.reading();
        motion.options.eyeScroll=false;
        motion.options.reading=readingOverride;
        motion.reset();
        hint(readingOverride ? "Reading on" : "Reading off");
    }
    private String profile;
    void useProfile(String pkg) {
        profile=pkg;
        motion.options=prefs.options(pkg);
        if (readingOverride!=null) { motion.options.reading=readingOverride; motion.options.eyeScroll=false; }
    }

    void windowChanged() {
        if (ending || motion==null) return;
        switched=now();
        returning.reset();
        hintUntil=0; center=null;
        motion.reset();
        cancelVoice();
    }

    void refreshSensitivity() {
        if (motion!=null && !ending) motion.sensitivity(prefs.sensitivity(motion.mode));
    }

    void hint(String s) {
        hint=s; hintUntil=now()+720;
    }

    // Keep the foreground service and camera binding when the display rotates.
    // Eye input stays blocked until the new orientation has a calibration.
    private boolean alignDisplay() {
        int next=Prefs.rotation(this);
        if (next==rotation) return !needsRotation;
        rotation=next;
        if (vision!=null) vision.rotate(next);
        windowChanged();
        switched=now()+200;
        Calibration c=motion.mode.manual() ? null : prefs.cal(next);
        needsRotation=!motion.mode.manual() && c==null;
        if (!needsRotation) { motion=prefs.controller(motion.mode,c); useProfile(profile); }
        access.render(null,needsRotation ? "Rotate back or recalibrate" : "Adjusting to rotation",false);
        return false;
    }

    void recenter() { recenter(false); }

    private void recenter(boolean guided) {
        if (!active() || needsRotation || motion.cal==null || center!=null) return;
        motion.reset();
        cancelVoice();
        automatic=guided;
        center=new Calibration.Center();
        centeredAt=now();
        hintUntil=0;
    }

    @Override public void waiting(String message) {
        if (!active()) return;
        cameraState=message; spokenAim.reset(); fps=0; lastFrame=0;
        returning.reset();
        center=null;
        motion.reset();
        access.waiting(message,!needsRotation && voice==null);
    }

    @Override public void delayed() {
        if (!active()) return;
        cameraState=null;
        motion.reset();
        returning.reset();
        delayed=true; spokenAim.reset(); report.late();
        lastFrame=now();
        access.waiting("Slow frame • waiting",!needsRotation && voice==null && center==null);
    }

    @Override public void sample(long time, Signals.Hand hand, Signals.Eyes eyes) {
        if (!active() || time<switched || !alignDisplay()) return;
        if (!access.unlocked()) { end("Phone locked"); return; }
        cameraState=null;
        if (delayed) { lastFrame=0; fps=0; }
        delayed=false;
        if (lastFrame!=0 && time>lastFrame) {
            float instant=1000f/(time-lastFrame);
            fps=fps==0 ? instant : .8f*fps+.2f*instant;
        }
        age=(int)Math.max(0,now()-time);
        lastFrame=time;
        boolean valid=motion.mode.manual() ? hand!=null : eyes!=null;
        if(pauseAway && away.pause(time,valid)) { togglePause("Away • camera off"); return; }
        measurements.add(valid,age);
        report.frame(time,age,valid,vision.heat,vision.limited);
        if (time>=statsAt) {
            statsAt=time+850;
            stats=fps>0 ? "\n"+diagnostic() : "";
        }
        if (autoCenter && center==null && voice==null && access.windowReady(time)
                && returning.update(eyes!=null,time)) recenter(true);
        if (center!=null) {
            if (center.add(eyes,time)) {
                Calibration c=center.apply(motion.cal);
                if (automatic && c!=null) {
                    var mid=new Signals.Eyes(c.cx,c.cy,c.right,c.left);
                    if (Math.hypot(motion.cal.x(mid)-.5f,motion.cal.y(mid)-.5f)>.16f) c=null;
                }
                if (c!=null) {
                    if (!automatic) prefs.save(rotation,c);
                    motion=prefs.controller(motion.mode,c);
                    useProfile(profile);
                }
                center=null;
                hint(c==null ? "Too much drift • recalibrate" : "Centered");
            } else if (now()-centeredAt>8500) {
                center=null;
                hint("Center timed out");
            }
            // A calibration target can never be dispatched as a tap.
            access.render(center==null ? null :
                    new Motion.Output(.5f,.5f,center.count/12f,true,false,"Center",Motion.Action.NONE),
                    center==null ? hint : "Look at the center dot",false);
            return;
        }
        // An image may have been captured during the transition even when
        // inference completes after it. Do not arm or consume gestures on it.
        if (!access.windowReady(time)) {
            motion.reset();
            access.render(null,access.idleReason(),false);
            return;
        }
        motion.blockReading=motion.reading() && access.blockReading(now());
        motion.aimingOnly=voice!=null;
        Motion.Output out=motion.update(time,hand,eyes);
        if(voice!=null) {
            // Keep aiming while listening but never dispatch a simultaneous camera action.
            spokenAim.sample(time,out.x,out.y,time>=voiceAt && motion.stableAim(hand,eyes)
                    && out.action==Motion.Action.NONE && out.progress==0 && !access.blockReading(now()));
            access.render(out.visible ? new Motion.Output(out.x,out.y,0,true,false,"Aim",Motion.Action.NONE) : null,
                    "Listening • aim and say Tap here",false);
            return;
        }
        deliver(out);
    }

    void deliver(Motion.Output out) {
        if (!active() || needsRotation || center!=null) return;
        if (out.action==Motion.Action.PAUSE) { togglePause("Gesture pause • camera off"); return; }
        boolean open=access.windowReady();
        String message=voice!=null ? "Listening for one command" :
                (now()<hintUntil ? hint : (open ? out.label+stats : access.idleReason()));
        access.render(open && voice==null ? out : null,message,false);
        if (voice==null && open && out.action!=Motion.Action.NONE) {
            if (!access.perform(out.action)) hint("Busy • repeat gesture");
            else if (active() && center==null) hint(out.action.name().replace('_',' '));
        }
    }

    void listen() {
        if (!active() || !voiceEnabled || voice!=null || center!=null) return;
        voiceAt=now();
        spokenAim.reset();
        motion.reset();
        voice=new Voice();
        voice.start(this,action -> {
            voice=null;
            motion.reset();
            switched=now();
            if (!active()) return;
            if (action==Motion.Action.STOP) end("Tracking stopped");
            else if (action==Motion.Action.PAUSE) togglePause();
            else if (action==Motion.Action.TAP) {
                Motion.Output tap=spokenAim.tap(now());
                if(tap!=null && !needsRotation && access.canAct() && !access.blockReading(now())) deliver(tap);
                else hint("Hold a fresh aim before saying Tap here");
            }
            else if (action==Motion.Action.NONE) hint("Retry  •  Check offline English");
            else hint(access.perform(action) ? action.name() : "App blocked or busy");
        });
    }

    private void cancelVoice() {
        spokenAim.reset();
        if (voice!=null) voice.cancel();
        voice=null;
    }

    private final Runnable check=new Runnable() {
        @Override public void run() {
            if (ending || live!=TrackingService.this) return;
            long t=now();
            if (access!=AuraAccessibility.get() || !access.unlocked()) { end("Screen locked or access lost"); return; }
            if (!paused) alignDisplay();
            if (paused) {
                if (t-pauseAt>120000) { end("Paused session ended"); return; }
            } else {
                if (voice!=null && t-voiceAt>8500) { cancelVoice(); hint("Voice timed out"); motion.reset(); }
            }
            ui.postDelayed(this,350);
        }
    };

    private final class ForegroundGuard extends BroadcastReceiver {
        @Override public void onReceive(Context context,Intent intent) { end("Screen off"); }
    }

    @Override public void failed(String message) {
        if (active()) togglePause(message);
    }
    void end(String message) {
        if (ending) return;
        ending=true;
        lastMessage=message;
        if (live==this) live=null;
        ui.removeCallbacksAndMessages(null);
        stopCamera();
        if (access!=null) access.detach(this);
        if (screen!=null) {
            try { unregisterReceiver(screen); } catch (IllegalArgumentException ignored) {}
            screen=null;
        }
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }
    @Override public void onDestroy() {
        end("Tracking stopped");
        super.onDestroy();
    }
}
