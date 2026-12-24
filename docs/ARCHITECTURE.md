# AURA 2.1 design

## Camera and session

Only the visible dashboard requests permissions and starts the private, non-sticky camera foreground service. Microphone access is opt-in and limited to single on-device commands. A notification and floating controls expose Stop. Pause closes the camera. A paused session ends after two minutes. Lock, loss of accessibility, removal from Recents and explicit Stop end tracking. No restart on boot. A missing hand hides the pointer and resets gesture intent without ending the session.

CameraX supplies a latest-frame stream. The normal path requests native rotation and RGBA conversion, with no second app-side bitmap rotation. The Hand mode target is 480 by 360. Face modes request 640 by 480. Device resolution negotiation and display orientation determine the actual size. Analysis intervals are at least 29 ms in normal mode and 84 ms in Battery saver. A single worker serializes MediaPipe initialization, inference and teardown. Every frame closes in a finally block. Only measurements cross to the UI thread.

Changing rotation updates CameraX in place and clears pending actions. Eye input waits for an orientation-specific calibration. A gap over 650 ms clears pending input. StreamWatch allows a startup grace period and retries an interrupted stream up to three times with backoff, falling back to CameraX's default output format. A generation counter rejects callbacks from replaced bindings. After six seconds of stable frames the retry budget resets. Slow frames at or above 425 ms are ignored for input. Stop and Pause cancel retries.

## Recognition

Signals normalizes gaps by palm length and measures finger extension using segment straightness and distance from the wrist. For two fingers, Motion tracks midpoint and spread separately. The movement threshold scales with the hand. A change to another definite pose or loss of the hand resets the anchor. A short uncertain classification is tolerated. Home needs a held fist. Gesture pausing is opt-in. Cooldowns and release checks prevent repeated taps.

Gaze uses both iris centers relative to the eye corners. The calibration sequence collects six medians, including a second center measurement. Directional gain is estimated separately on each side. The fit rejects excessive jitter, inconsistent center measurements and near-parallel axes. Center corrects a small offset without changing the learnt gains. It blocks taps during correction. A three-sample gaze median suppresses isolated jumps. A time-dependent smoothing filter moves quickly on large displacements and damps jitter near the target.

## Cross-app boundary

Only window state events are requested. Duplicate events for the same window and package preserve gesture state. A changed window clears pending input. Samples captured before the new window settles are discarded even if analysis finishes later. A selected app or resolved launcher must be foreground and the device must be unlocked. Unknown windows, system settings, AURA and sensitive package patterns are excluded. This cannot identify private pages within permitted apps. The overlay contains a non-touchable pointer and a separate bar. Back, Home and scroll keys are available in all modes. Interrupting spoken feedback clears intent. Unbinding the service ends the session.

## Verification

ControlTest uses synthetic measurements and time series. DeviceTest runs on an isolated emulator. Known MediaPipe photos test the real landmark models and geometry. The session test checks camera startup, pause and resume, then replays synthetic measurement sequences through the recognizer and delivery layer. A separate test app reports window focus and acknowledges taps on two launches, zoom and both scroll directions. The test also checks return to the dashboard via Back and switching to the launcher via Home. Captured frames and replayed actions test different parts of the pipeline. These checks cannot establish real-world gesture accuracy or phone performance. Use the [physical phone checklist](DEVICE-CHECKS.md).
