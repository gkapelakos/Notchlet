package io.github.gkapelakos.notchlet;

public final class MainActivity extends Dashboard {
    @Override void extras() {
        row("Notchlet Lite", 21, R.color.ink, 24);
        row("This test runs inside the app. It has no access to notifications or other apps. No camera images are captured.", 16, R.color.ink, 8);
    }
}
