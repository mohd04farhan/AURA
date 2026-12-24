package com.aura.touchless;

import java.util.Locale;
import java.util.Set;
import java.util.Objects;

/** Unknown windows and system permission surfaces fail closed. No screen content needed. */
final class Guard {
    static final class Focus {
        private String pkg;
        private int id;
        private long since;
        private boolean permitted;

        boolean update(String next,int window,long time,Set<String> apps) {
            if (Objects.equals(next,pkg) && id==window) return false;
            pkg=next; id=window; since=time;
            permitted=allowed(pkg,apps,false);
            return true;
        }
        boolean ready(long now) { return permitted && now-since>=250; }
        boolean dashboard(String name) { return name.equals(pkg); }
        String current() { return permitted ? pkg : null; }
        boolean changing() { return permitted; }
    }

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
