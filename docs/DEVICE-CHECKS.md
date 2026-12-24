# AURA 5 phone checklist

These checks are pending until someone tests the updated APK on a phone. Turn off older AURA services first. Use one harmless app with a long scrollable document and another harmless app left unselected. Avoid private content and keep Stop within reach.

| Check | What to observe |
| --- | --- |
| V5 pose | Learn a shape. Verify that startup with it does nothing. Point, then hold. Check one action and no repeat until another point. Forget and verify mappings are cleared. |
| Range and Touch | Calibrate both corners. Check 10 steady holds with no push, then 10 pushes. Count false taps and misses separately. |
| Expression | Check a relaxed face, ordinary conversation, winks and simultaneous smile and brow raise before testing each mapped expression. |
| Eye scroll | Look to the lower band, drift slightly, then return to the middle. Check stops on loss, blink and app switch. |
| Drawing | Draw two strokes, lose tracking while pinched, release, undo and save. Verify the PNG contains only ink and background. |
| Spoken tap | Test a still pointer, moving pointer and hand loss. Only a steady recent pointer should allow a spoken tap. |
| Report | Pause, resume, stop. Check the summary, copy and delete. Confirm it contains no app names, voice content or camera images. |
| Head | Follow six targets by turning gently. Log ten Practice taps, then compare with Eyes at the same distance. |
| Air mouse | Point right. Open the palm and reposition the hand left. Confirm the pointer stays put. Pinch on one key. |
| Pinch training | Train with two poses. Compare ten open-to-closed cycles in Practice before and after learning. Check Reset pinch. |
| Dwell | Before moving there should be no tap. Move to a new target and hold. Confirm one tap, then test a tracking interruption. |
| Smart scroll | With dwell off, move to the bottom center on a test page. Return to the middle to stop. Repeat at the top. |
| Profiles | Choose two test apps, change only one app’s fist mapping, then switch between them and verify the correct action. |
| Assistant | Verify the media keys with your own active player at low volume. Check Reading on and off. |
| Continuous scroll | Use a long document. Slide up with two fingers and hold. Lower the fingers, then test loss of tracking. Confirm repeats stop in both cases. |
| Drag | In a simple drawing app use Drag to mark two points. Verify one line. Try losing tracking after Pick and confirm no stray drop. |
| Custom controls | Change the left slide to Home, check the result in Practice, then reset. |
| Typing | Enter a short non-private draft with Shift, digits and delete. Test Copy and paste in an empty note. |
| Eye alignment | Enable Auto center on return. Leave the frame for two seconds. Look at the center dot after returning. Check large targets before and after. |
| Performance | Keep lighting and distance fixed. Note fps, mean ms and detection percentage in each mode. Check device warmth and battery drain over equal periods. |
| Idle island | Check the small pill at the top. Tap once to reveal Start. Collapse and expand it again. No duplicate Start or Stop should appear on the dashboard. |
| Choosing apps | Select all, clear all, choose one reader and save. Reopen, select all and cancel. Only the reader should remain selected. |
| Sensitivity | Compare finger travel at 50%, 100% and 150%. Check all corners and Reset. Reopen AURA. Eyes and Hybrid should share a separate setting. |
| Cursor loss | Move away from the center. Hide your hand while closing a pinch. The broken amber ring should stay at that spot with no tap. Bring the hand back open and aim again. Repeat in Eyes mode. |
| Live island | Expand, move, collapse, pause and resume using the pill. Verify that content just beside the collapsed pill accepts normal touch. |
| Camera | Leave Hand mode active on the chosen app. Remove the hand for 75 seconds. Return with an extended finger. The session should remain active and reacquire the pointer. |
| Pause | With Pause gestures off, an open hand should not pause tracking. Check manual Pause and Resume. Camera use should stop while paused. |
| Recovery | If a camera interruption occurs, record the expanded island message and whether reconnection succeeds. Do not grant new permissions to diagnose this. |
| Swipe | Raise index and middle fingers. Wait for Slide. Move up, lower, then raise and move down. Test five swipes each way on the long page. Compare with the island arrows. |
| Back and Home | Open a second page. Use two fingers left for Back. Hold a fist for about one second for Home. Repeat with the island buttons. |
| Cursor | In Practice, note hits out of ten, displayed fps and ms while moving left and right. Compare the three performance modes. Report any long freezes. |
| Eyes | Follow all six targets. Count hits out of ten on the practice board. Test a brief normal blink and one deliberate wink. Use Center if aim drifts during a live session. Briefly look away during Center, return and check that the dot can finish collecting a fresh set of samples. |
| Hybrid | Aim using eyes and pinch once. Keep holding and check that it does not repeat. |
| App and orientation | Switch to an unselected app. Input should be disabled there. Rotate during Hand mode. In Eyes mode, return to the calibrated orientation or recalibrate. |
| Stop | Test the Stop button and notification. Lock the device. The camera and overlay should disappear and should stay off after unlocking. |

If input fires after Stop or on a blocked screen, disable AURA 5 Accessibility immediately. Report the affected mode, app, expanded island message, and visible fps and ms. No camera footage or private screenshots are necessary.

## V5 synthetic pointer comparison

For the 33 ms alternating synthetic trace, the V5 filter measured 0.031% mean absolute deviation and one frame to 90% of the step. Physical results are pending.

## V4 synthetic pointer comparison

At 33 ms per simulated sample, the same test below produced 0.065% mean absolute deviation on V4 versus 0.088% on V3. The 90% step took one frame on V4 and two on V3. These are filter measurements. Hardware FPS, system latency, gesture accuracy, unintended clicks, camera recovery and thermal performance require physical phone tests.

## V3 synthetic pointer comparison

With a centered finger, alternate horizontal input by ±0.006 every 33 ms for 100 samples after 20 steady samples. Mean absolute cursor deviation was 0.260% of screen width on 2.2 and 0.088% on V3. Both reached 90% of the subsequent step in two frames. This test excludes real camera, inference and display delays.

## Earlier checks for 2.2

[Candidate build 16](https://github.com/mohd04farhan/AURA/actions/runs/51512797574) passed 41 unit tests and seven Android 16 emulator tests. The Android checks exercised the app picker, a slider input, saved settings, reset, the dashboard pill and live Start, Pause, Resume and Stop controls. A scripted loss of detection and a late frame both retained a passive ring. Replayed samples produced taps, scroll, zoom and navigation in an isolated test app. A slow frame occurred during camera startup. These results do not measure live tracking on a physical phone.

## Earlier results for 2.1

[Candidate build 14](https://github.com/mohd04farhan/AURA/actions/runs/51508063100) passed 34 JVM tests and five Android 16 emulator tests. The hand model classified the pointing, two-finger and fist reference images. The face model returned usable iris and eyelid measurements for a reference portrait. A test app confirmed a first tap on two separate launches, scrolling in both directions and zoom from replayed measurements. Back returned to the dashboard, where input was blocked. Home reached the launcher. A slow frame was observed on the emulator. The fixture test does not measure live recognition accuracy or guarantee latency on a physical phone.

### Cursor response comparison

A synthetic step test compared the V2 and 2.1 hand filters. Feed 25 centered POINT samples at 33 ms intervals with the thumb gap at 0.8 palm lengths. Change the mirrored horizontal coordinate from 0.500 to 0.796 and leave the vertical coordinate at 0.500. This moves the aim from 50% to 90% of screen width. Count samples until the cursor reaches 86%, or 90% of the requested movement.

| Version | Samples to threshold |
| --- | ---: |
| V2 | 5 |
| 2.1 | 2 |

This measures smoothing delay only. It excludes capture time, model inference, rendering and Android input dispatch.
