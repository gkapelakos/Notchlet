# Notchlet

A Rust-powered Android status pill. See [the project brief](PROJECT.md) for milestones and battery tests.

The first prototype runs inside its activity. Connect power, tap the pill twice and unplug. Expect compact, expanded, compact and hidden states. The preview button also works without a charger.

## Build
Use JDK 17, Gradle 8.9, Android SDK 35, NDK r27 and stable Rust. Set ANDROID_HOME and ANDROID_NDK_HOME to the SDK and NDK directories.

    rustup target add aarch64-linux-android x86_64-linux-android
    cargo install cargo-ndk --locked
    cargo test --locked
    gradle :app:assembleDebug
    adb install -r app/build/outputs/apk/debug/app-debug.apk

Android 8 or later, ARM64 or x86-64. Gradle invokes cargo-ndk before packaging.

Licensed under GPL-3.0-or-later.
