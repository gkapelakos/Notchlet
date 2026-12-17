package io.github.gkapelakos.notchlet;

import android.content.SharedPreferences;
import android.graphics.Rect;
import android.os.Build;
import android.view.*;

final class Placement {
    final int left, top, padding;
    final boolean detected;

    Placement(View pill, int width, WindowInsets insets, SharedPreferences prefs) {
        float d = pill.getResources().getDisplayMetrics().density;
        Rect camera = null;
        if (Build.VERSION.SDK_INT >= 28 && insets != null && insets.getDisplayCutout() != null) {
            for (Rect b : insets.getDisplayCutout().getBoundingRects()) {
                if (b.bottom <= insets.getDisplayCutout().getSafeInsetTop() && b.width() < width * .8
                        && (camera == null || b.width() > camera.width())) camera = b;
            }
        }
        detected = camera != null;
        boolean manual = prefs.getBoolean("manual", false);
        int centre = detected ? camera.centerX() : width / 2;
        if (manual) centre += Math.round(d * prefs.getInt("dx", 0));
        left = Math.max(0, Math.min(width - pill.getMeasuredWidth(), centre - pill.getMeasuredWidth()/2));
        int origin = detected ? Math.max(0, camera.top - Math.round(4*d)) : Math.round(6*d);
        top = Math.max(0, origin + (manual ? Math.round(d*prefs.getInt("dy", 0)) : 0));
        padding = Math.max(Math.round(10*d), (detected ? camera.bottom :
                insets == null ? 0 : insets.getSystemWindowInsetTop()) - top + Math.round(3*d));
    }

    void pad(View v) {
        if (v.getPaddingTop() != padding)
            v.setPadding(v.getPaddingLeft(), padding, v.getPaddingRight(), v.getPaddingBottom());
    }
}
