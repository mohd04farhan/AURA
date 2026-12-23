# AURA V2 design

## Input and calibration

CameraX supplies a front-facing analysis stream with latest-frame backpressure. Practice also binds a local preview. Vision rotates each image on a single inference worker and passes it to the hand model, face model, or both in MediaPipe VIDEO mode. The frame is closed even on errors. Only measurements cross to the UI thread. No image is written to storage. Analysis is limited to one frame per 50 ms, or 84 ms with Battery saver.

Signals measures finger extension and thumb distance relative to the palm. It mirrors the hand pointer once and compensates for the camera aspect ratio. For gaze, the iris centers are projected into eye-local coordinates using eye corners. Calibration uses five median samples of direction, each built from fourteen frames. A two-axis transform maps displacement from the center to the screen. Weak or near-parallel directions are rejected. Eye openness is measured relative to calibration. This is an approximate screen mapper that relies on stable head position.

Motion runs on the main thread. It applies smoothing, hysteresis, short confirmation holds, gesture cooldowns and loss resets. A normal blink never requests a click. A wink uses the last aim and commits only on reopening. Hybrid requires a hand confirmation for tapping. Practice sends results only to the target board.

## Live lifecycle

Only the visible dashboard requests permissions and starts the non-exported, non-sticky LifecycleService. The service promotes itself with the camera type, adding the microphone type only for opted-in offline speech. A notification and a separate accessibility control bar expose Stop. Pause closes the camera and cancels speech. Screen-off, orientation change, access loss, inactivity timeout or a stalled pipeline ends the session. The service does not restart after boot.

AuraAccessibility receives window state changes only and does not request view hierarchy or screenshots. The pointer is a non-touchable accessibility overlay. The control bar is a separate, small touchable overlay. A package change clears the prior pointer and gesture state. A launchable app selected by the user or the resolved Home app is eligible for input when unlocked. Unknown packages, settings, system UI, AURA itself and several sensitive package patterns are excluded. These checks are best effort and cannot identify a sensitive page inside a selected app. There is no special handling to circumvent Android restrictions.

## Verification

ControlTest covers gestures, calibration, package policy and speech parsing with synthetic measurements. DeviceTest covers startup, packaged permissions, both native models on a blank frame and a camera session on a disposable Android emulator. A separate window in the test APK acknowledges a center tap, two-contact zoom and upward swipe. Its activity is excluded from the user APK. CI also runs lint, compares the embedded models byte for byte with the verified downloads and checks APK signing. These checks cannot measure recognition accuracy, thermal load or vendor behavior. Use the [physical phone checklist](DEVICE-CHECKS.md) for those.
