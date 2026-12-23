#!/usr/bin/env bash
# Test-only fixture for the disposable GitHub virtual device, never a personal phone.
set -euo pipefail
[[ "${GITHUB_ACTIONS:-}" == true && "$(adb -e shell getprop ro.kernel.qemu | tr -d '\r')" == 1 ]]
pkg=com.aura.touchless.v2
adb -e install -r app/build/outputs/apk/debug/app-debug.apk
adb -e install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -e shell pm grant "$pkg" android.permission.CAMERA
adb -e shell pm grant "$pkg" android.permission.POST_NOTIFICATIONS
adb -e shell settings put secure enabled_accessibility_services "$pkg/com.aura.touchless.AuraAccessibility"
trap 'adb -e shell settings delete secure enabled_accessibility_services' EXIT
adb -e shell am instrument -w -e ciSession true "$pkg.test/androidx.test.runner.AndroidJUnitRunner" | tee device-results.txt
grep -Fq 'OK (4 tests)' device-results.txt
