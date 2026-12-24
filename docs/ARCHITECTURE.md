# AURA 5 design

## Camera and session

Only the visible dashboard requests permissions and starts the private, non-sticky camera foreground service. Microphone access is opt-in and limited to single on-device commands. Stop remains available in the tracking notification and the expanded control island. Pause closes the camera. A paused session ends after two minutes. Lock, loss of accessibility, removal from Recents and explicit Stop end tracking. No restart on boot. A missing hand resets gesture intent immediately and leaves a passive amber ring in a permitted foreground app.

CameraX supplies a latest-frame stream. The normal path requests native rotation and RGBA conversion, with no second app-side bitmap rotation. The Hand mode target is 480 by 360. Face modes request 640 by 480. Device resolution negotiation and display orientation determine the actual size. Minimum analysis intervals are 16 ms in Performance, 29 ms in Balanced and 82 ms in Battery saver. After two seconds of detection loss, Balanced and Battery saver back off to 100 and 170 ms respectively. Device frame delivery and processing costs also limit throughput. A single worker serializes MediaPipe initialization, inference and teardown. Every frame closes in a finally block. Only measurements cross to the UI thread.

The UI drops superseded inferences and results produced for an earlier orientation. On supported phones, the thermal signal is sampled every five seconds. Moderate, severe and critical thermal states raise the analysis interval floor to 48, 100 and 200 ms. After a working stream stops delivering frames for 3.4 seconds, recovery uses bounded retries with eight-second startup deadlines. A new user session gets a longer initial warmup.

Changing rotation updates CameraX in place and clears pending actions. Eye input waits for an orientation-specific calibration. A gap over 650 ms clears pending input. StreamWatch allows a startup grace period and retries an interrupted stream up to three times with backoff, falling back to CameraX's default output format. A generation counter rejects callbacks from replaced bindings. After six seconds of stable frames the retry budget resets. Slow frames at or above 250 ms are ignored for input. Stop and Pause cancel retries.

## Recognition

CursorState separates the last visible coordinates from the current sample. Tracking loss, out-of-range gaze and late frames leave a broken amber outline without any action, tap feedback or progress. A window change, pause, blocked window or session end clears the drawing. Motion still requires a fresh gesture after detection loss. Practice uses the same rendering path.

Sensitivity maps centered coordinates before smoothing. At 100% it is the identity. Below 100% a cubic component preserves edge reach, while higher values apply a clamped linear gain. The setting is independent of pinch distances, swipe thresholds and calibration. A change resets any pending gesture. Hand and eye aiming use separate preference values.

Signals normalizes gaps by palm length and measures finger extension using segment straightness and distance from the wrist. For two fingers, Motion tracks midpoint and spread separately. The movement threshold scales with the hand. A change to another definite pose or loss of the hand resets the anchor. A short uncertain classification is tolerated. Home needs a held fist. Gesture pausing is opt-in. Cooldowns and release checks prevent repeated taps.

Gaze uses both iris centers relative to the eye corners. The calibration sequence collects six medians, including a second center measurement. Directional gain is estimated separately on each side. The fit rejects excessive jitter, inconsistent center measurements and near-parallel axes. Center corrects a small offset without changing the learnt gains. It blocks taps during correction. A three-sample gaze median suppresses isolated jumps. A time-dependent smoothing filter moves quickly on large displacements and damps jitter near the target.

A small reversal near the cursor reduces the smoothing coefficient for that frame. Hybrid freezes gaze during pinch closure. Optional guided centering follows a face loss of at least 1.8 seconds with a 20-second cooldown. It requires stable samples from a visible target and rejects offsets above 0.16 normalized distance. Automatic corrections do not overwrite the stored calibration.

Continuous scroll requires a fresh two-finger measurement every time. The first repeat waits 950 ms. Further repeats wait at least 700 ms. A horizontal remap cannot start repetition. Gesture mappings are restricted to navigation, zoom, scrolling or Off.

Drag stores two points in the current window and uses one 560 ms stroke. No synthetic touch is held between the two selections. Tracking loss cancels selection and suppresses a possible orphan drop. Stop, rotation and window changes also clear the points. Typing uses local button hit testing in PracticeActivity. Copy is an explicit clipboard write. The pad has no text injection path into another app.

### V4 controls

Head mode projects the nose tip against the normalized outer-eye axis. The calibration fit learns the screen axes from six instructed head poses. This estimates direction from 2D face geometry. It can drift if the phone or head position changes. Air mouse integrates bounded fingertip deltas, with a clutch during non-pointing poses.

The local pinch trainer estimates two trimmed class means from labeled, normalized thumb distances. It rejects ambiguous or unstable sets and stores two bounded decision thresholds. This adapts the click gesture only. The underlying landmark models remain unchanged.

Dwell and reading both start off and require a fresh movement after startup, loss or a long gap. Only one tap fires per stable aim. Smart scroll repeats while a live aim remains in its edge band. Profile overrides are read only for selected foreground packages and can change navigation, scroll or zoom mappings. Media commands use the current Android media key handler. The assistant does not query other apps for media or screen content.

## Cross-app boundary

Only window state events are requested. Duplicate events for the same window and package preserve gesture state. A changed window clears pending input. Samples captured before the new window settles are discarded even if analysis finishes later. A selected app or resolved launcher must be foreground and the device must be unlocked. Unknown windows, system settings, AURA and sensitive package patterns are excluded. This cannot identify private pages within permitted apps. The overlay contains a non-touchable pointer and a separate ControlIsland. The island uses a small window when closed. A tap on its header resizes the touchable window and exposes session controls. The dashboard renders a matching start pill while idle. The live overlay is removed on Stop. AppPicker commits a reviewed list of package names only on Save. Bulk selection uses the same eligibility filter as individual selection. No wildcard is stored. Back, Home and scroll keys are available in all modes. Interrupting spoken feedback clears intent. Unbinding the service ends the session.

## Verification

ControlTest uses synthetic measurements and time series. DeviceTest runs on an isolated emulator. Known MediaPipe photos test the real landmark models and geometry. The session test checks camera startup, pause and resume, then replays synthetic measurement sequences through the recognizer and delivery layer. A separate test app reports window focus and acknowledges taps on two launches, zoom and both scroll directions. The test also checks return to the dashboard via Back and switching to the launcher via Home. Captured frames and replayed actions test different parts of the pipeline. These checks cannot establish real-world gesture accuracy or phone performance. Use the [physical phone checklist](DEVICE-CHECKS.md).

## V5 input guards

PoseBank learns coordinate-wise medians of nine palm-normalized distances. It rejects unstable or overlapping examples. Only unreserved shapes can match a template. Smile and brow mappings opt into face blendshapes. Neutral, hold and release must occur in order. The Touch plane estimates an intentional push from relative palm scale at a stable aim. Eye scrolling uses distinct entry and exit bands. Reach maps the two observed corners to screen bounds before sensitivity is applied.

VoiceAim requires 350 ms of steady continuous input and a measurement no older than 200 ms. The mic is explicitly started for a single utterance. Motion commands stay suspended while the mic is listening. Window changes cancel recognition. The drawing pad has no injection path and renders strokes separately for export.

Balanced pacing uses a smoothed inference cost with separate slow and recovery thresholds. Automatic pausing on failed recovery is unchanged. A recovered frame during a stall countdown can cancel rebind. A binding error still needs a fresh camera binding. The summary records one session in app-private preferences, replacing the previous report at Pause or Stop.
