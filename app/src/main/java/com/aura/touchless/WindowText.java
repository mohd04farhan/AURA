package com.aura.touchless;

import android.accessibilityservice.AccessibilityService;
import android.graphics.Bitmap;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import java.util.function.Consumer;

/** One selected window, one request. Never capture the entire display. */
@androidx.annotation.RequiresApi(34)
final class WindowText {
    static void read(Lens lens,int window,Consumer<String> done) {
        try {
            lens.takeScreenshotOfWindow(window,lens.getMainExecutor(),new AccessibilityService.TakeScreenshotCallback() {
                @Override public void onFailure(int code) { done.accept(null); }
                @Override public void onSuccess(AccessibilityService.ScreenshotResult r) {
                    try(var buffer=r.getHardwareBuffer()) {
                        Bitmap hw=Bitmap.wrapHardwareBuffer(buffer,r.getColorSpace());
                        if(hw==null) { done.accept(null); return; }
                        Bitmap image=hw.copy(Bitmap.Config.ARGB_8888,false);
                        hw.recycle();
                        if(image==null) { done.accept(null); return; }
                        var reader=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
                        reader.process(InputImage.fromBitmap(image,0)).addOnCompleteListener(result -> {
                            image.recycle(); reader.close();
                            done.accept(result.isSuccessful() ? result.getResult().getText() : null);
                        });
                    } catch(RuntimeException e) { done.accept(null); }
                }
            });
        } catch(RuntimeException e) { done.accept(null); }
    }
}
