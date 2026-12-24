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
        return mode==Motion.Mode.HAND ? "handSensitivity" : "eyeSensitivity";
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

    SessionOptions options() {
        SessionOptions config=new SessionOptions();
        config.continuous=data.getBoolean("continuous",false);
        for (SessionOptions.Shortcut key:SessionOptions.Shortcut.values())
            config.assign(key,data.getString("assign_"+key.name(),key.standard.name()));
        return config;
    }
    SessionOptions.Speed speed() {
        return SessionOptions.Speed.valueOf(data.getString("speed","BALANCED"));
    }
    boolean autoCenter() { return data.getBoolean("autoCenter",false); }
    boolean gesturePause() { return data.getBoolean("gesturePause",false); }
    boolean voice() { return data.getBoolean("voice",false); }
    Calibration cal(int rotation) { return Calibration.decode(data.getString("eyes"+rotation,null)); }
    void save(int rotation, Calibration c) { data.edit().putString("eyes"+rotation,c.encode()).apply(); }
    void clearEyes() {
        var edit=data.edit();
        for (int i=0;i<4;i++) edit.remove("eyes"+i);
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
