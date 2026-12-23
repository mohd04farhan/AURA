package com.aura.touchless;
import android.Manifest;
import android.os.Bundle;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import androidx.activity.ComponentActivity;
import androidx.camera.core.*;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import com.google.mediapipe.framework.image.BitmapImageBuilder;
import com.google.mediapipe.tasks.core.BaseOptions;
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker;
import java.util.concurrent.Executors;
public class MainActivity extends ComponentActivity {
 PreviewView preview; TextView status; Dot dot; HandLandmarker model; ProcessCameraProvider camera;
 final java.util.concurrent.ExecutorService worker=Executors.newSingleThreadExecutor();
 volatile boolean running;
 public void onCreate(Bundle b){super.onCreate(b); FrameLayout root=new FrameLayout(this);preview=new PreviewView(this);root.addView(preview);dot=new Dot();root.addView(dot);LinearLayout panel=new LinearLayout(this);panel.setOrientation(1);panel.setPadding(24,80,24,16);panel.setBackgroundColor(0xCC102030);status=new TextView(this);status.setTextColor(0xFF67E8F9);status.setText("AURA | Ready");panel.addView(status);Button btn=new Button(this);btn.setText("Start / Stop");panel.addView(btn);root.addView(panel,new FrameLayout.LayoutParams(-1,-2,Gravity.TOP));setContentView(root);btn.setOnClickListener(v->{if(running){running=false;if(camera!=null)camera.unbindAll();dot.visible=false;dot.invalidate();status.setText("Paused");}else if(checkSelfPermission(Manifest.permission.CAMERA)!=0)requestPermissions(new String[]{Manifest.permission.CAMERA},1);else start();});}
 public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(r==1&&g.length>0&&g[0]==0)start();}
 void start(){try{if(model==null)model=HandLandmarker.createFromOptions(this,HandLandmarker.HandLandmarkerOptions.builder().setBaseOptions(BaseOptions.builder().setModelAssetPath("hand_landmarker.task").build()).build());running=true;var f=ProcessCameraProvider.getInstance(this);f.addListener(()->{try{if(!running)return;camera=f.get();Preview p=new Preview.Builder().build();p.setSurfaceProvider(preview.getSurfaceProvider());ImageAnalysis a=new ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build();a.setAnalyzer(worker,this::track);camera.unbindAll();camera.bindToLifecycle(this,CameraSelector.DEFAULT_FRONT_CAMERA,p,a);status.setText("Show your hand");}catch(Exception e){running=false;status.setText(e.toString());}},ContextCompat.getMainExecutor(this));}catch(Exception e){running=false;status.setText(e.toString());}}
 void track(ImageProxy frame){try{if(!running)return;Bitmap raw=frame.toBitmap();Matrix m=new Matrix();m.postRotate(frame.getImageInfo().getRotationDegrees());Bitmap rotated=Bitmap.createBitmap(raw,0,0,raw.getWidth(),raw.getHeight(),m,true);var result=model.detect(new BitmapImageBuilder(rotated).build());if(result.landmarks().isEmpty()){runOnUiThread(()->{dot.visible=false;dot.invalidate();});return;}var pts=result.landmarks().get(0);var i=pts.get(8);var t=pts.get(4);boolean pinch=Math.hypot(i.x()-t.x(),i.y()-t.y())<.04;runOnUiThread(()->{if(!running)return;dot.x=1-i.x();dot.y=i.y();dot.pinch=pinch;dot.visible=true;dot.invalidate();status.setText(pinch?"Pinch detected":"Hand detected");});}catch(Exception e){runOnUiThread(()->status.setText(e.toString()));}finally{frame.close();}}
 class Dot extends View{float x,y;boolean visible,pinch;Paint p=new Paint(3);Dot(){super(MainActivity.this);}protected void onDraw(Canvas c){if(visible){p.setColor(pinch?0xFF00FF88:0xFF67E8F9);c.drawCircle(x*getWidth(),y*getHeight(),20,p);}}}
 protected void onDestroy(){running=false;if(camera!=null)camera.unbindAll();worker.execute(()->{if(model!=null)model.close();});worker.shutdown();super.onDestroy();}
}
