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
    private boolean paused, ending, voiceEnabled;
    private long began, lastFrame, lastSeen, pauseAt, voiceAt, hintUntil, switched;
    private int rotation;
    private String hint;
    private float fps;
    private boolean delayed;

    private long now() { return SystemClock.elapsedRealtime(); }
    boolean active() { return live==this && !paused && !ending; }
    boolean sawCameraFrame() { return active() && lastFrame!=0; }
    String summary() {
        if (active() && delayed) return "Slow inference • input suspended";
        return paused ? "Paused  •  camera off" :
                motion.mode+"  •  "+(lastFrame==0 ? "Starting camera" : Math.round(fps)+" fps");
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
        if (access==null || !access.unlocked() || checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED) {
            end("Unlock phone and check camera and accessibility access.");
            return;
        }
        motion=new Motion(prefs.mode(),prefs.cal(rotation));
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
        access.attach(this,allowed,voiceEnabled,motion.mode==Motion.Mode.EYES);
        startCamera();
        ui.postDelayed(check,350);
    }

    private void startCamera() {
        motion.reset();
        delayed=false; lastFrame=0; fps=0; began=lastSeen=switched=now();
        vision=new Vision(this,motion.mode,prefs.saver(),this);
        vision.start(this,null,rotation);
        access.render(null,"AURA  •  Starting",false);
    }

    private void stopCamera() {
        if (vision!=null) vision.close();
        vision=null;
        cancelVoice();
        if (motion!=null) motion.reset();
    }

    void togglePause() {
        if (ending || live!=this) return;
        if (!access.unlocked()) { end("Phone locked"); return; }
        paused=!paused;
        if (paused) {
            pauseAt=now();
            stopCamera();
            access.render(null,"Paused  •  Camera off",true);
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

    void windowChanged() {
        if (ending || motion==null) return;
        switched=now();
        hintUntil=0;
        motion.reset();
        cancelVoice();
    }

    private void hint(String s) {
        hint=s; hintUntil=now()+1200;
    }

    @Override public void delayed() {
        if (!active()) return;
        motion.reset();
        delayed=true;
        lastFrame=now();
        access.render(null,"Slow frame  •  Input off",false);
    }

    @Override public void sample(long time, Signals.Hand hand, Signals.Eyes eyes) {
        if (!active() || time<switched) return;
        if (!access.unlocked()) { end("Phone locked"); return; }
        if (Prefs.rotation(this)!=rotation) { end("Screen rotated. Restart in the new orientation."); return; }
        delayed=false;
        if (lastFrame!=0 && time>lastFrame) {
            float instant=1000f/(time-lastFrame);
            fps=fps==0 ? instant : .85f*fps+.15f*instant;
        }
        lastFrame=time;
        Motion.Output out=motion.update(time,hand,eyes);
        if (out.visible) lastSeen=time;
        if (out.action==Motion.Action.PAUSE) { togglePause(); return; }
        boolean open=access.canAct();
        String message=voice!=null ? "Listening for one command" :
                (now()<hintUntil ? hint : (open ? out.label : "Idle  •  Open Home or chosen app"));
        access.render(open && voice==null ? out : null,message,false);
        if (voice==null && open && out.action!=Motion.Action.NONE) {
            hint(access.perform(out.action) ? out.action.name() : "Action skipped");
        }
    }

    void listen() {
        if (!active() || !voiceEnabled || voice!=null) return;
        voiceAt=now();
        motion.reset();
        voice=new Voice();
        voice.start(this,action -> {
            voice=null;
            motion.reset();
            switched=now();
            if (!active()) return;
            if (action==Motion.Action.STOP) end("Tracking stopped");
            else if (action==Motion.Action.PAUSE) togglePause();
            else if (action==Motion.Action.NONE) hint("Retry  •  Check offline English");
            else hint(access.perform(action) ? action.name() : "App blocked or busy");
        });
    }

    private void cancelVoice() {
        if (voice!=null) voice.cancel();
        voice=null;
    }

    private final Runnable check=new Runnable() {
        @Override public void run() {
            if (ending || live!=TrackingService.this) return;
            long t=now();
            if (access!=AuraAccessibility.get() || !access.unlocked()) { end("Screen locked or access lost"); return; }
            if (Prefs.rotation(TrackingService.this)!=rotation) { end("Screen rotated. Restart control."); return; }
            if (paused) {
                if (t-pauseAt>120000) { end("Paused session ended"); return; }
            } else {
                if (voice!=null && t-voiceAt>8500) { cancelVoice(); hint("Voice timed out"); motion.reset(); }
                if ((lastFrame==0 && t-began>25000) || (lastFrame!=0 && t-lastFrame>6000)) {
                    end("Lost front camera. Close other camera apps and retry.");
                    return;
                }
                if (lastFrame!=0 && t-lastFrame>650) {
                    motion.reset();
                    access.render(null,"Waiting for camera",false);
                }
                if (t-lastSeen>60000) { togglePause(); }
            }
            ui.postDelayed(this,350);
        }
    };

    private final class ForegroundGuard extends BroadcastReceiver {
        @Override public void onReceive(Context context,Intent intent) { end("Screen off"); }
    }

    @Override public void failed(String message) { end(message); }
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
