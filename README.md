<img src="artwork/notchlet.svg" alt="Notchlet" width="100">

# Notchlet

Notchlet is a free, open-source Android status pill with Material You colours and a Rust core. Alpha 2 supports Android 8+ on ARM64 and x86-64.

## Choose a build

**Lite** is the recommended first test. It declares zero Android permissions. Test camera alignment, flashlight status, clock, next alarm, silent timers, stopwatch and live battery data inside the app. It cannot appear over other apps or read notifications.

**Full** adds the floating pill, call and playback timing, progress, clock app activities, and optional notification previews and replies. Android may block direct installation because of notification listener access. Leave Play Protect enabled. The Full AAB is for Google Play internal testing and cannot be installed directly. Alpha 2 uses a dedicated signing certificate. A debug-signed Alpha 1 installation cannot be upgraded in place.

## Try it

1. Open the dashboard. Android 9+ can report a top display cutout. Otherwise the pill starts centred. Tap to expand. Turn on Manual calibration to adjust horizontal and vertical offsets in dp. Turning it off restores automatic positioning. Android controls the status bar and may move or cover overlays.
2. Connect power. The device may provide current, voltage and time to full. Watts are approximate net power at the battery, not adapter output. Values update on battery broadcasts. Torch availability and the next alarm depend on Android and the device. The dashboard timers are silent demonstrations, not persistent alarms.
3. In Full, review [privacy](PRIVACY.md), allow display over other apps and notification access, then turn on the overlay and leave the dashboard. Clock is an optional idle display. Third-party countdowns and stopwatches require compatible notification metadata. Battery Saver pauses scheduled progress updates.
4. To try replies, opt in to notification previews. Tap to expand a new alert. Hold a pill labelled **Hold to reply**, check the app and message, type a reply and tap **Send**. Only supported free-form reply actions qualify. No automatic replies. A changed or expired notification cancels the action.

## Build from source

Use JDK 17, Gradle 8.9, Android SDK 35, NDK r27c and stable Rust. Set ANDROID_HOME and ANDROID_NDK_HOME to the SDK and NDK directories.

    rustup target add aarch64-linux-android x86_64-linux-android
    cargo install cargo-ndk --locked
    cargo test --locked
    gradle :app:assembleLiteDebug :app:assembleFullDebug :app:bundleFullRelease
    adb install -r app/build/outputs/apk/lite/debug/app-lite-debug.apk

See [PROJECT.md](PROJECT.md) for the battery test protocol and outstanding work. This preview has no measured battery results.

MIT licence.
