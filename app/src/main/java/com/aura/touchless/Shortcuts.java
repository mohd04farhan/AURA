package com.aura.touchless;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;
import android.widget.*;
import java.util.function.Consumer;
import static com.aura.touchless.Ui.*;

final class Shortcuts {
    private static void choose(Activity a,Prefs prefs,Consumer<String> picked) {
        var packages=prefs.selected().toArray(new String[0]);
        if(packages.length==0) { Toast.makeText(a,"Choose apps in Control first",Toast.LENGTH_LONG).show(); return; }
        java.util.Arrays.sort(packages);
        String[] names=packages.clone();
        var pm=a.getPackageManager();
        for(int i=0;i<names.length;i++) {
            try { names[i]=pm.getApplicationLabel(pm.getApplicationInfo(packages[i],0))+"\n"+packages[i]; }
            catch(android.content.pm.PackageManager.NameNotFoundException ignored) {}
        }
        new AlertDialog.Builder(a).setTitle("Select a chosen app").setItems(names,(d,i) -> picked.accept(packages[i]))
                .setNegativeButton("Cancel",null).show();
    }
    static void favorite(Activity a,Prefs prefs) {
        choose(a,prefs,pkg -> {
            prefs.data.edit().putString("favorite",pkg).apply();
            Toast.makeText(a,"Assign Open favorite under Default gestures",Toast.LENGTH_LONG).show();
        });
    }
    static boolean launch(Context c) {
        var prefs=new Prefs(c);
        String pkg=prefs.data.getString("favorite",null);
        if(!Plan.allowedTarget(pkg) || !prefs.selected().contains(pkg)) return false;
        Intent launch=c.getPackageManager().getLaunchIntentForPackage(pkg);
        if(launch==null) return false;
        try { c.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return true; }
        catch(RuntimeException e) { return false; }
    }
    static void permission(Activity a) {
        new AlertDialog.Builder(a).setTitle("Optional manual brightness")
            .setMessage("Allow modifying system settings to adjust brightness in small steps. Auto brightness stays untouched. You can revoke this access in Settings.")
            .setNegativeButton("Cancel",null).setPositiveButton("Open settings",(d,i) -> {
                try { a.startActivity(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,Uri.parse("package:"+a.getPackageName()))); }
                catch(RuntimeException e) { Toast.makeText(a,"Settings unavailable",Toast.LENGTH_SHORT).show(); }
            }).show();
    }
    static boolean brightness(Context c,boolean up) {
        var r=c.getContentResolver();
        if(!Settings.System.canWrite(c)) return false;
        try {
            if(Settings.System.getInt(r,Settings.System.SCREEN_BRIGHTNESS_MODE)!=Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL) return false;
            int old=Settings.System.getInt(r,Settings.System.SCREEN_BRIGHTNESS);
            int value=up ? Math.min(255,old+14) : Math.max(20,old-14);
            return (up ? value>old : value<old) && Settings.System.putInt(r,Settings.System.SCREEN_BRIGHTNESS,value);
        } catch(Settings.SettingNotFoundException | RuntimeException e) { return false; }
    }
    static String key(String pkg,int rotation,boolean first) { return pkg+"/pad/"+rotation+(first ? "A" : "B"); }
    static void game(Activity a,Prefs prefs) {
        choose(a,prefs,pkg -> new AlertDialog.Builder(a).setTitle("One gesture, one tap")
                .setItems(new String[]{"Set point A","Set point B"},(d,i) -> {
                    String key=key(pkg,Prefs.rotation(a),i==0);
                    int point=prefs.data.getInt(key,i==0 ? 2070 : 8070);
                    var body=stack(a,16); body.setBackgroundColor(BG);
                    var x=new SeekBar(a); var y=new SeekBar(a);
                    var label=text(a,"",17,WHITE,true);
                    Runnable update=() -> label.setText("From left "+(x.getProgress()+5)+"%   •   From top "+(y.getProgress()+5)+"%");
                    add(body,label,0);
                    for(var bar:new SeekBar[]{x,y}) {
                        bar.setMax(90); bar.setProgress((bar==x ? point/100 : point%100)-5);
                        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                            public void onProgressChanged(SeekBar b,int n,boolean user) { update.run(); }
                            public void onStartTrackingTouch(SeekBar b) {}
                            public void onStopTrackingTouch(SeekBar b) {}
                        });
                        add(body,bar,18);
                    }
                    update.run();
                    add(body,text(a,"Current orientation only. Assign this point in App gesture profiles. Use in games that permit accessibility controls.",14,MUTED,false),12);
                    new AlertDialog.Builder(a).setTitle(i==0 ? "Game point A" : "Game point B")
                            .setView(body).setNegativeButton("Cancel",null)
                            .setNeutralButton("Clear",(dialog,k) -> prefs.data.edit().remove(key).apply())
                            .setPositiveButton("Save",(dialog,k) -> prefs.data.edit().putInt(key,100*(x.getProgress()+5)+y.getProgress()+5).apply()).show();
                }).show());
    }
}
