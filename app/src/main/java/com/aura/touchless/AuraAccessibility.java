package com.aura.touchless;
import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.view.accessibility.AccessibilityEvent;
public class AuraAccessibility extends AccessibilityService {
 private static volatile AuraAccessibility instance;
 protected void onServiceConnected(){instance=this;}
 public void onAccessibilityEvent(AccessibilityEvent e){}
 public void onInterrupt(){}
 public void onDestroy(){instance=null;super.onDestroy();}
 public static boolean available(){return instance!=null;}
 public static boolean tap(float x,float y){AuraAccessibility s=instance;if(s==null)return false;Path p=new Path();p.moveTo(x,y);return s.dispatchGesture(new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(p,0,80)).build(),null,null);}
 public static boolean swipe(float x,float y,float endX,float endY){AuraAccessibility s=instance;if(s==null)return false;Path p=new Path();p.moveTo(x,y);p.lineTo(endX,endY);return s.dispatchGesture(new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(p,0,350)).build(),null,null);}
 public static boolean home(){AuraAccessibility s=instance;return s!=null&&s.performGlobalAction(GLOBAL_ACTION_HOME);}
 public static boolean back(){AuraAccessibility s=instance;return s!=null&&s.performGlobalAction(GLOBAL_ACTION_BACK);}
}