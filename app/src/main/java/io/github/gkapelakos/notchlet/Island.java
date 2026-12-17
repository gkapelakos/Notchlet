package io.github.gkapelakos.notchlet;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.PowerManager;
import android.view.Gravity;
import android.widget.TextView;

final class Island extends TextView {
    static { System.loadLibrary("notchlet"); }
    private static native int transition(int state, int event);
    private int state;
    private String compact = "", detail = "";

    Island(Context context) {
        super(context);
        GradientDrawable background = new GradientDrawable();
        background.setColor(Color.BLACK);
        background.setCornerRadius(dp(26));
        setBackground(background);
        setTextColor(context.getColor(R.color.mint));
        setGravity(Gravity.CENTER);
        setTextSize(16);
        setMaxLines(3);
        setMaxWidth((int)(context.getResources().getDisplayMetrics().widthPixels * .86));
        setMinHeight(dp(48));
        setMinWidth(dp(136));
        setPadding(dp(22), dp(10), dp(22), dp(10));
        setOnClickListener(v -> render(2));
    }

    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }

    void show(String title, String subtitle) {
        if (state != 0 && compact.equals(title) && detail.equals(subtitle)) return;
        compact = title;
        detail = subtitle;
        render(1);
    }

    void reset() { state = transition(state, 0); }

    private void render(int event) {
        state = transition(state, event);
        setText(state == 2 ? compact + "\n" + detail : compact);
        if (event == 2 && ValueAnimator.areAnimatorsEnabled()
                && !getContext().getSystemService(PowerManager.class).isPowerSaveMode()) {
            setScaleX(.92f);
            setScaleY(.92f);
            animate().scaleX(1).scaleY(1).setDuration(160).start();
        }
    }
}
