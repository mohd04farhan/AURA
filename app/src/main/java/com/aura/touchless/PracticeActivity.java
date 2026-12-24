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
    private PreviewView camera;
    private Board board;
    private TextView status, detail;
    private int rotation, hits, taps;
    private long feedbackAt, lastFrame, displayAt;
    private float fps;
    private android.widget.Button retry;
    private String feedback;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs=new Prefs(this);
        rotation=Prefs.rotation(this);
        boolean calibrate=getIntent().getBooleanExtra("calibrate",false);
        mode=calibrate ? Motion.Mode.EYES : prefs.mode();
        Calibration cal=prefs.cal(rotation);
        if (calibrate || (mode!=Motion.Mode.HAND && cal==null)) fit=new Calibration.Fit();
        else motion=new Motion(mode,cal,prefs.gesturePause());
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
        board=new Board();
        content.addView(board);
        LinearLayout panel=stack(this,12);
        panel.setBackground(box(this,0xee101d2d,EDGE,16));
        status=text(this,fit==null ? "Practice" : "Eye calibration",17,MINT,true);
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
        vision=new Vision(this,mode,prefs.saver(),this);
        vision.start(this,camera,rotation);
        lastFrame=0;
    }

    @Override public void waiting(String message) {
        board.setCursor(null);
        if (motion!=null) motion.reset();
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
        if (fit!=null) {
            if (fit.add(eyes,time)) {
                Calibration cal=fit.result();
                if (cal==null) {
                    failed(fit.problem);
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
                    (fit.step==5 ? "Look back at center to check drift." : "Head still. Follow the mint dot.");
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
        Motion.Output out=motion.update(time,hand,eyes);
        board.setCursor(out);
        if (out.action!=Motion.Action.NONE) {
            feedbackAt=time;
            feedback=out.action.name()+"  •  simulated";
            if (out.action==Motion.Action.TAP) {
                taps++;
                boolean hit=board.hit();
                if (hit) hits++;
                feedback=hit ? "Target hit" : "Tap registered";
            }
        }
        if (time>=displayAt || out.action!=Motion.Action.NONE) {
            displayAt=time+650;
            status.setText(getString(R.string.score,hits,taps,Math.round(fps),
                    Math.max(0,SystemClock.elapsedRealtime()-time)));
        }
        String guide=time-feedbackAt<800 && feedback!=null ? feedback :
                out.label+"  ·  Aim for the mint circle";
        if (!guide.contentEquals(detail.getText())) detail.setText(guide);
    }

    @Override public void delayed() {
        board.setCursor(null);
        if (motion!=null) motion.reset();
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

        if (vision!=null) vision.close();
        vision=null;
    }

    @Override protected void onStop() {
        release();
        super.onStop();
    }

    private final class Board extends Pointer {
        final float[][] positions={{.5f,.5f},{.25f,.39f},{.73f,.6f},{.25f,.71f},{.76f,.36f}};
        Board() { super(PracticeActivity.this); }
        float[] target() {
            return fit==null ? positions[hits%positions.length] : Calibration.TARGETS[Math.min(fit.step,Calibration.TARGETS.length-1)];
        }
        boolean hit() {
            var point=target();
            return Math.hypot(px()-point[0]*getWidth(),py()-point[1]*getHeight())<37*density;
        }
        @Override protected void onDraw(Canvas c) {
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
