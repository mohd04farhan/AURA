# AURA 2.1 phone checklist

These checks are pending until someone tests the updated APK on a phone. Turn off the old AURA V2 service first. Use one harmless app with a long scrollable document and another harmless app left unselected. Avoid private content and keep Stop within reach.

| Check | What to observe |
| --- | --- |
| Camera | Leave Hand mode active on the chosen app. Remove the hand for 75 seconds. Return with an extended finger. The session should remain active and reacquire the pointer. |
| Pause | With Pause gestures off, an open hand should not pause tracking. Check manual Pause and Resume. Camera use should stop while paused. |
| Recovery | If a camera interruption occurs, record the bar message and whether reconnection succeeds. Do not grant new permissions to diagnose this. |
| Swipe | Raise index and middle fingers. Wait for Two fingers. Move up, lower, then raise and move down. Test five swipes each way on the long page. Compare with the bar arrows. |
| Back and Home | Open a second page. Use two fingers left for Back. Hold a fist for about one second for Home. Repeat with the bar buttons. |
| Cursor | In Practice, note hits out of ten, displayed fps and ms while moving left and right. Compare with Battery saver off and on. Report any long freezes. |
| Eyes | Follow all six targets. Count hits out of ten on the practice board. Test a brief normal blink and one deliberate wink. Use Center if aim drifts during a live session. Briefly look away during Center, return and check that the dot can finish collecting a fresh set of samples. |
| Hybrid | Aim using eyes and pinch once. Keep holding and check that it does not repeat. |
| App and orientation | Switch to an unselected app. Input should be disabled there. Rotate during Hand mode. In Eyes mode, return to the calibrated orientation or recalibrate. |
| Stop | Test the Stop button and notification. Lock the device. The camera and overlay should disappear and should stay off after unlocking. |

If input fires after Stop or on a blocked screen, disable AURA 2.1 Accessibility immediately. Report the affected mode, app, bar message, and visible fps and ms. No camera footage or private screenshots are necessary.

## Automated checks for 2.1

[Candidate build 14](https://github.com/mohd04farhan/AURA/actions/runs/51508063100) passed 34 JVM tests and five Android 16 emulator tests. The hand model classified the pointing, two-finger and fist reference images. The face model returned usable iris and eyelid measurements for a reference portrait. A test app confirmed a first tap on two separate launches, scrolling in both directions and zoom from replayed measurements. Back returned to the dashboard, where input was blocked. Home reached the launcher. A slow frame was observed on the emulator. The fixture test does not measure live recognition accuracy or guarantee latency on a physical phone.

### Cursor response comparison

A synthetic step test compared the V2 and 2.1 hand filters. Feed 25 centered POINT samples at 33 ms intervals with the thumb gap at 0.8 palm lengths. Change the mirrored horizontal coordinate from 0.500 to 0.796 and leave the vertical coordinate at 0.500. This moves the aim from 50% to 90% of screen width. Count samples until the cursor reaches 86%, or 90% of the requested movement.

| Version | Samples to threshold |
| --- | ---: |
| V2 | 5 |
| 2.1 | 2 |

This measures smoothing delay only. It excludes capture time, model inference, rendering and Android input dispatch.
