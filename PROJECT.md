# Notchlet · Project brief

Build an open-source Android counterpart to Dynamic Island. Aim for familiar gestures, layout and timing wherever Android permits them. Preserve battery life over decorative motion.

## Preview · 0.4.0 Alpha 2
Lite is an in-app test with no declared permissions. Full uses the optional overlay and listener described below. Both use Android cutout geometry and optional manual offsets. See README.md for current features.

The settings activity previews a tappable battery pill. An opt-in Android notification listener hosts the overlay and registers for power and screen broadcasts while enabled. Rust handles expansion and activity priority through JNI. Java owns system permissions, lifecycle and dynamic colours. Balanced mode estimates playback position from player callbacks in Rust. A visible, expanded timer refreshes once per second while running. Collapse, screen-off and Battery Saver stop scheduled ticks. The app has no periodic background worker or wake lock.

## Delivery plan
1. Test the overlay on real devices, including cutout placement and manual offsets. Test rotation, split screen, large fonts and permission revocation. Keep touches outside the pill available to other apps.
2. Add per-app filtering and media transport controls. Tap to open the source, hold for controls and swipe to dismiss. Keep notification content in memory only. Start with media, calls, timers, navigation and downloads.
3. Support two concurrent activities with compact and minimal views. Prioritise calls over media and restore the previous activity on removal. Test interruptions and stale callbacks.
4. Tune finite transitions against reference timings. Honour reduced motion and Battery Saver. Test centred and offset cameras on physical devices before distribution.

Android application overlays sit below critical system windows, including the status bar. Some apps block overlays. Fall back below the status bar. Third-party apps determine which live updates and actions are available. Apple Live Activities cannot be consumed directly.

## Battery acceptance criteria
- Zero app-owned periodic wake-ups, wake locks, network requests and continuous redraws at rest. Ignore unchanged output. Never request exemption from battery optimisation.
- Use callbacks for state changes. Render only visible changes. Cancel pending animation work on hide. Avoid timer ticks while the display is off.
- Compare three paired eight-hour unplugged idle runs with the feature disabled and enabled on the same handset. Alternate order and match radios, ambient temperature and initial charge. Target less than one additional percentage point per eight hours. Record charge-counter deltas and spread. Treat results below sensor resolution as inconclusive.
- Repeat with 30 minutes of identical music playback and scripted events at fixed brightness. Inspect Perfetto scheduling and frames, plus adb shell dumpsys batterystats for alarms and wake locks. Record device, OS, commit and results before claiming efficiency.

No device measurements yet.
