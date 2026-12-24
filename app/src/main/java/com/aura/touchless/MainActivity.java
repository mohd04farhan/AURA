package com.aura.touchless;

import android.Manifest;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.ComponentActivity;
import androidx.lifecycle.Lifecycle;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.TreeMap;
import static com.aura.touchless.Ui.*;

/** Dashboard. System control is always started by an explicit action while visible. */
public final class MainActivity extends ComponentActivity {
    private static final int LIVE=11, PRACTICE=12, CALIBRATE=13;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final Button[] modes=new Button[3];
    private Prefs prefs;
    private TextView state, info, scope, permissions, title;
    private Button practice, start, calibrate, accessibility, choose, clear, home;
    private Switch saver, voice, gesturePause;
    private boolean speech;
    private long startingUntil;

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs=new Prefs(this);
        TrackingService.channel(this);
        speech=Voice.available(this);
        if (!speech) prefs.data.edit().putBoolean("voice",false).apply();
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);

        ScrollView scroll=new ScrollView(this);
        scroll.setBackgroundColor(BG);
        safeInsets(scroll);
        LinearLayout body=stack(this,20);
        scroll.addView(body);
        setContentView(scroll);

        LinearLayout header=row(this);
        ImageView logo=new ImageView(this);
        logo.setImageResource(R.drawable.ic_aura);
        header.addView(logo,dp(this,42),dp(this,42));
        TextView brand=text(this,"AURA",24,WHITE,true);
        brand.setLetterSpacing(.14f);
        part(header,brand,1,10);
        TextView badge=text(this,"2.1  /  BETA",11,MINT,true);
        badge.setLetterSpacing(.1f);
        header.addView(badge);
        add(body,header,2);

        LinearLayout hero=card();
        state=text(this,"ON DEVICE",12,MINT,true);
        state.setLetterSpacing(.08f);
        add(hero,state,0);
        title=text(this,"Choose a control",24,WHITE,true);
        add(hero,title,8);
        LinearLayout selector=row(this);
        String[] labels={"Hand","Eyes","Hybrid"};
        for (int i=0;i<3;i++) {
            Motion.Mode mode=Motion.Mode.values()[i];
            modes[i]=button(this,labels[i],BG,v -> {
                prefs.data.edit().putString("mode",mode.name()).apply();
                refresh();
            });
            part(selector,modes[i],1,i==0 ? 0 : 5);
        }
        add(hero,selector,16);
        info=text(this,"",15,MUTED,false);
        add(hero,info,14);
        calibrate=button(this,"Calibrate eyes",EDGE,v -> request(CALIBRATE));
        add(hero,calibrate,12);
        start=button(this,"Start control",MINT,v -> {
            var s=TrackingService.live;
            if (s!=null) {
                s.end("Tracking stopped");
                startingUntil=0;
                refresh();
            } else showStart();
        });
        add(hero,start,16);
        practice=button(this,"Practice",BG,v -> {
            var s=TrackingService.live;
            if (s!=null) { s.togglePause(); refresh(); }
            else request(PRACTICE);
        });
        add(hero,practice,8);
        home=button(this,"Open Home screen",PANEL,v ->
                startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));
        home.setVisibility(View.GONE);
        add(hero,home,8);
        add(body,hero,20);

        add(body,heading("Phone access"),23);
        LinearLayout setup=card();
        scope=text(this,"",15,WHITE,true);
        add(setup,scope,0);
        add(setup,text(this,"Use control only on Home and apps you select. Leave private, payment and sign-in screens out.",14,MUTED,false),6);
        choose=button(this,"Choose apps",BG,v -> chooseApps());
        add(setup,choose,12);
        permissions=text(this,"",14,MUTED,false);
        add(setup,permissions,18);
        accessibility=button(this,"Accessibility settings",BG,v -> explain());
        add(setup,accessibility,10);
        add(body,setup,10);

        add(body,heading("Session settings"),23);
        LinearLayout options=card();
        saver=option("Battery saver","saver",prefs.saver());
        voice=option("One-command mic","voice",prefs.voice());
        add(options,saver,0);
        add(options,text(this,"Limit analysis to about 12 frames per second.",14,MUTED,false),2);
        gesturePause=option("Pause gestures","gesturePause",prefs.gesturePause());
        add(options,gesturePause,14);
        add(options,text(this,"Off by default. Turn on to pause with an open palm or both eyes closed for 2.2 seconds.",14,MUTED,false),2);
        add(options,voice,14);
        add(options,text(this,speech ? "Press Mic for a single offline command in English (India)." :
                "On-device speech recognition is unavailable on this phone.",14,MUTED,false),2);
        clear=button(this,"Clear eye calibration",BG,v -> {
            prefs.clearEyes(); refresh();
            toast("Eye calibration cleared");
        });
        add(options,clear,16);
        add(body,options,10);

        add(body,heading("Gesture guide"),22);
        LinearLayout guide=card();
        guide(guide,"Point & pinch","Aim with one index finger. Touch thumb to index briefly, then separate to rearm.");
        guide(guide,"Scroll & navigate","Slide two fingers up or down. Slide left for Back or right for Recents. Lower them between moves.");
        guide(guide,"Zoom","Hold two fingers upright and spread them apart or bring them together. Keep their midpoint steady. Zoom works in supported apps.");
        guide(guide,"Home & pause","Hold a fist for about 1 second for Home. You can also use Back, Home, ↑ and ↓ on the floating bar in a chosen app. Use Pause to turn the camera off.");
        guide(guide,"Eyes & hybrid","Keep the phone still. In Eyes mode, close one eye for 0.5–1 second and reopen to tap. Wink on the extra keys for navigation. In Hybrid, look and pinch. If aim drifts, press Center on the bar and look at the center dot.");
        guide(guide,"Voice","Press Mic and say Home, Back, Recent apps, Scroll up, Scroll down, Zoom in, Zoom out, Pause or Stop.");
        guide(guide,"End a session","Use Stop in the floating bar or notification. Tap ↕ to move the bar. Screen lock ends tracking. Eye mode needs calibration for each orientation.");
        add(body,guide,10);
        add(body,text(this,"Front camera processing stays on this phone. Only preferences, selected apps and calibration numbers are saved.",13,MUTED,false),18);
    }

    private TextView heading(String s) { return text(this,s,19,WHITE,true); }
    private LinearLayout card() {
        var view=stack(this,16);
        view.setBackground(box(this,PANEL,EDGE,20));
        return view;
    }
    private void guide(LinearLayout group,String name,String how) {
        add(group,text(this,name,15,MINT,true),group.getChildCount()==0 ? 0 : 16);
        add(group,text(this,how,14,MUTED,false),4);
    }
    private Switch option(String name,String key,boolean value) {
        Switch sw=new Switch(this);
        sw.setText(name);
        sw.setTextSize(16);
        sw.setTextColor(WHITE);
        sw.setMinHeight(dp(this,48));
        sw.setChecked(value);
        sw.setOnCheckedChangeListener((v,checked) -> prefs.data.edit().putBoolean(key,checked).apply());
        return sw;
    }
    private void toast(String s) { Toast.makeText(this,s,Toast.LENGTH_LONG).show(); }

    private void refresh() {
        var service=TrackingService.live;
        boolean running=service!=null;
        if (running) startingUntil=0;
        boolean pending=android.os.SystemClock.elapsedRealtime()<startingUntil;
        boolean idle=!running && !pending;
        Motion.Mode mode=prefs.mode();
        boolean gaze=mode!=Motion.Mode.HAND;
        boolean calibrated=prefs.cal(Prefs.rotation(this))!=null;
        state.setText(running ? service.summary() : (pending ? "Starting…" : TrackingService.lastMessage));
        title.setText(running ? "Control session" : "Choose a control");
        for (int i=0;i<3;i++) {
            boolean selected=i==mode.ordinal();
            if (selected!=modes[i].isSelected() || modes[i].getTag()==null) {
                modes[i].setSelected(selected); modes[i].setTag("ready");
                skin(modes[i],selected ? MINT : BG);
            }
            modes[i].setEnabled(idle);
        }
        String guide=switch (mode) {
            case HAND -> "Point with your index finger and pinch to tap.";
            case EYES -> "Look to aim. Hold one wink, then reopen to tap.";
            case HYBRID -> "Look to aim. Pinch to tap. Use two fingers to scroll.";
        };
        info.setText(running ? "Tap Open Home screen or switch to a chosen app. Gesture input is off on this dashboard." :
                guide+(gaze ? (calibrated ? " Calibration saved for this orientation." : " Calibrate before use.") : ""));
        calibrate.setVisibility(gaze && idle ? View.VISIBLE : View.GONE);
        calibrate.setText(calibrated ? "Recalibrate eyes" : "Calibrate eyes");
        start.setText(running ? "Stop tracking" : "Start phone control");
        if (start.getTag()==null || !start.getTag().equals(running)) {
            skin(start,running ? RED : MINT); start.setTag(running);
        }
        start.setEnabled(!pending);
        practice.setText(running ? (service.active() ? "Pause" : "Resume") : "Practice inside AURA");
        practice.setEnabled(!pending);
        home.setVisibility(running && service.active() ? View.VISIBLE : View.GONE);
        boolean enabled=AuraAccessibility.get()!=null;
        int count=prefs.selected().size();
        scope.setText(count==1 ? getString(R.string.allowed_one) : getString(R.string.allowed_apps,count));
        permissions.setText(enabled ? "Accessibility connected" : "Accessibility off  •  Practice still works");
        permissions.setTextColor(enabled ? MINT : AMBER);
        for (View v:new View[]{accessibility,choose,saver,gesturePause,clear}) v.setEnabled(idle);
        voice.setEnabled(idle && speech);
    }

    private final Runnable tick=new Runnable() {
        @Override public void run() { refresh(); ui.postDelayed(this,700); }
    };
    @Override protected void onResume() { super.onResume(); ui.removeCallbacks(tick); tick.run(); }
    @Override protected void onPause() { ui.removeCallbacks(tick); super.onPause(); }

    private void explain() {
        new AlertDialog.Builder(this).setTitle("Allow touchless input?")
                .setMessage("AURA uses Accessibility to identify the foreground app, show a cursor and perform gestures such as taps and Home. It does not request screen contents. Enable AURA 2.1 only if you want this access. You can turn it off here at any time.")
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Open settings",(d,i) -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)))
                .show();
    }

    private void showStart() {
        if (AuraAccessibility.get()==null) { explain(); return; }
        if (prefs.mode()!=Motion.Mode.HAND && prefs.cal(Prefs.rotation(this))==null) {
            request(CALIBRATE); return;
        }
        new AlertDialog.Builder(this).setTitle("Start phone control?")
                .setMessage("AURA will keep using your front camera while you use other apps. Gestures can tap by mistake. Tracking continues when your hand leaves view. Avoid passwords and purchases. Stop using the floating bar or notification."
                        +(prefs.voice() ? "\n\nMic is enabled for one command per press." : ""))
                .setPositiveButton("Start",(d,i) -> request(LIVE)).setNegativeButton("Cancel",null).show();
    }

    private void request(int kind) {
        if (TrackingService.live!=null) return;
        if (kind!=CALIBRATE && prefs.mode()!=Motion.Mode.HAND && prefs.cal(Prefs.rotation(this))==null) {
            request(CALIBRATE); return;
        }
        ArrayList<String> missing=new ArrayList<>();
        if (checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED) missing.add(Manifest.permission.CAMERA);
        if (kind==LIVE) {
            if (Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
                missing.add(Manifest.permission.POST_NOTIFICATIONS);
            if (prefs.voice() && checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)
                missing.add(Manifest.permission.RECORD_AUDIO);
        }
        if (!missing.isEmpty()) requestPermissions(missing.toArray(new String[0]),kind);
        else launch(kind);
    }

    @Override public void onRequestPermissionsResult(int code,String[] names,int[] results) {
        super.onRequestPermissionsResult(code,names,results);
        if (code!=LIVE && code!=PRACTICE && code!=CALIBRATE) return;
        if (results.length==0) return;
        for (int result:results) if (result!=PackageManager.PERMISSION_GRANTED) {
            new AlertDialog.Builder(this).setTitle("Permission missing")
                    .setMessage("Practice needs the camera. Live control also uses notifications for Stop. Turn off the optional mic if you prefer.")
                    .setNegativeButton("Close",null).setPositiveButton("App details",(d,i) ->
                        startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:"+getPackageName())))).show();
            return;
        }
        // Permission callbacks may arrive just before the activity returns to RESUMED.
        getWindow().getDecorView().post(() -> launch(code));
    }

    private void launch(int kind) {
        if (isFinishing() || isDestroyed() || TrackingService.live!=null) return;
        if (!getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.RESUMED)) {
            toast("Permissions saved. Tap again when ready."); return;
        }
        if (kind!=LIVE) {
            startActivity(new Intent(this,PracticeActivity.class).putExtra("calibrate",kind==CALIBRATE));
            return;
        }
        if (AuraAccessibility.get()==null) { explain(); return; }
        NotificationManager n=getSystemService(NotificationManager.class);
        if (!n.areNotificationsEnabled() || n.getNotificationChannel(TrackingService.CHANNEL).getImportance()==NotificationManager.IMPORTANCE_NONE) {
            toast("Turn on AURA notifications for the Stop control.");
            startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));
            return;
        }
        try {
            startForegroundService(new Intent(this,TrackingService.class).setAction(TrackingService.START));
            startingUntil=android.os.SystemClock.elapsedRealtime()+2500;
            refresh();
        } catch (RuntimeException e) { toast("Open AURA in the foreground and retry."); }
    }

    private void chooseApps() {
        var pm=getPackageManager();
        var intent=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        var map=new TreeMap<String,String>(String.CASE_INSENSITIVE_ORDER);
        var selected=prefs.selected();
        String launcher=Prefs.launcher(this);
        for (var app:pm.queryIntentActivities(intent,0)) {
            String pkg=app.activityInfo.packageName;
            if (Guard.selectable(pkg) && !pkg.equals(launcher)) {
                map.put(app.loadLabel(pm)+"\n"+pkg,pkg);
            }
        }
        String[] names=map.keySet().toArray(new String[0]);
        String[] packages=map.values().toArray(new String[0]);
        boolean[] enabled=new boolean[names.length];
        for (int i=0;i<names.length;i++) enabled[i]=selected.contains(packages[i]);
        new AlertDialog.Builder(this).setTitle("Allow gestures in")
                .setMultiChoiceItems(names,enabled,(d,i,b) -> enabled[i]=b)
                .setNegativeButton("Cancel",null).setPositiveButton("Save",(d,k) -> {
                    HashSet<String> apps=new HashSet<>();
                    for (int i=0;i<enabled.length;i++) if (enabled[i]) apps.add(packages[i]);
                    prefs.data.edit().putStringSet("apps",apps).apply();
                    refresh();
                }).show();
    }
}
