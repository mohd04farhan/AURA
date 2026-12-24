# AURA 2.2 · Android beta

Control Home and selected apps with the front camera. Use Hand for finger control, Eyes for gaze and winks, or Hybrid for gaze and a confirming pinch. The beta targets ARM Android phones running Android 8 or later.

## Phone se setup

1. Purani AURA mein **Stop** dabao aur uski Accessibility service off karo. AURA 2.2 alag install hoti hai. Purana app uninstall karne ki zaroorat nahi hai.
2. GitHub mein sign in karke [latest successful main build](https://github.com/mohd04farhan/AURA/actions/workflows/android.yml?query=branch%3Amain) se **AURA-2.2-beta.apk** download karo. Source check karke install karo.
3. **AURA 2.2 → Hand → Practice inside AURA** kholo. Camera allow karo. Phone stable rakho. Index finger se aim karo, thumb aur index milao, phir alag karo. Practice mein gestures sirf AURA ke andar simulate hote hain.
4. **Choose apps** mein ek reader select karo. **Select all apps** se list mein dikh rahe sab apps select hote hain. Private apps untick karke **Save** dabao. **Clear all** list reset karta hai. **Cancel** purani selection rakhta hai. Home alag se included hai. Naye apps khud select nahi hote.
5. Cross-app control chahiye toh **Accessibility settings → AURA 2.2** enable karo. Agar Android permission block kare toh Practice use karo.
6. Upar ki black **AURA Ready** pill tap karo. **Start phone control** dabao, permissions check karo, phir **Open Home screen** se chosen app kholo. Dashboard aur unselected apps par cursor off rahega.
7. Session ke dauran pill tap karke **Pause**, **Resume**, **Stop**, navigation aur performance readings dekho. Pill phir tap karne se collapse hogi. **↕** se top aur bottom switch karo. Notification mein bhi Stop available hai.

## Cursor and sensitivity

| What you see | Meaning |
| --- | --- |
| Cyan ring with a center dot | Tracking is active. |
| Green cursor | Pinch or tap feedback. |
| Broken amber ring and Waiting | AURA lost the hand, eyes or timely frames. The last position stays visible. A parked ring cannot tap. Show your hand or eyes again before trying a new gesture. |
| Idle or hidden cursor | Check that you are on Home or a selected app and tracking is active. AURA clears the last position on an app change, lock or pause. |

Adjust **Hand sensitivity** or **Eye sensitivity** on the dashboard in 5% steps. Lower values give finer movement around the center. Higher values need less movement. **Reset** returns to 100%. Hand has its own setting. Eyes and Hybrid share a setting. Start eye calibration at 100%. These settings affect the cursor only. They do not change swipe thresholds.

The black pill is AURA’s own Dynamic Island-style control. It sits inside the app while idle. During a live session it uses the existing accessibility overlay. Only the pill takes touches when collapsed. Camera use continues if your hand leaves view. Use Pause or Stop when taking a break.

## Gestures

| Mode | What to do | Result |
| --- | --- | --- |
| Hand | Raise one index finger. Touch it to your thumb briefly, then separate. | Aim, tap once, rearm. |
| Hand or Hybrid | Raise index and middle fingers in a V. Fold the other two. When the pill says Slide, slide both up or down. Lower them between moves. | Swipe vertically. Moving up reveals content below. |
| Hand or Hybrid | Slide two raised fingers left or right. | Back or Recents. |
| Hand or Hybrid | Spread or close two fingers around a steady midpoint. | Zoom where supported. |
| Hand or Hybrid | Hold a closed fist for 1 to 1.3 seconds. | Home. |
| Eyes | Look at a large target, wink for 0.5–1 second, then reopen. | Tap at the pre-wink aim. |
| Hybrid | Aim with your eyes and pinch with one hand. | Tap with hand confirmation. |
| All | Select Back, Home, ↑ or ↓ in the expanded island. Use ↕ to reposition it. | Direct navigation in a chosen app. |
| Optional | Enable Pause gestures in Session settings. Hold an open palm in Hand or Hybrid, or both eyes closed in Eyes or Hybrid, for 2.2 seconds. | Pause and release the camera. This setting starts off. |

### Eye calibration

Support the phone at a fixed angle in even light. Choose Eyes or Hybrid and Calibrate eyes. Follow the six targets with your eyes while keeping your head still. The first and last targets are both at center to detect drift. Calibration collects 14 usable samples per target. If the fit is unstable, follow the message and tap Retry. Use large targets in Practice. For small offsets during a live session, press **Center** in the expanded island and look at the center dot until it disappears. Recalibrate for a different orientation or substantial position change.

### Voice

If the phone supports on-device speech recognition, enable One-command mic before starting. Press Mic and say one command in English (India). Commands include Home, Back, Recent apps, Scroll up, Scroll down, Zoom in, Zoom out, Pause and Stop. This feature requires Android 12+ and may need an offline English language pack.

### Troubleshooting

| Pill or symptom | Meaning and action |
| --- | --- |
| Idle or disabled keys | Switch to Home or a chosen app. Stop before changing the app list. The screen must be unlocked. |
| Waiting or Reconnecting | Input is cleared while AURA tries to restore frames. Close competing camera apps. After three unsuccessful retries, use Resume or Retry. |
| Slow frame | Old measurements are discarded. Try Hand only, leave Battery saver off for responsiveness, and check the displayed fps and ms. |
| Tracking continues without a hand | Expected during active sessions. Use Pause or Stop when leaving the phone. |
| Unwanted pause | Check Pause gestures. Press Resume. A paused session ends after two minutes. |
| Aim drifts or misses small targets | Use Center, repeat calibration, or use Hand for precise aiming. |
| Session disappears | Screen off, task removal, a revoked permission or service disconnection can end control. Reopen AURA to check status. |

### Limits and privacy

- Use Practice before live control. AURA can tap by mistake or open an app from Home. A package allowlist cannot recognize every sensitive page. Stop before passwords, payments and private messages. System prompts, multi-window, magnification and custom launchers can affect input.
- Accessibility checks foreground package and window IDs. It requests no view hierarchy, screen text or screenshots. AURA requests no Internet permission. Camera frames and voice transcripts are not saved. Local preferences include the app list and numerical eye calibration.
- Eye control is an estimate from iris landmarks. Lighting, glasses, head movement and device speed affect performance. The fps display measures processed frames. The ms display estimates analysis-to-UI time, excluding camera exposure and display scanout. Neither guarantees a particular performance level.
- CI produces a debug-signed beta. Future builds may have different signing keys, so Android can reject an in-place update. Removing a version clears its local preferences.

[Phone checklist](docs/DEVICE-CHECKS.md) · [Architecture](docs/ARCHITECTURE.md) · [V1 notes](docs/V1-TEST-RESULTS.md)

### Building

The app ID is `com.aura.touchless.v22`. The [workflow](.github/workflows/android.yml) uses JDK 17, Gradle 8.9, Android SDK 35 and an isolated Android 16 emulator. For a local debug build with those tools, Bash, curl and sha256sum, run the following from the repository root.

```sh
bash scripts/models.sh
gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

The APK is at `app/build/outputs/apk/debug/app-debug.apk`. The model script verifies the published [hand](https://github.com/google-ai-edge/mediapipe-samples/blob/main/examples/hand_landmarker/android/app/download_tasks.gradle.kts) and [face](https://github.com/google-ai-edge/mediapipe-samples/blob/main/examples/face_landmarker/android/app/download_tasks.gradle.kts) assets. The separate test-image script uses checksums from [MediaPipe test data](https://github.com/google-ai-edge/mediapipe/blob/master/third_party/external_files.bzl). Its images are only in the test APK.
