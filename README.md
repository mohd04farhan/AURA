# AURA 5 · Android beta

Control Home and selected apps with the front camera. Choose Hand, Air mouse, Eyes, Head, Touch or Hybrid. Use Control for everyday actions, Tune for settings and Guide for the gesture reference. The beta targets ARM Android phones running Android 8 or later.

## Phone se setup

1. Purani AURA mein **Stop** dabao aur uski Accessibility service off karo. AURA 5 alag install hoti hai. Purana app uninstall karne ki zaroorat nahi hai.
2. GitHub mein sign in karke [latest successful main build](https://github.com/mohd04farhan/AURA/actions/workflows/android.yml?query=branch%3Amain) se **AURA-5.0-beta.apk** download karo. Source check karke install karo.
3. **AURA 5 → Hand → Practice inside AURA** kholo. Camera allow karo. Phone stable rakho. Index finger se aim karo, thumb aur index milao, phir alag karo. Practice mein gestures sirf AURA ke andar simulate hote hain.
4. **Choose apps** mein ek reader select karo. **Select all apps** se list mein dikh rahe sab apps select hote hain. Private apps untick karke **Save** dabao. **Clear all** list reset karta hai. **Cancel** purani selection rakhta hai. Home alag se included hai. Naye apps khud select nahi hote.
5. Cross-app control chahiye toh **Accessibility settings → AURA 5** enable karo. Agar Android permission block kare toh Practice use karo.
6. Upar ki black **AURA Ready** pill tap karo. **Start phone control** dabao, permissions check karo, phir **Open Home screen** se chosen app kholo. Dashboard aur unselected apps par cursor off rahega.
7. Session ke dauran pill tap karke **Pause**, **Resume**, **Stop**, navigation aur performance readings dekho. Pill phir tap karne se collapse hogi. **↕** se top aur bottom switch karo. Notification mein bhi Stop available hai.

## V5 beta and V4.1 stability changes

Try one control at a time in Practice. This build installs beside V4 with separate settings. Use **Guide → Last session report** after Pause or Stop. You can copy or delete the local report. It counts frames, late results, gaps, retries, pacing and peak Android thermal status. It does not measure true input latency, gesture accuracy or battery drain. A thermal status of zero may also mean unavailable.

| Control | Phone test |
| --- | --- |
| Automatic hand range | Tune → Calibrate hand range. Point near the upper left, then lower right at your comfortable reach. Hold still. Repeat per rotation. Reset if edges feel too sensitive. |
| Touch | Point with thumb apart, hold for 0.4 seconds, move closer until your palm looks about a quarter larger and pull back. Avoid sideways movement. This is a size estimate for taps. Use Hand for swipes. |
| Personal gestures | Tune → My pose A or B → Learn pose. Try three fingers up or just the little finger, with thumb apart. After 18 stable samples, open the same menu and assign an action. Point first, then hold the shape for 0.9 seconds in Hand or Air mouse. Point again to rearm. Retraining clears previous assignments. |
| Eye scroll | Calibrate eyes. Enable Eye scroll in Tune. Start in the middle, look near the top or bottom center for 1.55 seconds and look back to center to stop. In Hybrid, lower the hand. Try with Dwell off. |
| Expressions | Under Tune → Default gestures, assign Smile or Raised brows. Rest for half a second, hold the expression for about a second, then relax. Keep eyes open. Use Eyes, Head or Hybrid with hands down. Both actions start off. |
| Air drawing | Open Air drawing. Point first, then pinch and move. Release to lift the pen. Use Undo, Clear or Save to export ink on a dark background as PNG. Unsaved strokes are lost on rotation or exit. |
| Voice with aim | Enable One-command mic where available. In a chosen app, press Mic and hold a steady aim while saying “Tap here”. The camera continues aiming while other gesture actions are suspended. Keep pointing until recognition finishes. |

The hand classifier stores one nine-number template per pose, learned from your examples on the phone. It supports distinct static shapes outside the built-in poses. It does not train a new landmark network. The camera can keep a recovered stream during a stall retry countdown. Balanced mode adapts to sustained analysis cost. A gap over 250 ms disarms gestures. Small repeated reversals receive extra smoothing.

## Other controls carried over from V4

| Feature | How to use it |
| --- | --- |
| Air mouse | Point and move your finger relative to the current cursor. Open your palm to move your hand back without moving the cursor. Pinch to tap. Keep Pause gestures off while learning. |
| Head | Keep the phone steady. Choose Head and Calibrate head. Gently turn or nod toward each of six dots. Wink for 0.5–1 second to tap. Head and eye calibration are saved separately for each orientation. |
| Dwell click | Enable in Tune. Move a little away from your starting position and hold still for 1.25 seconds. A ring fills before one tap. Move away to rearm. Start in Practice. In Hybrid, lower your hand to use dwell. |
| Smart scroll | Enable in Tune, or use the island’s Assistant → Reading during a live session. Hold near the upper or lower center for 1.55 seconds. Move to the middle to stop. Reading takes priority over dwell in these zones. |
| Learn my pinch | Under Tune, point with thumb apart and then pinch. Wait for 20 samples per pose. If rejected, retry with steady lighting. Reset pinch restores the standard distances. |
| App gesture profiles | Choose apps in Control first. Under Tune, assign two-finger left, right and fist actions for each selected app. Reset all inside one profile restores its defaults. |
| Air typing | Open Touchless typing pad from Control. Point at each key and pinch, wink or dwell. Reading is disabled in the pad. Copy and paste the draft yourself. |
| Assistant | Expand the live pill in a selected app. Choose Assistant for previous, play/pause, next, media volume and a session reading toggle. Your current player handles media keys. |

Both automatic actions start off. Use one at a time until you know how it behaves. Never use automatic tapping around payments, passwords or other sensitive actions. If the phone is not tracking reliably, pause or stop from the island or notification.

## Other controls

| Feature | Phone par kaise use karein |
| --- | --- |
| Continuous scroll | Tune mein on karo. Index aur middle finger ka V bana kar upar ya neeche slide karo. Position hold karoge toh scroll repeat hoga. Fingers neeche karo ya original position par laao to stop. |
| Default gestures | Left slide, right slide aur fist ko Back, Home, Recents, scroll, zoom ya Off assign karo. Reset all se default mappings wapas aati hain. |
| Drag | Selected app mein island kholo aur Drag select karo. Pick par object ko pinch ya wink se select karo. Drop par destination select karo. Har step ke liye 12 seconds hain. Cancel ke liye pill khol do. Ye ek normal drag hai. Long press maangne wale apps mein kaam nahi karega. |
| Touchless typing pad | AURA dashboard se kholo. Pinch ya wink se keys select karo. Shift, 123, Space, Del aur Copy available hain. Copy se clipboard mein draft jaata hai. Doosri app mein khud paste karo. Draft local hai aur pad close ya rotate hone par clear ho sakta hai. |
| Auto center on return | Eyes, Head ya Hybrid mein optional hai. Face lagbhag 2 seconds ke liye frame se bahar jaane ke baad wapas aaye toh center dot dekho. Sirf chhoti aur stable corrections current session mein apply hoti hain. |
| Camera performance | Balanced se start karo. Lag ho toh Performance compare karo. Battery saver kam frames process karta hai. Balanced aur Battery saver mein detection na hone par analysis slow hota hai. |

Open the island to see processed frames per second, mean analysis time and the percentage of recent usable frames with the required landmarks. For Hybrid this percentage tracks face presence. A high detection percentage cannot establish accuracy. AURA can reduce analysis frequency under thermal load on supported phones. Compare readings under the same lighting. Battery, heat, lag and eye accuracy still need testing on the actual phone.

## Cursor and sensitivity

| What you see | Meaning |
| --- | --- |
| Cyan ring with a center dot | Tracking is active. |
| Green cursor | Pinch or tap feedback. |
| Broken amber ring and Waiting | AURA lost the hand, eyes or timely frames. The last position stays visible. A parked ring cannot tap. Show your hand or eyes again before trying a new gesture. |
| Idle or hidden cursor | Check that you are on Home or a selected app and tracking is active. AURA clears the last position on an app change, lock or pause. |

Adjust **Hand sensitivity** or **Eye sensitivity** on the dashboard in 5% steps. Lower values give finer movement around the center. Higher values need less movement. **Reset** returns to 100%. Hand, Head and Air mouse have independent sensitivity settings. Eyes and Hybrid share a setting. Start eye calibration at 100%. These settings affect the cursor only. They do not change swipe thresholds.

The black pill is AURA’s own Dynamic Island-style control. It sits inside the app while idle. During a live session it uses the existing accessibility overlay. Only the pill takes touches when collapsed. Camera use continues if your hand leaves view. Use Pause or Stop when taking a break.

## Default gestures

| Mode | What to do | Result |
| --- | --- | --- |
| Hand | Raise one index finger. Touch it to your thumb briefly, then separate. | Aim, tap once, rearm. |
| Hand, Air or Hybrid | Raise index and middle fingers in a V. Fold the other two. When the pill says Slide, slide both up or down. Lower them between moves. | Swipe vertically. Moving up reveals content below. |
| Hand, Air or Hybrid | Slide two raised fingers left or right. | Back or Recents. |
| Hand, Air or Hybrid | Spread or close two fingers around a steady midpoint. | Zoom where supported. |
| Hand, Air or Hybrid | Hold a closed fist for 1 to 1.3 seconds. | Home. |
| Eyes | Look at a large target, wink for 0.5–1 second, then reopen. | Tap at the pre-wink aim. |
| Hybrid | Aim with your eyes and pinch with one hand. | Tap with hand confirmation. |
| All | Select Back, Home, ↑ or ↓ in the expanded island. Use ↕ to reposition it. | Direct navigation in a chosen app. |
| Optional | Enable Pause gestures in Session settings. Hold an open palm in Hand, Air or Hybrid, or both eyes closed in Eyes or Hybrid, for 2.2 seconds. | Pause and release the camera. This setting starts off. |

### Eye calibration

Support the phone at a fixed angle in even light. Choose Eyes or Hybrid and Calibrate eyes. Follow the six targets with your eyes while keeping your head still. The first and last targets are both at center to detect drift. Calibration collects 14 usable samples per target. If the fit is unstable, follow the message and tap Retry. Use large targets in Practice. For small offsets during a live session, press **Center** in the expanded island and look at the center dot until it disappears. Recalibrate for a different orientation or substantial position change.

### Voice

If the phone supports on-device speech recognition, enable One-command mic before starting. Press Mic and say one command in English (India). Commands include Tap here, Home, Back, Recent apps, Scroll up, Scroll down, Zoom in, Zoom out, Pause and Stop. This feature requires Android 12+ and may need an offline English language pack.

### Troubleshooting

| Pill or symptom | Meaning and action |
| --- | --- |
| Idle or disabled keys | Switch to Home or a chosen app. Stop before changing the app list. The screen must be unlocked. |
| Waiting or Reconnecting | Input is cleared while AURA tries to restore frames. Close competing camera apps. After three unsuccessful retries, use Resume or Retry. |
| Slow frame | Old measurements are discarded. Try Hand only, choose Performance for responsiveness, and check the displayed fps and ms. |
| Tracking continues without a hand | Expected during active sessions. Use Pause or Stop when leaving the phone. |
| Unwanted pause | Check Pause gestures. Press Resume. A paused session ends after two minutes. |
| Aim drifts or misses small targets | Use Center, repeat calibration, or use Hand for precise aiming. |
| Session disappears | Screen off, task removal, a revoked permission or service disconnection can end control. Reopen AURA to check status. |

### Limits and privacy

- Use Practice before live control. AURA can tap by mistake or open an app from Home. A package allowlist cannot recognize every sensitive page. Stop before passwords, payments and private messages. System prompts, multi-window, magnification and custom launchers can affect input.
- The media panel uses Android audio settings access for media volume. It does not read playback history. Accessibility checks foreground package and window IDs. It requests no view hierarchy, screen text or screenshots. AURA requests no Internet permission. Camera frames and voice transcripts are not saved. Local preferences include the app list and numerical eye calibration.
- Eye control is an estimate from iris landmarks. Lighting, glasses, head movement and device speed affect performance. The fps display measures processed frames. The ms display estimates analysis-to-UI time, excluding camera exposure and display scanout. Neither guarantees a particular performance level.
- CI produces a debug-signed beta. Future builds may have different signing keys, so Android can reject an in-place update. Removing a version clears its local preferences.

[Phone checklist](docs/DEVICE-CHECKS.md) · [Architecture](docs/ARCHITECTURE.md) · [V1 notes](docs/V1-TEST-RESULTS.md)

### Building

The app ID is `com.aura.touchless.v50`. The [workflow](.github/workflows/android.yml) uses JDK 17, Gradle 8.9, Android SDK 35 and an isolated Android 16 emulator. For a local debug build with those tools, Bash, curl and sha256sum, run the following from the repository root.

```sh
bash scripts/models.sh
gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

The APK is at `app/build/outputs/apk/debug/app-debug.apk`. The model script verifies the published [hand](https://github.com/google-ai-edge/mediapipe-samples/blob/main/examples/hand_landmarker/android/app/download_tasks.gradle.kts) and [face](https://github.com/google-ai-edge/mediapipe-samples/blob/main/examples/face_landmarker/android/app/download_tasks.gradle.kts) assets. The separate test-image script uses checksums from [MediaPipe test data](https://github.com/google-ai-edge/mediapipe/blob/master/third_party/external_files.bzl). Its images are only in the test APK.
