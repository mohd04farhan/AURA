package com.aura.touchless;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.view.WindowManager;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

final class Prefs {
    final SharedPreferences data;

    Prefs(Context context) {
        data=context.getSharedPreferences("controls",Context.MODE_PRIVATE);
    }

    Motion.Mode mode() {
        return Motion.Mode.valueOf(data.getString("mode","HAND"));
    }

    private static String sensitivityKey(Motion.Mode mode) {
        return mode==Motion.Mode.HEAD ? "headSensitivity" : mode==Motion.Mode.AIR ? "airSensitivity" :
                mode.manual() ? "handSensitivity" : "eyeSensitivity";
    }
    int sensitivity(Motion.Mode mode) {
        return Motion.boundedSensitivity(data.getInt(sensitivityKey(mode),Motion.DEFAULT_SENSITIVITY));
    }
    void saveSensitivity(Motion.Mode mode,int percent) {
        data.edit().putInt(sensitivityKey(mode),Motion.boundedSensitivity(percent)).apply();
    }
    Motion controller(Motion.Mode mode,Calibration calibration) {
        Motion controller=new Motion(mode,calibration,gesturePause());
        controller.sensitivity(sensitivity(mode));
        controller.options=options();
        return controller;
    }

    SessionOptions options() { return options(null); }
    static String assignment(String pkg,SessionOptions.Shortcut key) {
        return (pkg==null ? "" : pkg+"/")+"assign_"+key.name();
    }
    void train(PinchModel model) {
        data.edit().putFloat("close",model.close).putFloat("release",model.release).apply();
    }
    SessionOptions options(String pkg) {
        SessionOptions config=new SessionOptions();
        config.continuous=data.getBoolean("continuous",false);
        config.reading=data.getBoolean("reading",false);
        config.dwell=data.getBoolean("dwell",false);
        config.pinch=new PinchModel(data.getFloat("close",.27f),data.getFloat("release",.48f));
        for (SessionOptions.Shortcut key:SessionOptions.Shortcut.values()) {
            String global=data.getString(assignment(null,key),key.standard.name());
            config.assign(key,data.getString(assignment(pkg,key),global));
        }
        return config;
    }
    SessionOptions.Speed speed() {
        return SessionOptions.Speed.valueOf(data.getString("speed","BALANCED"));
    }
    boolean autoCenter() { return data.getBoolean("autoCenter",false); }
    boolean gesturePause() { return data.getBoolean("gesturePause",false); }
    boolean voice() { return data.getBoolean("voice",false); }
    private String axis() { return mode()==Motion.Mode.HEAD ? "head" : "eyes"; }
    Calibration cal(int rotation) { return Calibration.decode(data.getString(axis()+rotation,null)); }
    void save(int rotation, Calibration c) { data.edit().putString(axis()+rotation,c.encode()).apply(); }
    void clearEyes() {
        var edit=data.edit();
        for (int i=0;i<4;i++) edit.remove(axis()+i);
        edit.apply();
    }
    Set<String> selected() {
        return new HashSet<>(data.getStringSet("apps",Collections.emptySet()));
    }
    static String launcher(Context ctx) {
        Intent intent=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        var info=ctx.getPackageManager().resolveActivity(intent,PackageManager.MATCH_DEFAULT_ONLY);
        return info==null || info.activityInfo==null ? null : info.activityInfo.packageName;
    }
    static int rotation(Context ctx) {
        return ctx.getSystemService(WindowManager.class).getDefaultDisplay().getRotation();
    }
}
