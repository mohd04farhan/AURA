# AURA
Native Android touchless control.

## MVP
CameraX front camera, MediaPipe Hand Landmarker (21 points), index cursor and pinch detection. First validate in-app tracking, then add opt-in accessibility service and camera foreground service for cross-app operation. Eye gaze calibration follows.

## Privacy
On-device inference; no camera uploads or recordings. Explicit start/stop, visible camera notification, pause when tracking is lost. No automatic clicks on sensitive screens.

## Build
GitHub Actions Android debug APK, JDK 17, Gradle. Device testing required before release.
