package com.aura.touchless;

import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;

import java.util.function.Consumer;

/** Explicit, single-utterance recognition with no cloud fallback or transcript history. */
final class Voice implements RecognitionListener {
    private SpeechRecognizer recognizer;
    private Consumer<String> callback;
    private Consumer<Float> level;

    static boolean available(Context ctx) {
        return Build.VERSION.SDK_INT>=31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx);
    }

    void start(Context ctx, Consumer<Motion.Action> done) {
        recognize(ctx,s -> done.accept(Motion.spoken(s)),null);
    }
    void recognize(Context ctx,Consumer<String> done,Consumer<Float> rms) {
        callback=done;
        level=rms;
        if (!available(ctx)) {
            finish("");
            return;
        }
        try {
            recognizer=SpeechRecognizer.createOnDeviceSpeechRecognizer(ctx);
            recognizer.setRecognitionListener(this);
            Intent query=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE,"en-IN")
                    .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,true)
                    .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,1);
            recognizer.startListening(query);
        } catch (RuntimeException e) {
            finish("");
        }
    }

    private void finish(String action) {
        var done=callback;
        cancel();
        if (done!=null) done.accept(action);
    }
    void cancel() {
        callback=null; level=null;
        if (recognizer!=null) {
            SpeechRecognizer previous=recognizer;
            recognizer=null;
            previous.destroy();
        }
    }

    @Override public void onResults(Bundle results) {
        var words=results==null ? null : results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        finish(words==null || words.isEmpty() ? "" : words.get(0));
    }
    @Override public void onError(int error) { finish(""); }
    @Override public void onReadyForSpeech(Bundle params) {}
    @Override public void onBeginningOfSpeech() {}
    @Override public void onRmsChanged(float value) { if(level!=null) level.accept(value); }
    @Override public void onBufferReceived(byte[] buffer) {}
    @Override public void onEndOfSpeech() {}
    @Override public void onPartialResults(Bundle results) {}
    @Override public void onEvent(int type,Bundle params) {}
}
