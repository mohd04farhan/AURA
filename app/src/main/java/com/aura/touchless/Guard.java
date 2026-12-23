package com.aura.touchless;

import java.util.Locale;
import java.util.Set;

/** Unknown windows and system permission surfaces fail closed. No screen content needed. */
final class Guard {
    static boolean selectable(String pkg) {
        if (pkg==null || pkg.isEmpty() || pkg.equals("android")) return false;
        String name=pkg.toLowerCase(Locale.ROOT);
        for (String s:new String[]{"systemui","permissioncontroller","packageinstaller",
                "settings","keyguard","incallui","biometric","authenticator","password",
                "wallet","bank","payment","phonepe","paytm","google.android.apps.nbu.paisa",
                "credential","securitycenter","com.google.android.gms","inputmethod",
                "com.aura.touchless"}) {
            if (name.contains(s)) return false;
        }
        return true;
    }

    static boolean allowed(String pkg, Set<String> apps, boolean locked) {
        return !locked && selectable(pkg) && apps.contains(pkg);
    }
}
