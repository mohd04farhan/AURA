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
import android.view.Gravity;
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
import static com.aura.touchless.Ui.*;

/** Dashboard. System control is always started by an explicit action while visible. */
public final class MainActivity extends ComponentActivity {
    private static final int LIVE=11, PRACTICE=12, CALIBRATE=13, TYPE=14, TRAIN=15, DRAW=16, REACH=17, POSE_A=18, POSE_B=19;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final Button[] modes=new Button[6], tabs=new Button[3];
    private final LinearLayout[] sections=new LinearLayout[3];
    private ScrollView scroll;
    private Orbit orbit;
    private Button train,profiles,draw,reach,poseA,poseB,forgetReach;
    private Switch eyeScroll;
    private LinearLayout preferences;
    private TextView liveStats;
    private Switch dwell,reading;
    private String profile;
    private Prefs prefs;
    private TextView state, info, scope, permissions, title;
    private Button practice, start, calibrate, accessibility, choose, clear, home;
    private Switch voice, gesturePause, continuous, autoCenter;
    private Button speed, shortcuts, typing;
    ControlIsland island;
    SensitivityControl sensitivity;
    private TextView consent;
    private boolean speech;
    private long startingUntil;

    @Override public void onCreate(Bundle saved) {
        theme(this);
        super.onCreate(saved);
        prefs=new Prefs(this);
        TrackingService.channel(this);
        speech=Voice.available(this);
        if (!speech) prefs.data.edit().putBoolean("voice",false).apply();
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);

        LinearLayout page=stack(this,0);
        page.setBackground(new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                light ? new int[]{0xffc6ebe9,BG,0xffd5e2f9} : new int[]{0xff0d2532,BG,0xff100f25}));
        safeInsets(page);
        island=new ControlIsland(this);
        var islandParams=new LinearLayout.LayoutParams(island.width(),-2);
        islandParams.gravity=Gravity.CENTER_HORIZONTAL;
        islandParams.topMargin=dp(this,8);
        page.addView(island,islandParams);
        consent=text(this,"",14,WHITE,false);
        consent.setPadding(dp(this,6),0,dp(this,6),0);
        add(island.panel,consent,0);
        start=button(this,"Start phone control",MINT,v -> showStart());
        add(island.panel,start,10);

        scroll=new ScrollView(this);
        LinearLayout root=stack(this,18);
        scroll.addView(root);
        page.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(page);

        LinearLayout header=row(this);
        ImageView logo=new ImageView(this);
        logo.setImageResource(R.drawable.ic_aura);
        header.addView(logo,dp(this,42),dp(this,42));
        TextView brand=text(this,"AURA",24,WHITE,true);
        brand.setLetterSpacing(.14f);
        part(header,brand,1,10);
        TextView badge=text(this,"V6   •   BETA",11,MINT,true);
        badge.setLetterSpacing(.1f);
        header.addView(badge);
        badge.setBackground(box(this,PANEL,EDGE,16));
        badge.setPadding(dp(this,12),dp(this,7),dp(this,12),dp(this,7));
        add(root,header,2);
        var strip=row(this);
        strip.setBackground(box(this,BG,EDGE,18));
        String[] names={"Control","Tune","Guide"};
        for(int i=0;i<3;i++) {
            final int n=i;
            tabs[i]=button(this,names[i],PANEL,v -> selectTab(n));
            part(strip,tabs[i],1,i==0 ? 0 : 4);
            sections[i]=stack(this,0);
        }
        add(root,strip,16);
        for(var section:sections) add(root,section,0);
        selectTab(0);
        LinearLayout body=sections[0];
        LinearLayout hero=card();
        hero.setBackground(glass(this,true));
        LinearLayout summary=row(this), copy=stack(this,0);
        orbit=new Orbit(this);
        state=text(this,"ON DEVICE",12,MINT,true);
        state.setLetterSpacing(.08f);
        add(copy,state,0);
        title=text(this,"Choose a control",22,WHITE,true);
        add(copy,title,6);
        part(summary,copy,1,0);
        summary.addView(orbit,dp(this,76),dp(this,76));
        add(hero,summary,0);
        LinearLayout selector=row(this), extra=row(this);
        String[] labels={"Hand","Eyes","Hybrid","Head","Air mouse","Touch"};
        for (int i=0;i<modes.length;i++) {
            Motion.Mode mode=Motion.Mode.values()[i];
            modes[i]=button(this,labels[i],BG,v -> {
                prefs.data.edit().putString("mode",mode.name()).apply();
                refresh();
            });
            modes[i].setTextSize(14);
            modes[i].setPadding(dp(this,3),0,dp(this,3),0);
            part(i<3 ? selector : extra,modes[i],1,i==0 || i==3 ? 0 : 5);
        }
        add(hero,selector,12);
        add(hero,extra,6);
        info=text(this,"",15,MUTED,false);
        add(hero,info,14);
        calibrate=button(this,"Calibrate eyes",EDGE,v -> request(CALIBRATE));
        add(hero,calibrate,12);
        practice=button(this,"Practice inside AURA",BG,v -> request(PRACTICE));
        add(hero,practice,12);
        typing=button(this,"Touchless typing pad",BG,v -> request(TYPE));
        add(hero,typing,8);
        draw=button(this,"Air drawing",BG,v -> request(DRAW));
        add(hero,draw,8);
        home=button(this,"Open Home screen",PANEL,v ->
                startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));
        home.setVisibility(View.GONE);
        add(hero,home,8);
        add(body,hero,20);
        liveStats=text(this,"",14,MINT,true);
        liveStats.setGravity(Gravity.CENTER);
        liveStats.setPadding(0,dp(this,12),0,dp(this,12));
        liveStats.setBackground(box(this,BG,EDGE,14));
        add(body,liveStats,12);
        var task=card();
        add(task,text(this,"AURA   /   ASSIST",12,MINT,true),0);
        add(task,text(this,"One app, one task",21,WHITE,true),6);
        add(task,text(this,"Speak or type a task, review each step and run it without the camera.",14,MUTED,false),5);
        add(task,button(this,"Task assistant",MINT,v -> {
            if(TrackingService.live!=null) { toast("Stop camera control first"); return; }
            startActivity(new Intent(this,TaskActivity.class));
        }),12);
        add(body,task,12);

        LinearLayout tuning=card();
        sensitivity=new SensitivityControl(this);
        add(tuning,sensitivity,0);
        add(body,tuning,12);

        add(body,heading("Phone access"),23);
        LinearLayout setup=card();
        scope=text(this,"",15,WHITE,true);
        add(setup,scope,0);
        add(setup,text(this,"Use control only on Home and apps you select. Leave private, payment and sign-in screens out.",14,MUTED,false),6);
        choose=button(this,"Choose apps",BG,v -> AppPicker.open(this,prefs,this::refresh));
        add(setup,choose,12);
        permissions=text(this,"",14,MUTED,false);
        add(setup,permissions,18);
        accessibility=button(this,"Accessibility settings",BG,v -> explain());
        add(setup,accessibility,10);
        add(body,setup,10);

        body=sections[1];
        add(body,heading("Appearance & tracking"),20);
        preferences=card();
        var appearance=option("Light theme","light",light);
        appearance.setOnCheckedChangeListener((v,checked) -> {
            prefs.data.edit().putBoolean("light",checked).apply();
            recreate();
        });
        add(preferences,appearance,0);
        add(preferences,button(this,"Favorite app",BG,v -> Shortcuts.favorite(this,prefs)),6);
        add(preferences,button(this,"Game points",BG,v -> Shortcuts.game(this,prefs)),6);
        add(preferences,button(this,"Brightness access",BG,v -> Shortcuts.permission(this)),6);
        add(preferences,button(this,"Cursor style",BG,v -> styleCursor()),6);
        add(preferences,option("Practice landmarks","mesh",prefs.data.getBoolean("mesh",true)),8);
        add(preferences,option("Predict hand movement","predict",prefs.data.getBoolean("predict",false)),4);
        add(preferences,option("Low-light boost","boost",prefs.data.getBoolean("boost",false)),4);
        add(preferences,option("Try GPU acceleration","gpu",prefs.data.getBoolean("gpu",false)),4);
        add(preferences,option("Pause on tracking loss","away",prefs.data.getBoolean("away",false)),4);
        add(preferences,text(this,"Optional pause releases the camera after 15 seconds away. Compare CPU and GPU in Practice. Low-light boost can use more battery.",14,MUTED,false),6);
        add(body,preferences,10);
        add(body,heading("Personal controls"),20);
        var learn=card();
        reach=button(this,"Calibrate hand range",BG,v -> request(REACH));
        forgetReach=button(this,"Reset hand range",BG,v -> {
            prefs.data.edit().remove("reach"+Prefs.rotation(this)).apply();
            toast("Standard range restored");
        });
        add(learn,reach,0); add(learn,forgetReach,6);
        add(learn,text(this,"Point to two comfortable corners. Hand, Touch and drawing adapt to your reach in this orientation.",14,MUTED,false),6);
        poseA=button(this,"My pose A",BG,v -> poseMenu(0));
        poseB=button(this,"My pose B",BG,v -> poseMenu(1));
        add(learn,poseA,16); add(learn,poseB,6);
        add(learn,text(this,"Teach a distinct pose, then assign an action. In Hand or Air mouse, point first and hold the new shape for 0.9 seconds.",14,MUTED,false),6);
        eyeScroll=option("Eye scroll","eyeScroll",prefs.options().eyeScroll);
        add(learn,eyeScroll,12);
        add(learn,text(this,"Eyes and Hybrid • start in the middle, then look near the top or bottom for 1.55 seconds. Return to center to stop.",14,MUTED,false),4);
        add(learn,text(this,"Set smile and raised brows under Default gestures. Start neutral, hold for 0.8–2 seconds and relax. Practice first.",14,MUTED,false),12);
        add(body,learn,10);
        add(body,heading("Hands-free actions"),20);
        var assists=card();
        dwell=option("Dwell click","dwell",prefs.options().dwell);
        reading=option("Smart scroll","reading",prefs.options().reading);
        add(assists,dwell,0);
        add(assists,text(this,"Move first, then hold still for 1.25 seconds to tap. Move away to rearm. Practice before enabling phone control.",14,MUTED,false),2);
        add(assists,reading,8);
        add(assists,text(this,"Hold near the top or bottom center to scroll every 1.55 seconds. Move to the middle to stop. This takes priority over dwell.",14,MUTED,false),2);
        train=button(this,"Learn my pinch",BG,v -> request(TRAIN));
        add(assists,train,12);
        Button forget=button(this,"Reset pinch",BG,v -> {
            if (TrackingService.live==null) { prefs.train(PinchModel.DEFAULT); toast("Default pinch restored"); }
        });
        add(assists,forget,6);
        add(assists,text(this,"Learn from two poses on this phone. Only two distance thresholds are saved.",14,MUTED,false),8);
        add(body,assists,10);
        add(body,heading("Session settings"),23);
        LinearLayout options=card();
        speed=button(this,prefs.speed().title,BG,v -> chooseSpeed());
        shortcuts=button(this,"Default gestures",BG,v -> { profile=null; customize(); });
        profiles=button(this,"App gesture profiles",BG,v -> chooseProfile());
        continuous=option("Continuous scroll","continuous",prefs.options().continuous);
        autoCenter=option("Auto center on return","autoCenter",prefs.autoCenter());
        voice=option("One-command mic","voice",prefs.voice());
        add(options,text(this,"Camera performance",15,WHITE,true),0);
        add(options,speed,8);
        add(options,text(this,"Balanced adapts to slow analysis and slows down when you leave the frame. Performance prioritizes response and uses more power.",14,MUTED,false),6);
        add(options,shortcuts,14);
        add(options,profiles,6);
        add(options,continuous,10);
        add(options,text(this,"Hold a vertical two-finger slide to repeat. Lower your fingers to stop.",14,MUTED,false),2);
        add(options,autoCenter,10);
        add(options,text(this,"Eyes and Hybrid only. After a long face loss, look at the center dot. Corrections last for this session.",14,MUTED,false),2);
        gesturePause=option("Pause gestures","gesturePause",prefs.gesturePause());
        add(options,gesturePause,14);
        add(options,text(this,"Off by default. Turn on to pause with an open palm or both eyes closed for 2.2 seconds.",14,MUTED,false),2);
        add(options,voice,14);
        add(options,text(this,speech ? "Press Mic, aim steadily and say Tap here, or speak a navigation command in English (India)." :
                "On-device speech recognition is unavailable on this phone.",14,MUTED,false),2);
        clear=button(this,"Clear eye calibration",BG,v -> {
            prefs.clearEyes(); refresh();
            toast("Eye calibration cleared");
        });
        add(options,clear,16);
        add(body,options,10);

        body=sections[2];
        add(body,heading("Phone testing"),22);
        var reports=card();
        add(reports,button(this,"Last session report",BG,v -> report()),0);
        add(reports,text(this,"Available after Pause or Stop. AURA saves one summary on this device, without images, words or app names.",14,MUTED,false),8);
        add(body,reports,10);
        add(body,heading("Gesture guide"),22);
        LinearLayout guide=card();
        guide(guide,"Dynamic Island","Tap the black pill at the top for session controls. An amber broken ring means tracking is waiting. It cannot tap.");
        guide(guide,"Touch","Keep thumb apart. Aim with one finger for 0.4 seconds, then move the hand toward the camera and pull back. This mode uses apparent hand size and only supports pointing and tapping.");
        guide(guide,"Air drawing","Point, pinch and move to draw. Release to lift. Save an ink-only PNG before closing or rotating.");
        guide(guide,"Personal gestures","In Tune, teach a hand shape and assign its action. Smile or raise your brows in Eyes, Head or Hybrid with hands lowered. Keep both eyes open and relax to confirm.");
        guide(guide,"Air mouse","Move your index finger to move the pointer relatively. Open your palm while repositioning your hand. Pinch to click.");
        guide(guide,"Head","Calibrate by gently pointing your nose toward each target. Turn to aim and wink for 0.5–1 second to tap. You can enable Dwell in Tune.");
        guide(guide,"Assistant","Open the pill in a chosen app. Tap Assistant for system media controls, volume and reading shortcuts. Availability depends on your player.");
        guide(guide,"Point & pinch","Aim with one index finger. Touch thumb to index briefly, then separate to rearm.");
        guide(guide,"Scroll & navigate","Slide two fingers up or down. By default, left is Back and right is Recents. Lower them between moves.");
        guide(guide,"Drag","In a selected app, expand the island and choose Drag. Tap the starting point and then the destination. Reopen the island to cancel. Long-press dragging is not supported.");
        guide(guide,"Typing pad","Use your normal tap gesture for each key. Copy places the draft on the clipboard. Paste it yourself in your chosen app.");
        guide(guide,"Zoom","Hold two fingers upright and spread them apart or bring them together. Keep their midpoint steady. Zoom works in supported apps.");
        guide(guide,"Home & pause","By default, hold a fist for about 1 second for Home. You can also use Back, Home, ↑ and ↓ in the island in a chosen app. Use Pause to turn the camera off.");
        guide(guide,"Eyes & hybrid","Keep the phone still. In Eyes mode, close one eye for 0.5–1 second and reopen to tap. Wink on the extra keys for navigation. In Hybrid, look and pinch. If aim drifts, press Center in the island and look at the center dot.");
        guide(guide,"Extra controls","In Tune, choose a favorite app, then map Open favorite to a gesture. Use it on Home. You can also map volume and manual brightness. Game points must be set for each game and orientation, then assigned in App gesture profiles.");
        guide(guide,"Voice","Press Mic. Hold your aim still and say Tap here, or say Home, Back, Recent apps, Scroll up, Scroll down, Zoom in, Zoom out, Volume up, Volume down, Brighter, Dimmer, Open favorite, Pause or Stop.");
        guide(guide,"End a session","Use Stop in the island or notification. Tap ↕ to move the pill. Screen lock ends tracking. Eye mode needs calibration for each orientation.");
        add(body,guide,10);
        add(body,text(this,"Front camera processing stays on this phone. Local settings, learned measurements and the last session summary stay on this device.",13,MUTED,false),18);
    }

    private void styleCursor() {
        String[] rows={"Small ring","Classic ring","Large ring","Crosshair","Ice blue","Mint","Amber","Pink"};
        int[] colors={0xff64e9ff,0xff6fffc3,0xffffbd58,0xffff88ce};
        new AlertDialog.Builder(this).setTitle("Cursor • choose a shape or color")
                .setItems(rows,(d,i) -> {
                    var e=prefs.data.edit();
                    if(i<4) e.putInt("cursorSize",i==0 ? 10 : i==2 ? 23 : 15).putBoolean("cross",i==3);
                    else e.putInt("cursorColor",colors[i-4]);
                    e.apply(); toast(rows[i]+" • open Practice to try");
                }).show();
    }
    private void report() {
        String value=prefs.data.getString("lastReport",null);
        var dialog=new AlertDialog.Builder(this).setTitle("Last session report")
                .setMessage(value==null ? "Pause or stop phone control to see its report." : value)
                .setNegativeButton("Close",null);
        if(value!=null) dialog.setPositiveButton("Copy",(d,i) ->
                getSystemService(android.content.ClipboardManager.class).setPrimaryClip(
                        android.content.ClipData.newPlainText("AURA report",value)))
                .setNeutralButton("Delete",(d,i) -> prefs.data.edit().remove("lastReport").apply());
        dialog.show();
    }

    private void poseMenu(int slot) {
        var key=slot==0 ? SessionOptions.Shortcut.SHAPE_A : SessionOptions.Shortcut.SHAPE_B;
        var config=prefs.options();
        boolean trained=config.poses.models[slot]!=null;
        new AlertDialog.Builder(this).setTitle(key.label+" · "+(trained ? SessionOptions.name(config.get(key)) : "Not trained"))
                .setItems(new String[]{"Learn pose","Assign action","Forget pose"},(d,i) -> {
                    if(i==0) request(slot==0 ? POSE_A : POSE_B);
                    else if(i==1) {
                        if(!trained) { toast("Learn this pose first"); return; }
                        profile=null; assign(key);
                    } else {
                        prefs.clearPose(slot,key); toast("Pose and assignments cleared");
                    }
                }).setNegativeButton("Close",null).show();
    }


    private void selectTab(int index) {
        for(int i=0;i<tabs.length;i++) {
            sections[i].setVisibility(index==i ? View.VISIBLE : View.GONE);
            tabs[i].setSelected(index==i);
            skin(tabs[i],index==i ? MINT : PANEL);
        }
        scroll.scrollTo(0,0);
    }

    private TextView heading(String s) { return text(this,s,19,WHITE,true); }
    private LinearLayout card() {
        var view=stack(this,16);
        view.setBackground(glass(this,false));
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
        boolean gaze=!mode.manual();
        boolean calibrated=prefs.cal(Prefs.rotation(this))!=null;
        sensitivity.bind(mode);
        if (running || pending) island.expand(false);
        // Keep space for the live island while the accessibility service owns it.
        island.setVisibility(running ? View.INVISIBLE : View.VISIBLE);
        island.state(pending ? "Starting" : "Ready",pending ? AMBER : MINT);
        String notice="Front camera stays on across apps until Pause, Stop or screen lock. Gestures can tap by mistake. Avoid passwords and payments."
                +(prefs.voice() ? " Mic listens on request." : "");
        if (!notice.contentEquals(consent.getText())) consent.setText(notice);
        state.setText(running ? service.summary() : (pending ? "Starting…" : TrackingService.lastMessage));
        title.setText(running ? "Control session" : "Choose a control");
        orbit.mode(mode.ordinal());
        for (int i=0;i<modes.length;i++) {
            boolean selected=i==mode.ordinal();
            if (selected!=modes[i].isSelected() || modes[i].getTag()==null) {
                modes[i].setSelected(selected); modes[i].setTag("ready");
                skin(modes[i],selected ? MINT : BG);
            }
            modes[i].setEnabled(idle);
        }
        String guide=switch (mode) {
            case TOUCH -> "Hold your aim steady, then push toward the camera to tap.";
            case HAND -> "Point with your index finger and pinch to tap.";
            case AIR -> "Move your index finger. Open your palm to reposition.";
            case HEAD -> "Turn gently to aim. Wink or use Dwell to tap.";
            case EYES -> "Look to aim. Hold one wink, then reopen to tap.";
            case HYBRID -> "Look to aim. Pinch to tap. Use two fingers to scroll.";
        };
        info.setText(running ? "Use the top pill for controls. Open Home or a chosen app to use the cursor." :
                guide+(gaze && !calibrated ? " Calibrate before use." : " Tap the top pill to start."));
        calibrate.setVisibility(gaze && idle ? View.VISIBLE : View.GONE);
        calibrate.setText(mode==Motion.Mode.HEAD ? "Calibrate head" : calibrated ? "Recalibrate eyes" : "Calibrate eyes");
        start.setEnabled(idle);
        island.header.setEnabled(idle);
        practice.setVisibility(running ? View.GONE : View.VISIBLE);
        practice.setEnabled(idle);
        typing.setVisibility(running ? View.GONE : View.VISIBLE);
        typing.setEnabled(idle);
        draw.setVisibility(running ? View.GONE : View.VISIBLE);
        draw.setEnabled(idle);
        home.setVisibility(running && service.active() ? View.VISIBLE : View.GONE);
        boolean enabled=AuraAccessibility.get()!=null;
        int count=prefs.selected().size();
        scope.setText(getResources().getQuantityString(R.plurals.allowed_apps,count,count));
        permissions.setText(enabled ? "Accessibility connected" : "Accessibility off  •  Practice still works");
        permissions.setTextColor(enabled ? MINT : AMBER);
        for (View v:new View[]{accessibility,choose,speed,shortcuts,profiles,train,reach,forgetReach,poseA,poseB,eyeScroll,dwell,reading,continuous,autoCenter,gesturePause,clear}) v.setEnabled(idle);
        voice.setEnabled(idle && speech);
        for(int i=0;i<preferences.getChildCount();i++) preferences.getChildAt(i).setEnabled(idle);
        liveStats.setVisibility(running ? View.VISIBLE : View.GONE);
        if(running) liveStats.setText(service.diagnostic());
    }

    private final Runnable tick=new Runnable() {
        @Override public void run() { refresh(); ui.postDelayed(this,700); }
    };
    @Override protected void onResume() { super.onResume(); ui.removeCallbacks(tick); tick.run(); }
    @Override protected void onPause() { ui.removeCallbacks(tick); super.onPause(); }

    private void chooseSpeed() {
        var values=SessionOptions.Speed.values();
        String[] labels=new String[values.length];
        for (var v:values) labels[v.ordinal()]=v.title;
        new AlertDialog.Builder(this).setTitle("Camera performance")
                .setSingleChoiceItems(labels,prefs.speed().ordinal(),(dialog,index) -> {
                    prefs.data.edit().putString("speed",values[index].name()).apply();
                    speed.setText(labels[index]);
                    dialog.dismiss();
                }).setNegativeButton("Cancel",null).show();
    }

    private void chooseProfile() {
        var apps=prefs.selected();
        if (apps.isEmpty()) { toast("Choose apps under Control first"); return; }
        var packages=apps.toArray(new String[0]);
        java.util.Arrays.sort(packages);
        var labels=packages.clone();
        var pm=getPackageManager();
        for (int i=0;i<packages.length;i++) {
            try { labels[i]=pm.getApplicationLabel(pm.getApplicationInfo(packages[i],0))+"\n"+packages[i]; }
            catch (PackageManager.NameNotFoundException ignored) {}
        }
        new AlertDialog.Builder(this).setTitle("App gesture profiles")
            .setItems(labels,(d,i) -> { profile=packages[i]; customize(); })
            .setNegativeButton("Cancel",null).show();
    }

    private void customize() {
        var keys=SessionOptions.Shortcut.values();
        var config=prefs.options(profile);
        String[] rows=new String[keys.length];
        for (var key:keys) rows[key.ordinal()]=key.label+"   ·   "+SessionOptions.name(config.get(key));
        new AlertDialog.Builder(this).setTitle(profile==null ? "Default gestures" : profile)
                .setItems(rows,(dialog,index) -> assign(keys[index]))
                .setNeutralButton("Reset all",(dialog,index) -> {
                    var editor=prefs.data.edit();
                    for (var key:keys) editor.remove(Prefs.assignment(profile,key));
                    editor.apply();
                    toast("Default gestures restored");
                }).setNegativeButton("Close",null).show();
    }

    private void assign(SessionOptions.Shortcut key) {
        var choices=profile!=null ? SessionOptions.CHOICES : java.util.Arrays.stream(SessionOptions.CHOICES)
                .filter(a -> a!=Motion.Action.PAD_A && a!=Motion.Action.PAD_B).toArray(Motion.Action[]::new);
        var current=prefs.options(profile).get(key);
        String[] labels=new String[choices.length];
        int selected=0;
        for (int i=0;i<labels.length;i++) {
            labels[i]=SessionOptions.name(choices[i]);
            if (choices[i]==current) selected=i;
        }
        new AlertDialog.Builder(this).setTitle(key.label)
                .setSingleChoiceItems(labels,selected,(d,i) -> {
                    prefs.data.edit().putString(Prefs.assignment(profile,key),choices[i].name()).apply();
                    toast(key.label+" · "+labels[i]);
                    d.dismiss();
                }).setNegativeButton("Cancel",null).show();
    }

    private void explain() {
        new AlertDialog.Builder(this).setTitle("Allow touchless input?")
                .setMessage("AURA uses Accessibility to identify the foreground app, show a cursor and perform gestures such as taps and Home. It does not request screen contents. Enable AURA 6 only if you want this access. You can turn it off here at any time.")
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Open settings",(d,i) -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)))
                .show();
    }

    private void showStart() {
        if(Lens.running()) { toast("Stop the current task first"); return; }
        if (AuraAccessibility.get()==null) { explain(); return; }
        if (!prefs.mode().manual() && prefs.cal(Prefs.rotation(this))==null) {
            request(CALIBRATE); return;
        }
        request(LIVE);
    }

    private void request(int kind) {
        if (TrackingService.live!=null) return;
        if (kind<TRAIN && kind!=CALIBRATE && !prefs.mode().manual() && prefs.cal(Prefs.rotation(this))==null) {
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
        if (code<LIVE || code>POSE_B) return;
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
            startActivity(new Intent(this,PracticeActivity.class).putExtra("calibrate",kind==CALIBRATE).putExtra("typing",kind==TYPE).putExtra("train",kind==TRAIN)
                    .putExtra("draw",kind==DRAW).putExtra("reach",kind==REACH)
                    .putExtra("pose",kind>=POSE_A ? kind-POSE_A : -1));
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
}
