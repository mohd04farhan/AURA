package com.aura.touchless;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Language models and speech can propose a plan, never grant execution privileges. */
final class Plan {
    enum Kind { TAP, DRAFT, DOWN, UP, READ }
    static final class Step {
        final Kind kind;
        final String text;
        Step(Kind k,String t) { kind=k; text=t; }
        String describe() {
            return switch(kind) {
                case TAP -> "Tap “"+text+"”";
                case DRAFT -> "Draft “"+text+"” in an empty field";
                case UP -> "Scroll up";
                case DOWN -> "Scroll down";
                case READ -> "Read visible text locally";
            };
        }
    }
    private static final Pattern SENSITIVE=Pattern.compile(
        "(?iu)\\b(password|passcode|otp|pin|verification code|log ?in|sign ?in|sign ?up|credit card|cvv|upi|banking|payment|pay|wallet|transfer|checkout|purchase|biometric|two.factor|पासवर्ड|भुगतान)\\b");
    private static final Pattern SAFE_LABEL=Pattern.compile(
        "(?iu)(search|find|results|explore|home|library|history|recent|recent files|favorites|favourites|bookmarks|notes|new note|browse|categories|videos|shorts|playlists|photos|albums|maps|directions|playlist|latest|next page|previous page|details|description|more info|show more|read more|contents|chapters|खोजें|होम)");
    final List<Step> steps;
    private Plan(List<Step> steps) { this.steps=Collections.unmodifiableList(steps); }
    static String normalized(CharSequence v) {
        return v==null ? "" : v.toString().replaceAll("\\s+"," ").trim().toLowerCase(Locale.ROOT);
    }
    static boolean matchesLabel(String label, CharSequence text, CharSequence description) {
        String a=normalized(text), b=normalized(description);
        return (a.isEmpty() || label.equals(a)) && (b.isEmpty() || label.equals(b));
    }
    static boolean sensitive(CharSequence s) { return s!=null && SENSITIVE.matcher(s).find(); }
    static boolean allowedTarget(String pkg) {
        return Guard.selectable(pkg) && !pkg.toLowerCase(Locale.ROOT).matches(".*(finance|paypal|cashapp|authentic|keychain|vault|otp|paytm|gpay|locker|crypto|paybank).*");
    }
    static Plan parse(String source) {
        if(source==null || source.length()>320 || sensitive(source) ||
                source.matches("(?s).*[\\p{Cc}\\p{Cf}].*")) return null;
        String[] parts=source.trim().split("(?i)\\s+(?:and then|then|phir|fir|फिर)\\s+",-1);
        if(parts.length>4) return null;
        var steps=new ArrayList<Step>();
        for(int i=0;i<parts.length;i++) {
            String raw=parts[i].trim().replaceFirst("(?i)^please\\s+","").trim();
            String key=normalized(raw).replaceFirst("[.!?]$","");
            boolean last=i==parts.length-1;
            if(key.matches("scroll down|go down|neeche (jao|karo)|नीचे जाओ")) steps.add(new Step(Kind.DOWN,""));
            else if(key.matches("scroll up|go up|upar (jao|karo)|ऊपर जाओ")) steps.add(new Step(Kind.UP,""));
            else if(last && key.matches("read screen|read this|screen padho|स्क्रीन पढ़ो")) steps.add(new Step(Kind.READ,""));
            else if(key.startsWith("tap ") || key.startsWith("click ")) {
                String label=key.substring(key.indexOf(' ')+1);
                if(!SAFE_LABEL.matcher(label).matches()) return null;
                steps.add(new Step(Kind.TAP,label));
            } else if(last && key.matches("(type|draft|likho|लिखो|search for) .+")) {
                String value=raw.replaceFirst("(?iu)^(type|draft|likho|लिखो|search for)\\s+","").trim();
                if(value.isEmpty() || value.length()>160 || value.matches(".*[0-9]{4,}.*")) return null;
                if(key.startsWith("search for ")) steps.add(new Step(Kind.TAP,"search"));
                steps.add(new Step(Kind.DRAFT,value));
            } else return null;
        }
        return steps.size()<=4 ? new Plan(steps) : null;
    }
    String describe() {
        var b=new StringBuilder();
        for(int i=0;i<steps.size();i++) b.append(i+1).append(". ").append(steps.get(i).describe()).append('\n');
        return b.toString();
    }
}
