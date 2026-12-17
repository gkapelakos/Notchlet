package io.github.gkapelakos.notchlet;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.media.MediaMetadata;
import android.media.session.*;
import android.os.SystemClock;
import android.text.format.DateUtils;
import java.util.Objects;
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
        setMaxLines(6);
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

    private static native long position(long base, long elapsed, float speed, long duration);
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Runnable tick = this::update;
    private MediaSession.Token token;
    private MediaController controller;
    private PlaybackState playback;
    private long started, duration;
    private int percent = -1;
    private float fraction = -1;
    private boolean saving;

    private final MediaController.Callback callback = new MediaController.Callback() {
        @Override public void onPlaybackStateChanged(PlaybackState value) {
            playback = value;
            update();
        }

        @Override public void onMetadataChanged(MediaMetadata value) {
            duration = value == null ? 0 : value.getLong(MediaMetadata.METADATA_KEY_DURATION);
            update();
        }

        @Override public void onSessionDestroyed() {
            stop();
            update();
        }
    };

    void timeline(MediaSession.Token session, long callStart, int progress) {
        boolean saver = getContext().getSystemService(PowerManager.class).isPowerSaveMode();
        if (Objects.equals(token, session) && started == callStart && percent == progress
                && saving == saver) return;
        stop();
        token = session;
        started = callStart;
        percent = progress;
        saving = saver;
        sync();
    }

    private void stop() {
        removeCallbacks(tick);
        if (controller != null) controller.unregisterCallback(callback);
        controller = null;
        playback = null;
        duration = 0;
    }

    void reset() {
        stop();
        token = null;
        started = 0;
        percent = -1;
        state = transition(state, 0);
    }

    @Override public void onVisibilityAggregated(boolean visible) {
        super.onVisibilityAggregated(visible);
        if (visible) sync();
        else stop();
    }

    @Override protected void onDetachedFromWindow() {
        stop();
        super.onDetachedFromWindow();
    }

    private void sync() {
        if (state != 2 || !isShown() || getWindowVisibility() != VISIBLE) {
            stop();
        } else if (token != null && controller == null) {
            try {
                controller = new MediaController(getContext(), token);
                controller.registerCallback(callback);
                playback = controller.getPlaybackState();
                MediaMetadata meta = controller.getMetadata();
                duration = meta == null ? 0 : meta.getLong(MediaMetadata.METADATA_KEY_DURATION);
            } catch (SecurityException unavailable) {
                stop();
            }
        }
        update();
    }

    private void update() {
        removeCallbacks(tick);
        boolean expanded = state == 2;
        String label = expanded ? compact + "\n" + detail : compact;
        float bar = expanded && percent >= 0 ? Math.min(1f, percent / 100f) : -1;
        boolean running = false;
        if (expanded && started < 0) {
            long left = Math.max(0, -started - System.currentTimeMillis());
            label += "\n" + DateUtils.formatElapsedTime((left + 999) / 1000);
            running = left > 0;
        } else
        if (expanded && started > 0) {
            label += "\n" + DateUtils.formatElapsedTime(Math.max(0, System.currentTimeMillis() - started) / 1000);
            running = true;
        } else if (expanded && playback != null && duration > 0 && playback.getPosition() >= 0) {
            long anchor = playback.getLastPositionUpdateTime();
            float speed = playback.getState() == PlaybackState.STATE_PLAYING && anchor > 0
                    ? playback.getPlaybackSpeed() : 0;
            long time = position(playback.getPosition(), SystemClock.elapsedRealtime() - anchor, speed, duration);
            label += "\n" + DateUtils.formatElapsedTime(time / 1000) + "  /  "
                    + DateUtils.formatElapsedTime(duration / 1000);
            bar = (float)time / duration;
            running = speed > 0 && time < duration;
        }
        if (!label.contentEquals(getText())) setText(label);
        if (bar != fraction) {
            fraction = bar;
            invalidate();
        }
        if (running && !saving && isShown() && getWindowVisibility() == VISIBLE)
            postDelayed(tick, 1000);
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (fraction < 0) return;
        float x = dp(24), y = getHeight() - dp(7), width = getWidth() - 2 * x;
        paint.setStrokeWidth(dp(3));
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(0xff34463f);
        canvas.drawLine(x, y, x + width, y, paint);
        paint.setColor(getCurrentTextColor());
        canvas.drawLine(x, y, x + width * fraction, y, paint);
    }

    private void render(int event) {
        int previous = state;
        state = transition(state, event);
        sync();
        if (previous == state) return;
        animate().cancel();
        boolean motion = ValueAnimator.areAnimatorsEnabled()
                && !getContext().getSystemService(PowerManager.class).isPowerSaveMode();
        setScaleX(motion ? .88f : 1f);
        setScaleY(motion ? .82f : 1f);
        setAlpha(motion ? .72f : 1f);
        if (motion) animate().scaleX(1).scaleY(1).alpha(1)
                .setInterpolator(new android.view.animation.DecelerateInterpolator())
                .setDuration(state == 2 ? 220 : 160).start();
    }
}
