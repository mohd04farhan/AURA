# AURA V2 · Android beta

Control your phone with a front camera, deliberate gestures and optional offline speech. This native Java app runs on ARM Android phones running Android 8 or later. V2 has its own package, `com.aura.touchless.v2`, so the V1 prototype can stay installed.

### Phone se start karo

1. [GitHub Actions](https://github.com/mohd04farhan/AURA/actions/workflows/android.yml) mein latest successful **main** build kholo. GitHub mein sign in karke **AURA-V2-beta.apk** download karo. Install karne se pehle repo aur build check karo.
2. **AURA V2 → Hand → Practice inside AURA** kholo. Camera access do. Phone ko stand par rakho. Index finger se mint circle par aim karo. Thumb aur index ko milao, phir alag karo. Ek pinch par ek hi tap aana chahiye.
3. **Choose apps** mein pehle ek simple reader ya calculator select karo. Home automatically included hai agar default launcher available hai. Password, banking, purchase aur private screens par control band rakho.
4. **Accessibility settings → AURA V2** mein access tabhi do jab cross-app control chahiye. Android ya phone manufacturer agar access block kare toh Practice mode available hai. System protection ko bypass mat karo.
5. **Start phone control** dabao, notification allow karo, phir manually Home par jao. Bar ka status check karo. AURA dashboard aur unselected apps par "Idle" expected hai. Floating **Stop** ya notification se session band karo.

### Controls

| Mode | Movement | Result |
| --- | --- | --- |
| Hand | Extend one index finger. Close thumb and index briefly, then release. | Move the pointer and tap once. |
| Hand or Hybrid | Move two raised fingers vertically. Lower them before the next move. | Swipe in the movement direction. Moving up reveals content below. |
| Hand or Hybrid | Slide two fingers left or right. | Back or Recents. |
| Hand or Hybrid | Keep two raised fingers centered and spread or close them. | Zoom in or out near screen center where the app supports it. |
| Hand or Hybrid | Hold a fist for 1.3 seconds. | Home. |
| Hand or Hybrid | Hold an open palm for 1.1 seconds. | Pause and release the camera. |
| Eyes | Look at a target. Wink for about 0.5–1 second and reopen. | Tap where you were aiming before the wink. |
| Hybrid | Aim with your eyes. Show one hand and pinch. | Tap with hand confirmation. |
| Eyes or Hybrid | Close both eyes for 2 seconds. | Pause. |
| Eyes | Wink on the extra row of keys on the control bar. | Back, Home, scroll up or scroll down. |
| All | Tap ↕ on the floating bar. | Move controls to the other edge. |

**Calibration** — Select Eyes or Hybrid and choose Calibrate eyes. Put the phone at a fixed angle, use even light, keep your head still and look at each of the five dots until it moves. AURA collects 14 usable samples per dot after a settling period. Weak separation triggers a retry. Try large targets in Practice. Recalibrate if you move the phone. You can clear calibration in Session settings.

**Voice** — On Android 12+ devices that offer on-device speech recognition, enable One-command mic before starting. Press Mic with a finger or select it with a gesture while in an allowed app. Supported commands in English (India) include Home, Back, Recent apps, Scroll up, Scroll down, Zoom in, Zoom out, Pause and Stop. An offline English language pack may be required. No wake word or continuous recording.

### Limits and safety

- Use Practice first. AURA can accidentally tap a real button or open an app from Home. A package allowlist cannot recognize all sensitive pages inside an allowed app. Stop before typing secrets, making purchases, or replying to messages. Multi-window, work profiles, magnification and custom launchers can affect input routing.
- The Accessibility service checks window package names and sends gestures. It has no screen-content retrieval capability. Android may block restricted surfaces. AURA does not unlock the phone or grant itself permissions.
- Pause releases the camera. Tracking pauses after a minute without a usable pointer. A two-minute pause, screen off, device lock, rotation, loss of Accessibility, or a stalled camera ends the session. Stop from the bar, dashboard or notification. Disable the service in Android settings when done.
- Front camera frames and voice transcripts are not saved by AURA. The APK requests no Internet permission. The optional mic uses Android's on-device recognizer. Only settings, chosen packages and numerical calibration values are stored locally.
- Eye tracking estimates direction from iris landmarks. Glasses, eyelids, lighting and movement affect accuracy. Hand mode is the simplest fallback. Battery saver caps the analysis rate at roughly 12 fps. A cap is not a performance guarantee.
- Each cloud build uses a temporary debug signing key. If a **later V2 beta** has a different signature, Android may reject an in-place update. Removing V2 clears V2 preferences. V1 uses a separate ID.

See [device checks](docs/DEVICE-CHECKS.md), [architecture](docs/ARCHITECTURE.md) and [V1 user feedback](docs/V1-TEST-RESULTS.md).

### Build and test

The [workflow](.github/workflows/android.yml) builds a signed debug APK with JDK 17, Gradle 8.9 and Android SDK 35. The Android 16 emulator tests use disposable CI infrastructure. To build locally with an Android SDK, Bash, curl, sha256sum and the listed versions installed, run the commands below from the repository root.

```sh
bash scripts/models.sh
gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

The APK is produced at `app/build/outputs/apk/debug/app-debug.apk`. The model script fetches versioned MediaPipe hand and face assets and checks each against the SHA-256 value from the [hand](https://github.com/google-ai-edge/mediapipe-samples/blob/main/examples/hand_landmarker/android/app/download_tasks.gradle.kts) and [face](https://github.com/google-ai-edge/mediapipe-samples/blob/main/examples/face_landmarker/android/app/download_tasks.gradle.kts) samples. The binary assets are bundled into the APK during the build.
