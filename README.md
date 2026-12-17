<img src="artwork/notchlet.svg" alt="Notchlet" width="100">

# Notchlet

Notchlet is a free, open-source Android app that puts music, calls, downloads and charging in a floating pill. Tap to see how much of a song is left or check the progress of a download without leaving your current app.

## Balanced mode

Brief transitions and visible-only timers are enabled by default. Expand the pill to see playback progress or elapsed call time when the source provides timing data. Collapse it to stop timed updates and release the media controller. Battery Saver suppresses motion and scheduled ticks. Download progress comes from Android notification updates.

Supports Android 8+ on ARM64 and x86-64. The settings screen follows light and dark mode and uses wallpaper colours on Android 12+. The launcher includes a themed icon on Android 13+.

## Try the preview

1. Tap the battery pill in Notchlet to expand or collapse it. This works without permissions.
2. To show live activities, grant **Display over other apps** and **Notification access** from the Access section. Select Notchlet in the system lists. Android may restrict notification access for sideloaded apps.
3. Switch on **Show over other apps** and leave Notchlet. Plug in power or start music. Tap the pill for details. It hides when you return to settings or turn off the screen.

Ongoing call notifications take priority over media sessions, followed by determinate progress notifications and external power. Paused sessions can remain visible until the player withdraws its notification. The overlay sits near the top of the usable screen. System windows and sensitive apps can hide it.

Android grants broad notification access. Notchlet checks activity type, progress, call timestamps and playback timing and keeps notification keys and package names in memory. It does not display message text or request network access. Turning the master switch off removes the overlay and stops processing events. Revoke notification access in Android settings to disconnect the listener.

## Build from source

Use JDK 17, Gradle 8.9, Android SDK 35, NDK r27c and stable Rust. Set ANDROID_HOME and ANDROID_NDK_HOME to the SDK and NDK directories.

    rustup target add aarch64-linux-android x86_64-linux-android
    cargo install cargo-ndk --locked
    cargo test --locked
    gradle :app:assembleDebug
    adb install -r app/build/outputs/apk/debug/app-debug.apk

See [PROJECT.md](PROJECT.md) for the battery test protocol and outstanding work. This preview has no measured battery results.

MIT licence.
