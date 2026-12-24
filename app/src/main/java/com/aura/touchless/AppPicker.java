package com.aura.touchless;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.HashSet;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Consumer;
import static com.aura.touchless.Ui.*;

/** Explicit snapshot of selectable launcher apps. No wildcard or automatic opt-in. */
final class AppPicker {
    static void open(Activity activity,Prefs prefs,Runnable refresh) {
        var pm=activity.getPackageManager();
        var apps=new TreeMap<String,String>(String.CASE_INSENSITIVE_ORDER);
        String home=Prefs.launcher(activity);
        Set<String> seen=new HashSet<>();
        var intent=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (var info:pm.queryIntentActivities(intent,0)) {
            String pkg=info.activityInfo.packageName;
            if (Guard.selectable(pkg) && !pkg.equals(home) && seen.add(pkg))
                apps.put(info.loadLabel(pm)+"\n"+pkg,pkg);
        }
        show(activity,apps,prefs.selected(),selection -> {
            prefs.data.edit().putStringSet("apps",selection).apply();
            refresh.run();
        });
    }

    static AlertDialog show(Activity a,TreeMap<String,String> apps,Set<String> initial,
                            Consumer<Set<String>> save) {
        String[] names=apps.keySet().toArray(new String[0]);
        String[] packages=apps.values().toArray(new String[0]);
        boolean[] checked=new boolean[names.length];
        for (int i=0;i<packages.length;i++) checked[i]=initial.contains(packages[i]);

        LinearLayout header=stack(a,16);
        header.setBackgroundColor(PANEL);
        add(header,text(a,"Allow gestures in",20,WHITE,true),0);
        CheckBox all=new CheckBox(a);
        all.setTextColor(MINT);
        all.setMinHeight(dp(a,48));
        all.setEnabled(packages.length!=0);
        add(header,all,0);
        TextView help=text(a,"Home is included. Sensitive apps may be filtered. Review this list before saving.",13,MUTED,false);
        add(header,help,0);

        Runnable sync=() -> {
            int count=0;
            for (boolean selected:checked) if (selected) count++;
            boolean full=count>0 && count==checked.length;
            all.setChecked(full);
            all.setText(a.getString(full ? R.string.clear_all : R.string.select_all,count,checked.length));
        };
        sync.run();
        AlertDialog dialog=new AlertDialog.Builder(a).setCustomTitle(header)
                .setMultiChoiceItems(names,checked,(d,i,on) -> {
                    checked[i]=on;
                    sync.run();
                })
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Save",(d,button) -> {
                    Set<String> selection=new HashSet<>();
                    for (int i=0;i<packages.length;i++) {
                        if (checked[i] && Guard.selectable(packages[i])) selection.add(packages[i]);
                    }
                    save.accept(selection);
                }).create();
        all.setOnClickListener(view -> {
            boolean on=all.isChecked();
            ListView list=dialog.getListView();
            for (int i=0;i<packages.length;i++) {
                checked[i]=on;
                list.setItemChecked(i,on);
            }
            sync.run();
        });
        dialog.show();
        return dialog;
    }

    private AppPicker() {}
}
