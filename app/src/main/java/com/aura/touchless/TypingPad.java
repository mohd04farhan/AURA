package com.aura.touchless;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Locale;
import static com.aura.touchless.Ui.*;

/** A local draft. Does not open or inspect any other app's input connection. */
final class TypingPad extends LinearLayout {
    private static final String LETTERS="abcdefghijklmnopqrstuvwxyz.,?!";
    private static final String SYMBOLS="1234567890+-*/=()@#%&:;_[]'<>$";
    private final ArrayList<Button> keys=new ArrayList<>();
    private final StringBuilder draft=new StringBuilder();
    private final TextView preview;
    private boolean upper,numeric;
    TypingPad(Context c) {
        super(c);
        setOrientation(VERTICAL);
        setBackground(box(c,0xf908101a,EDGE,18));
        int pad=dp(c,6);
        setPadding(pad,pad,pad,pad);
        preview=text(c,"Type here · Copy when ready",18,MINT,true);
        preview.setSingleLine(true);
        preview.setEllipsize(TextUtils.TruncateAt.START);
        preview.setGravity(Gravity.CENTER_VERTICAL);
        preview.setPadding(pad,0,pad,0);
        addView(preview,-1,dp(c,40));
        for (int i=0;i<5;i++) {
            var line=line();
            for (int j=0;j<6;j++) key(line,"",1);
        }
        var bottom=line();
        for (String s:new String[]{"Shift","123","Space","Del","Copy"})
            key(bottom,s,s.equals("Space") ? 1.3f : 1);
        labels();
    }
    private LinearLayout line() {
        LinearLayout line=row(getContext());
        LayoutParams p=new LayoutParams(-1,0,1);
        p.topMargin=dp(getContext(),4);
        addView(line,p);
        return line;
    }
    private void key(LinearLayout line,String s,float weight) {
        Button b=button(getContext(),s,s.equals("Copy") ? MINT : PANEL,
                v -> press(((Button)v).getText().toString()));
        b.setPadding(0,0,0,0);
        b.setSingleLine(true);
        b.setTextSize(s.isEmpty() ? 18 : 13);
        LayoutParams p=new LayoutParams(0,-1,weight);
        if (line.getChildCount()>0) p.setMarginStart(dp(getContext(),4));
        line.addView(b,p);
        keys.add(b);
    }
    private void labels() {
        String symbols=numeric ? SYMBOLS : upper ? LETTERS.toUpperCase(Locale.ROOT) : LETTERS;
        for (int i=0;i<30;i++) keys.get(i).setText(symbols.substring(i,i+1));
        keys.get(31).setText(numeric ? "ABC" : "123");
        keys.get(30).setEnabled(!numeric);
        skin(keys.get(30),upper && !numeric ? MINT : PANEL);
    }
    String draft() { return draft.toString(); }
    private void press(String key) {
        switch (key) {
            case "Shift": upper=!upper; labels(); return;
            case "123": case "ABC": numeric=!numeric; labels(); return;
            case "Del": if (draft.length()>0) draft.deleteCharAt(draft.length()-1); break;
            case "Copy":
                if (draft.length()>0) {
                    getContext().getSystemService(ClipboardManager.class)
                            .setPrimaryClip(ClipData.newPlainText("AURA draft",draft()));
                    Toast.makeText(getContext(),"Draft copied",Toast.LENGTH_SHORT).show();
                }
                return;
            default: if (draft.length()<1000) draft.append(key.equals("Space") ? " " : key);
        }
        preview.setText(draft.length()==0 ? "Type here · Copy when ready" : draft());
    }

    boolean tap(View cursor,float x,float y) {
        int[] at=new int[2];
        cursor.getLocationOnScreen(at);
        x+=at[0]; y+=at[1];
        for (Button b:keys) {
            b.getLocationOnScreen(at);
            if (b.isShown() && b.isEnabled() && x>=at[0] && y>=at[1] &&
                    x<at[0]+b.getWidth() && y<at[1]+b.getHeight()) return b.performClick();
        }
        return false;
    }
}
