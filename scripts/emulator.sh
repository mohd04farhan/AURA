#!/usr/bin/env bash
# Test-only setup on the disposable GitHub virtual device, never a personal phone.
set -euo pipefail
[[ "${GITHUB_ACTIONS:-}" == true && "$(adb -e shell getprop ro.kernel.qemu | tr -d '\r')" == 1 ]]
pkg=com.aura.touchless.v60
apk=app/build/outputs/apk/debug/app-debug.apk
adb -e shell getprop ro.product.cpu.abilist
unzip -Z1 "$apk" | grep 'libmediapipe_tasks_vision_jni.so'
adb -e install -r "$apk"
adb -e install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -e shell pm grant "$pkg" android.permission.CAMERA
adb -e shell pm grant "$pkg" android.permission.POST_NOTIFICATIONS
adb -e shell dumpsys media.camera | grep -E "Number of camera devices|Camera ID|Facing:" | head -15 || true
adb -e logcat -c
trap 'adb -e shell settings delete secure enabled_accessibility_services' EXIT
# Instrumentation restarts the target process. Configure the test service only
# once the non-suppressing automation connection and visible dashboard are ready.
adb -e shell am instrument -w -e ciSession true dev.aura.controltest/androidx.test.runner.AndroidJUnitRunner | tee device-results.txt &
runner=$!
for i in {1..200}; do
    if adb -e logcat -d -s AuraDeviceTest:I | grep -q 'FixtureReady'; then
        adb -e shell settings put secure enabled_accessibility_services "$pkg/com.aura.touchless.AuraAccessibility:$pkg/com.aura.touchless.Lens"
        adb -e shell settings put secure accessibility_enabled 1
        break
    fi
    if ! kill -0 "$runner" 2>/dev/null; then break; fi
    sleep 1
done
wait "$runner"
adb -e logcat -d -s AuraDeviceTest:I
if ! grep -Fq 'OK (13 tests)' device-results.txt; then
    adb -e shell dumpsys accessibility | grep -Ei 'aura|enabledservices|boundservices' | tail -20 || true
    adb -e logcat -d | grep -Ei "CameraX|camera2cameraimpl|androidruntime|CameraDevice-|CameraService|camera capture|denied|MediaPipe|permission|camera unavailable|CameraValidator|CameraAccessException" | tail -65 || true
    exit 1
fi
