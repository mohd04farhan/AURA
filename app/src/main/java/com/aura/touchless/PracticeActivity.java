package com.aura.touchless;

import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.ComponentActivity;
import androidx.camera.view.PreviewView;

import static com.aura.touchless.Ui.*;

/** Practice and calibration deliberately have no injection path. */
public final class PracticeActivity extends ComponentActivity implements Vision.Listener {
    private Prefs prefs;
    private Vision vision;
    private Motion.Mode mode;
    private Motion motion;
    private Calibration.Fit fit;
    private PinchModel.Trainer trainer;
    private PoseBank.Trainer poses;
    private Reach.Trainer reach;
    private Sketch sketch;
    private Board board;
    private final androidx.activity.result.ActivityResultLauncher<String> save=registerForActivityResult(
            new androidx.activity.result.contract.ActivityResultContracts.CreateDocument("image/png"),uri -> {
                if(uri==null || sketch==null || sketch.strokes.isEmpty()) return;
                var bitmap=sketch.bitmap(board.getWidth(),board.getHeight());
                new Thread(() -> {
                    boolean ok=false;
                    try(var out=getContentResolver().openOutputStream(uri)) {
                        ok=out!=null && bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out);
                    } catch(java.io.IOException | RuntimeException ignored) {}
                    finally { bitmap.recycle(); }
                    boolean success=ok;
                    runOnUiThread(() -> Toast.makeText(getApplicationContext(),
                            success ? "Drawing saved" : "Could not save drawing",Toast.LENGTH_SHORT).show());
                },"save-ink").start();
            });
    private PreviewView camera;
    private TypingPad pad;
    private SessionOptions.Stats metrics;
    private TextView status, detail;
    private int rotation, hits, taps;
    private long feedbackAt, lastFrame, displayAt;
    private float fps;
    private android.widget.Button retry;
    private String feedback;

    @Override public void onCreate(Bundle state) {
        theme(this);
        super.onCreate(state);
        prefs=new Prefs(this);
        rotation=Prefs.rotation(this);
        boolean calibrate=getIntent().getBooleanExtra("calibrate",false);
        if (getIntent().getBooleanExtra("train",false)) trainer=new PinchModel.Trainer();
        int slot=getIntent().getIntExtra("pose",-1);
        if(slot==0 || slot==1) poses=new PoseBank.Trainer(slot);
        if(getIntent().getBooleanExtra("reach",false)) reach=new Reach.Trainer();
        if(getIntent().getBooleanExtra("draw",false)) sketch=new Sketch();
        mode=trainer!=null || poses!=null || reach!=null || sketch!=null ? Motion.Mode.HAND : calibrate && prefs.mode()!=Motion.Mode.HEAD ? Motion.Mode.EYES : prefs.mode();
        Calibration cal=prefs.cal(rotation);
        if (calibrate || (!mode.manual() && cal==null)) fit=new Calibration.Fit();
        else motion=prefs.controller(mode,cal);
        if (motion!=null && getIntent().getBooleanExtra("typing",false)) { motion.options.reading=false; motion.options.eyeScroll=false; }
        FrameLayout outer=new FrameLayout(this);
        outer.setBackgroundColor(BG);
        safeInsets(outer);
        FrameLayout content=new FrameLayout(this);
        outer.addView(content);
        camera=new PreviewView(this);
        camera.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);
        camera.setScaleType(PreviewView.ScaleType.FILL_CENTER);
        content.addView(camera);
        View shade=new View(this);
        shade.setBackgroundColor(fit==null ? 0x6305101c : 0xbc05101c);
        content.addView(shade);
        if (fit==null && getIntent().getBooleanExtra("typing",false)) {
            pad=new TypingPad(this);
            var bounds=new FrameLayout.LayoutParams(-1,-1);
            bounds.setMargins(dp(this,8),dp(this,108),dp(this,8),dp(this,70));
            content.addView(pad,bounds);
        }
        board=new Board();
        if(sketch==null) content.addView(board);
        else {
            var canvasArea=new FrameLayout.LayoutParams(-1,-1);
            canvasArea.setMargins(0,dp(this,100),0,dp(this,76));
            content.addView(board,canvasArea);
            var tools=row(this);
            part(tools,button(this,"Undo",PANEL,v -> { sketch.undo(); board.invalidate(); }),1,0);
            part(tools,button(this,"Clear",PANEL,v -> { sketch.clear(); board.invalidate(); }),1,4);
            part(tools,button(this,"Save",MINT,v -> {
                if(!sketch.strokes.isEmpty()) save.launch("AURA-drawing.png");
                else Toast.makeText(this,"Draw a stroke first",Toast.LENGTH_SHORT).show();
            }),1,4);
            var toolsArea=new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM);
            toolsArea.setMargins(dp(this,8),0,dp(this,104),dp(this,12));
            content.addView(tools,toolsArea);
        }
        LinearLayout panel=stack(this,12);
        panel.setBackground(box(this,light ? 0xf7ffffff : 0xee101d2d,EDGE,16));
        status=text(this,fit==null ? "Practice" : mode==Motion.Mode.HEAD ? "Head calibration" : "Eye calibration",17,MINT,true);
        detail=text(this,"Starting front camera…",14,WHITE,false);
        add(panel,status,0); add(panel,detail,4);
        var panelParams=new FrameLayout.LayoutParams(-1,-2,Gravity.TOP);
        int gap=dp(this,12);
        panelParams.setMargins(gap,gap,gap,gap);
        content.addView(panel,panelParams);
        var exit=button(this,"Close",PANEL,v -> finish());
        var exitParams=new FrameLayout.LayoutParams(-2,-2,Gravity.END|Gravity.BOTTOM);
        exitParams.setMargins(gap,gap,gap,gap);
        content.addView(exit,exitParams);
        retry=button(this,"Retry",MINT,v -> recreate());
        retry.setVisibility(View.GONE);
        var retryParams=new FrameLayout.LayoutParams(-2,-2,Gravity.START|Gravity.BOTTOM);
        retryParams.setMargins(gap,gap,gap,gap);
        content.addView(retry,retryParams);
        setContentView(outer);
    }

    @Override protected void onStart() {
        super.onStart();
        if (TrackingService.live!=null || checkSelfPermission(android.Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED) {
            finish(); return;
        }
        if (motion!=null) motion.reset();
        vision=new Vision(this,mode,prefs.speed(),this);
        vision.start(this,camera,rotation);
        lastFrame=0; fps=0;
        metrics=new SessionOptions.Stats();
    }

    @Override public void waiting(String message) {
        if(vision!=null) vision.trace.set(null,null,0);
        if(sketch!=null) sketch.lift();
        if (motion!=null) { motion.reset(); board.park(); }
        detail.setText(message);
    }

    @Override public void sample(long time, Signals.Hand hand, Signals.Eyes eyes) {
        if (vision==null || isFinishing()) return;
        if (lastFrame>0 && time>lastFrame) {
            float instant=1000f/(time-lastFrame);
            fps=fps==0 ? instant : .8f*fps+.2f*instant;
        }
        lastFrame=time;
        if (rotation!=Prefs.rotation(this)) {
            recreate();
            return;
        }
        if(sketch!=null) {
            var cursor=sketch.sample(time,hand,motion.options.pinch,motion.options.reach);
            board.setCursor(cursor);
            status.setText(R.string.drawing);
            detail.setText(cursor.label);
            return;
        }
        if(poses!=null) {
            board.invalidate();
            int slot=poses.slot;
            if(poses.add(hand,time)) {
                float[] model=poses.fit(motion.options.poses.models[1-slot]);
                if(model==null) { failed("Overlapping or unsteady pose. Try a different shape."); return; }
                prefs.clearPose(slot,slot==0 ? SessionOptions.Shortcut.SHAPE_A : SessionOptions.Shortcut.SHAPE_B);
                prefs.data.edit().putString("pose"+slot,PoseBank.encode(model)).apply();
                Toast.makeText(this,"Pose saved. Open Tune and assign an action.",Toast.LENGTH_LONG).show();
                finish(); return;
            }
            status.setText(slot==0 ? "Learn pose A" : "Learn pose B");
            detail.setText(PoseBank.usable(hand) ? getString(R.string.training_count,poses.count,PoseBank.N)
                    : "Try three fingers up or pinky only. Keep thumb apart.");
            return;
        }
        if(reach!=null) {
            if(reach.add(hand,time)) {
                Reach r=reach.result();
                if(r==null) { failed("Use a wider reach and keep your hand steady."); return; }
                prefs.data.edit().putString("reach"+rotation,r.encode()).apply();
                Toast.makeText(this,"Hand range saved",Toast.LENGTH_SHORT).show();
                finish(); return;
            }
            status.setText(reach.step==0 ? "Point toward the upper left" : "Point toward the lower right");
            detail.setText(getString(R.string.training_count,reach.count,Reach.Trainer.N));
            var panel=(LinearLayout)status.getParent();
            var lp=(FrameLayout.LayoutParams)panel.getLayoutParams();
            int edge=reach.step==0 ? Gravity.BOTTOM : Gravity.TOP;
            if(lp.gravity!=edge) { lp.gravity=edge; lp.bottomMargin=dp(this,78); panel.setLayoutParams(lp); }
            board.invalidate();
            return;
        }
        if (trainer!=null) {
            board.invalidate();
            if (trainer.add(hand,time)) {
                var model=trainer.fit();
                if (model==null) { failed("Pinch samples overlap. Try slower, steady poses."); return; }
                prefs.train(model);
                Toast.makeText(this,"Personal pinch saved",Toast.LENGTH_SHORT).show();
                finish();
                return;
            }
            status.setText(trainer.step==0 ? "1 / 2   Point with thumb apart" : "2 / 2   Pinch thumb and index");
            detail.setText(getString(R.string.training_count,trainer.count,PinchModel.N));
            return;
        }
        if (fit!=null) {
            if (fit.add(eyes,time)) {
                Calibration cal=fit.result();
                if (cal==null) {
                    failed(mode==Motion.Mode.HEAD ? "Move your head gently toward each dot and return to center." : fit.problem);
                } else {
                    prefs.save(rotation,cal);
                    Toast.makeText(this,"Calibration saved. Try Practice.",Toast.LENGTH_LONG).show();
                    finish();
                }
                return;
            }
            String title=getString(R.string.calibration_step,fit.step+1);
            if (!title.contentEquals(status.getText())) status.setText(title);
            String help=eyes==null || !eyes.usable() ? "Face the camera with both eyes open." :
                    (mode==Motion.Mode.HEAD ? "Turn or nod toward each dot. Keep the phone still." :
                    fit.step==5 ? "Look back at center to check drift." : "Head still. Follow the mint dot.");
            if (!help.contentEquals(detail.getText())) detail.setText(help);
            // Keep instruction text away from the upper target.
            var panel=(LinearLayout)status.getParent();
            var lp=(FrameLayout.LayoutParams)panel.getLayoutParams();
            int edge=fit.step==3 ? Gravity.BOTTOM : Gravity.TOP;
            if (lp.gravity!=edge) {
                lp.gravity=edge;
                lp.bottomMargin=dp(this,78);
                panel.setLayoutParams(lp);
            }
            board.invalidate();
            return;
        }
        metrics.add(mode.manual() ? hand!=null : eyes!=null,
                (int)Math.max(0,SystemClock.elapsedRealtime()-time));
        Motion.Output out=motion.update(time,hand,eyes);
        board.setCursor(out);
        if (out.action!=Motion.Action.NONE) {
            feedbackAt=time;
            feedback=out.action.name()+"  •  simulated";
            if (out.action==Motion.Action.TAP) {
                taps++;
                boolean hit=pad==null ? board.hit() : pad.tap(board,board.px(),board.py());
                if (hit) hits++;
                feedback=pad!=null ? (hit ? "Key selected" : "Aim for a key") : hit ? "Target hit" : "Tap registered";
            }
        }
        if (time>=displayAt || out.action!=Motion.Action.NONE) {
            displayAt=time+650;
            String data=pad==null ? getString(R.string.score,hits,taps,Math.round(fps),metrics.average())
                    : metrics.display(fps);
            status.setText(data+(vision.gpu ? " · GPU" : " · CPU"));
        }
        String guide=time-feedbackAt<800 && feedback!=null ? feedback :
                out.label+(pad==null ? " · "+metrics.percent()+"% detected" : " · Local draft");
        if (!guide.contentEquals(detail.getText())) detail.setText(guide);
    }

    @Override public void delayed() {
        if(vision!=null) vision.trace.set(null,null,0);
        if(sketch!=null) sketch.lift();
        if (motion!=null) { motion.reset(); board.park(); }
        if (fit!=null) fit.add(null,SystemClock.elapsedRealtime());
        detail.setText(R.string.delayed);
    }

    @Override public void failed(String s) {
        release();
        board.setCursor(null);
        status.setText(R.string.try_again);
        detail.setText(s);
        retry.setVisibility(View.VISIBLE);
    }

    private void release() {

        if(vision!=null) vision.trace.set(null,null,0);
        if(sketch!=null) sketch.lift();
        if (vision!=null) vision.close();
        vision=null;
    }

    @Override protected void onStop() {
        release();
        board.setCursor(null);
        super.onStop();
    }

    private final class Board extends Pointer {
        final float[][] positions={{.5f,.5f},{.25f,.39f},{.73f,.6f},{.25f,.71f},{.76f,.36f}};
        Board() { super(PracticeActivity.this); }
        float[] target() {
            if(reach!=null) return Reach.TARGETS[Math.min(1,reach.step)];
            return fit==null ? positions[hits%positions.length] : Calibration.TARGETS[Math.min(fit.step,Calibration.TARGETS.length-1)];
        }
        boolean hit() {
            var point=target();
            return Math.hypot(px()-point[0]*getWidth(),py()-point[1]*getHeight())<37*density;
        }
        @Override protected void onDraw(Canvas c) {
            if(sketch!=null) { sketch.draw(c,getWidth(),getHeight()); super.onDraw(c); return; }
            if(vision!=null && fit==null && pad==null && reach==null)
                vision.trace.draw(c,getWidth(),getHeight(),density);
            if (pad!=null || trainer!=null || poses!=null) { super.onDraw(c); return; }
            var point=target();
            float x=point[0]*getWidth(), y=point[1]*getHeight();
            float r=(fit==null ? 37 : 22)*density;
            ink.setStyle(Paint.Style.FILL);
            ink.setColor(0xaa133d3c);
            c.drawCircle(x,y,r,ink);
            ink.setColor(MINT);
            c.drawCircle(x,y,5*density,ink);
            ink.setStyle(Paint.Style.STROKE);
            ink.setStrokeWidth(2*density);
            c.drawCircle(x,y,r,ink);
            if (fit!=null) {
                ink.setColor(WHITE);
                ink.setStrokeWidth(5*density);
                c.drawArc(x-r,y-r,x+r,y+r,-90,360f*fit.count/Calibration.SAMPLES,false,ink);
            }
            super.onDraw(c);
        }
    }
}
