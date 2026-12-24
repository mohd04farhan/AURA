# AURA 2.1 · Android beta

Use a front camera to control Home and chosen apps with hand gestures, eye movements or both. This beta supports ARM Android phones running Android 8 or later. Package `com.aura.touchless.v21` can coexist with the V1 and V2 prototypes.

## Phone se start karo

1. Purani AURA V2 mein **Stop** dabao aur Android Accessibility settings mein uski service band karo. Dono versions ek saath mat chalao. V2 uninstall karne ki zaroorat nahi hai.
2. GitHub par sign in karke [latest successful main build](https://github.com/mohd04farhan/AURA/actions/workflows/android.yml?query=branch%3Amain) se **AURA-2.1-beta.apk** download karo. Repo aur build check karke install karo.
3. **AURA 2.1 → Hand → Practice inside AURA** kholo. Camera allow karo. Phone stand par rakho. Index finger se mint circle par aim karo. Thumb aur index milao, phir alag karo. Ek pinch par ek tap aana chahiye. Practice ke gestures app ke andar simulate hote hain.
4. **Choose apps** mein ek simple reader select karo. Scroll ke liye lamba page kholo. **Accessibility settings → AURA 2.1** mein access sirf cross-app input ke liye enable karo. Agar Android block kare toh Practice mode use karo. System protections bypass mat karo.
5. **Start phone control** dabao, notifications allow karo, phir **Open Home screen** dabao. Dashboard aur unselected apps par pointer disabled hai. Chosen app mein bar ka label, fps aur processing time check karo.
6. **Stop** se session band karo. Screen lock bhi session end karta hai. Hand hatane par camera chalta rahega. Battery bachane ke liye break par Pause ya Stop use karo.

## Gestures

| Mode | What to do | Result |
| --- | --- | --- |
| Hand | Raise one index finger. Touch it to your thumb briefly, then separate. | Aim, tap once, rearm. |
| Hand or Hybrid | Raise index and middle fingers in a V. Fold the other two. When the bar says Two fingers, slide both up or down. Lower them between moves. | Swipe vertically. Moving up reveals content below. |
| Hand or Hybrid | Slide two raised fingers left or right. | Back or Recents. |
| Hand or Hybrid | Spread or close two fingers around a steady midpoint. | Zoom where supported. |
| Hand or Hybrid | Hold a closed fist for about a second. | Home. |
| Eyes | Look at a large target, wink for 0.5–1 second, then reopen. | Tap at the pre-wink aim. |
| Hybrid | Aim with your eyes and pinch with one hand. | Tap with hand confirmation. |
| All | Select Back, Home, ↑ or ↓ on the floating bar. Use ↕ to reposition it. | Direct navigation in a chosen app. |
| Optional | Enable Pause gestures in Session settings. Hold an open palm in Hand or Hybrid, or both eyes closed in Eyes or Hybrid, for 2.2 seconds. | Pause and release the camera. This setting starts off. |

### Eye calibration

Support the phone at a fixed angle in even light. Choose Eyes or Hybrid and Calibrate eyes. Follow the six targets with your eyes while keeping your head still. The first and last targets are both at center to detect drift. Calibration collects 14 usable samples per target. If the fit is unstable, follow the message and tap Retry. Use large targets in Practice. For small offsets during a live session, press **Center** on the bar and look at the center dot until it disappears. Recalibrate for a different orientation or substantial position change.

### Voice

If the phone supports on-device speech recognition, enable One-command mic before starting. Press Mic and say one command in English (India). Commands include Home, Back, Recent apps, Scroll up, Scroll down, Zoom in, Zoom out, Pause and Stop. This feature requires Android 12+ and may need an offline English language pack.

### Troubleshooting

| Bar or symptom | Meaning and action |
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

The [workflow](.github/workflows/android.yml) uses JDK 17, Gradle 8.9, Android SDK 35 and an isolated Android 16 emulator. For a local debug build with those tools, Bash, curl and sha256sum, run the following from the repository root.

```sh
bash scripts/models.sh
gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

The APK is at `app/build/outputs/apk/debug/app-debug.apk`. The model script verifies the published [hand](https://github.com/google-ai-edge/mediapipe-samples/blob/main/examples/hand_landmarker/android/app/download_tasks.gradle.kts) and [face](https://github.com/google-ai-edge/mediapipe-samples/blob/main/examples/face_landmarker/android/app/download_tasks.gradle.kts) assets. The separate test-image script uses checksums from [MediaPipe test data](https://github.com/google-ai-edge/mediapipe/blob/master/third_party/external_files.bzl). Its images are only in the test APK.
