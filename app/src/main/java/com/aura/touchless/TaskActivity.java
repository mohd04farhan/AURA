package com.aura.touchless;

import android.Manifest;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.WindowManager;
import android.widget.*;
import androidx.activity.ComponentActivity;
import java.util.TreeMap;
import static com.aura.touchless.Ui.*;

/** The approved text is snapshotted before the target app opens. */
public final class TaskActivity extends ComponentActivity {
    private Prefs prefs;
    private String chosen, label;
    private TextView status;
    private Button target, speak, nano;
    private EditText editor;
    private Voice voice;
    private Wave wave;
    private int generation;
    private final android.os.Handler ui=new android.os.Handler(android.os.Looper.getMainLooper());
    private Thread worker;

    @Override protected void onCreate(Bundle state) {
        theme(this);
        super.onCreate(state);
        prefs=new Prefs(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        var scroller=new ScrollView(this);
        safeInsets(scroller);
        scroller.setBackgroundColor(BG);
        var body=stack(this,20);
        scroller.addView(body); setContentView(scroller);
        var top=row(this);
        part(top,text(this,"AURA   /   ASSIST",13,MINT,true),1,0);
        top.addView(button(this,"Close",PANEL,v -> finish()));
        add(body,top,4);
        add(body,text(this,"What should I do?",27,WHITE,true),14);
        add(body,text(this,"Choose one app. Review up to four actions. No automatic sending, purchases or sign-in.",15,MUTED,false),6);
        target=button(this,"Choose a task app",EDGE,v -> select());
        add(body,target,18);
        var console=stack(this,14);
        console.setBackground(box(this,PANEL,EDGE,22));
        editor=new EditText(this);
        editor.setTextColor(WHITE); editor.setHintTextColor(MUTED);
        editor.setTextSize(18); editor.setMinLines(2);
        editor.setHint("Tap Search then type Python tutorial");
        editor.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(320)});
        editor.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        editor.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        editor.setSaveEnabled(false);
        add(console,editor,0);
        wave=new Wave();
        console.addView(wave,-1,dp(this,32));
        var tools=row(this);
        speak=button(this,"Speak",BG,v -> listen());
        nano=button(this,"Suggest with AI",BG,v -> suggest());
        part(tools,speak,1,0); part(tools,nano,1.5f,6);
        add(console,tools,8);
        add(console,button(this,"Review steps",MINT,v -> review()),8);
        add(body,console,14);
        status=text(this,"",14,AMBER,false);
        add(body,status,10);
        add(body,text(this,"Try a command",16,WHITE,true),14);
        for(String example:new String[]{"Search for Python tutorial","Scroll down then read screen","Tap Library","Read screen"}) {
            add(body,button(this,example,PANEL,v -> editor.setText(example)),6);
        }
        add(body,text(this,"Read screen shows text here on your phone. Android 14+ can capture one app window for local OCR. Other versions use accessible text. Keep private pages closed.",14,MUTED,false),16);
        add(body,text(this,"Speak uses offline English (India). AI suggestions need an available Gemini Nano model. You can always write the steps yourself.",14,MUTED,false),10);
        add(body,button(this,"Task access settings",EDGE,v -> explain()),10);
        add(body,button(this,"Manage chosen apps",PANEL,v -> AppPicker.open(this,prefs,this::resetTarget)),6);
    }
    private void resetTarget() { chosen=label=null; target.setText("Choose a task app"); }
    private void select() {
        var choices=new TreeMap<String,String>(String.CASE_INSENSITIVE_ORDER);
        var pm=getPackageManager();
        for(String pkg:prefs.selected()) {
            if(!Plan.allowedTarget(pkg) || pm.getLaunchIntentForPackage(pkg)==null) continue;
            try { choices.put(pm.getApplicationLabel(pm.getApplicationInfo(pkg,0))+"\n"+pkg,pkg); }
            catch(PackageManager.NameNotFoundException ignored) {}
        }
        if(choices.isEmpty()) { AppPicker.open(this,prefs,this::resetTarget); return; }
        String[] items=choices.keySet().toArray(new String[0]);
        new AlertDialog.Builder(this).setTitle("Choose one app").setItems(items,(d,i) -> {
            chosen=choices.get(items[i]); label=items[i]; target.setText(label);
        }).setNegativeButton("Cancel",null).show();
    }
    private void explain() {
        new AlertDialog.Builder(this).setTitle("Optional task access")
                .setMessage("Enable AURA 6 • Task access only if you want reviewed tasks. It can inspect controls, scroll, tap navigation and draft text. Read screen can take a window image for local OCR. No cloud upload. Stop from the overlay or disable this service in Accessibility.")
                .setNegativeButton("Cancel",null).setPositiveButton("Open settings",(d,i) ->
                        startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))).show();
    }
    private void review() {
        if(chosen==null || !prefs.selected().contains(chosen)) { select(); return; }
        Plan plan=Plan.parse(editor.getText().toString());
        if(plan==null) { status.setText("Unsupported steps. Try an example or use a short navigation label. No sensitive commands."); return; }
        if(Lens.service==null) { explain(); return; }
        String pkg=chosen;
        var dialog=new AlertDialog.Builder(this).setTitle("Run in "+label.split("\n")[0]+"?")
                .setMessage(pkg+"\n\n"+plan.describe()+"\nStop from the floating panel. Drafts can be saved by the receiving app. Read screen uses local text extraction.")
                .setNegativeButton("Cancel",null).setPositiveButton("Run task",(d,i) -> {
                    var launch=getPackageManager().getLaunchIntentForPackage(pkg);
                    Lens lens=Lens.service;
                    if(launch==null || lens==null || !lens.begin(pkg,plan)) {
                        status.setText("Check the selected app and stop other sessions."); return;
                    }
                    try { startActivity(launch); }
                    catch(RuntimeException e) { lens.cancel("Could not open app"); status.setText(Lens.outcome); }
                }).create();
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.show();
    }
    private void listen() {
        if(voice!=null) { stopListening(); status.setText("Mic off"); return; }
        if(!Voice.available(this)) { status.setText("Offline speech unavailable. Type a command."); return; }
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},43); return;
        }
        voice=new Voice(); speak.setText("Cancel"); status.setText("Listening for one task…");
        ui.postDelayed(timeout,10000);
        voice.recognize(this,s -> {
            stopListening();
            if(s==null || s.isEmpty()) status.setText("No speech recognized. Try again or type.");
            else { editor.setText(s); status.setText("Review your words before running."); }
        },wave::addLevel);
    }
    private final Runnable timeout=() -> { stopListening(); status.setText("Mic timed out"); };
    private void stopListening() {
        ui.removeCallbacks(timeout);
        if(voice!=null) voice.cancel();
        voice=null; speak.setText("Speak"); wave.clear();
    }
    private void suggest() {
        String input=editor.getText().toString().trim();
        if(input.isEmpty() || Plan.sensitive(input)) { status.setText("Enter a non-sensitive task first."); return; }
        stopListening();
        int id=++generation;
        nano.setEnabled(false); status.setText("Checking on-device AI…");
        worker=new Thread(() -> {
            String candidate=null;
            try { candidate=Nano.plan(input); }
            catch(Exception | LinkageError ignored) {}
            String suggestion=candidate==null ? null : candidate.trim();
            runOnUiThread(() -> {
                if(isDestroyed() || id!=generation) return;
                nano.setEnabled(true);
                if(!input.equals(editor.getText().toString().trim())) { status.setText("Task changed. Suggest again."); return; }
                if(Plan.parse(suggestion)==null) {
                    status.setText(suggestion==null ? "Gemini Nano unavailable. Try a command below." : "Suggestion unsupported. Use a command below."); return;
                }
                editor.setText(suggestion); status.setText("AI draft only. Check the steps and the text.");
            });
        },"local-plan");
        worker.start();
    }
    @Override protected void onResume() {
        super.onResume();
        status.setText(Lens.service==null ? "Optional task access is off" : Lens.outcome);
    }
    @Override protected void onStop() {
        generation++;
        if(worker!=null) worker.interrupt();
        if(nano!=null) nano.setEnabled(true);
        stopListening();
        super.onStop();
    }
    private final class Wave extends View {
        final float[] samples=new float[39];
        final android.graphics.Paint ink=new android.graphics.Paint(1);
        Wave() { super(TaskActivity.this); ink.setColor(MINT); ink.setStrokeCap(android.graphics.Paint.Cap.ROUND); }
        void clear() { java.util.Arrays.fill(samples,0); invalidate(); }
        void addLevel(float value) {
            System.arraycopy(samples,1,samples,0,samples.length-1);
            samples[samples.length-1]=Math.max(0,Math.min(1,(value+3)/14));
            invalidate();
        }
        @Override protected void onDraw(android.graphics.Canvas c) {
            float step=(float)getWidth()/samples.length, mid=getHeight()*.5f;
            ink.setStrokeWidth(step*.42f);
            for(int i=0;i<samples.length;i++) {
                float x=(i+.5f)*step,r=1+samples[i]*mid*.8f;
                c.drawLine(x,mid-r,x,mid+r,ink);
            }
        }
    }
}
