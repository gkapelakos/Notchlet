package io.github.gkapelakos.notchlet;

import android.app.*;
import android.content.*;
import android.graphics.PixelFormat;
import android.os.*;
import android.media.session.MediaSession;
import android.provider.Settings;
import android.service.notification.*;
import android.view.*;
import java.util.LinkedHashMap;
import java.util.Map;

public final class IslandService extends NotificationListenerService
        implements SharedPreferences.OnSharedPreferenceChangeListener {
    static { System.loadLibrary("notchlet"); }
    private static native int select(int active, int enabled);
    private static final int POWER = 1, MEDIA = 2, CALL = 4, PROGRESS = 8;
    private static boolean previewing;
    private static IslandService connected;
    private SharedPreferences prefs;
    private WindowManager windows;
    private Island island;
    private boolean listening, powered;
    private int level, current;
    private String source = "";
    private static final class ActivityInfo {
        final String app;
        MediaSession.Token token;
        long started;
        int percent = -1;

        ActivityInfo(StatusBarNotification item) { app = item.getPackageName(); }
    }

    private final Map<String, ActivityInfo> calls = new LinkedHashMap<>();
    private final Map<String, ActivityInfo> media = new LinkedHashMap<>();
    private final Map<String, ActivityInfo> progress = new LinkedHashMap<>();

    static void preview(boolean visible) {
        previewing = visible;
        if (connected != null) connected.refresh();
    }

    private final BroadcastReceiver changes = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_BATTERY_CHANGED.equals(intent.getAction())) {
                powered = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
                int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 0);
                level = scale > 0 ? 100 * intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) / scale : -1;
            }
            if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) hide();
            else refresh();
        }
    };

    @Override public void onListenerConnected() {
        connected = this;
        prefs = getSharedPreferences("island", MODE_PRIVATE);
        windows = getSystemService(WindowManager.class);
        prefs.registerOnSharedPreferenceChangeListener(this);
        configure();
    }

    @Override public void onSharedPreferenceChanged(SharedPreferences p, String key) {
        if ("enabled".equals(key)) configure();
        else refresh();
    }

    private void configure() {
        stopListening();
        if (!prefs.getBoolean("enabled", false)) return;
        listening = true;
        IntentFilter filter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        filter.addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_USER_PRESENT);
        registerReceiver(changes, filter);
        StatusBarNotification[] all = getActiveNotifications();
        if (all != null) for (StatusBarNotification item : all) classify(item);
        refresh();
    }

    private boolean remove(String key) {
        return calls.remove(key) != null || media.remove(key) != null || progress.remove(key) != null;
    }

    private boolean classify(StatusBarNotification item) {
        String key = item.getKey();
        boolean changed = remove(key);
        Notification n = item.getNotification();
        Bundle extras = n.extras;
        ActivityInfo data = new ActivityInfo(item);
        if (item.isOngoing() && Notification.CATEGORY_CALL.equals(n.category)) {
            if (extras != null && extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER)
                    && !extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN)
                    && n.when > 0 && n.when <= System.currentTimeMillis()) data.started = n.when;
            calls.put(key, data);
        } else if (extras != null && extras.containsKey(Notification.EXTRA_MEDIA_SESSION)) {
            Object value = extras.get(Notification.EXTRA_MEDIA_SESSION);
            if (value instanceof MediaSession.Token) data.token = (MediaSession.Token) value;
            media.put(key, data);
        } else if (extras != null && !extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE)) {
            int max = extras.getInt(Notification.EXTRA_PROGRESS_MAX);
            int done = extras.getInt(Notification.EXTRA_PROGRESS, -1);
            if (done < 0 || done >= max) return changed;
            data.percent = (int)(100L * done / max);
            progress.put(key, data);
        } else return changed;
        return true;
    }

    @Override public void onNotificationPosted(StatusBarNotification item) {
        if (listening && item != null && classify(item)) refresh();
    }

    @Override public void onNotificationRemoved(StatusBarNotification item) {
        if (item != null && remove(item.getKey())) refresh();
    }

    private void refresh() {
        if (!listening || previewing || !getSystemService(PowerManager.class).isInteractive()
                || getSystemService(KeyguardManager.class).isKeyguardLocked()
                || !Settings.canDrawOverlays(this)) {
            hide();
            return;
        }
        int active = (progress.isEmpty() ? 0 : PROGRESS) | (powered ? POWER : 0) | (media.isEmpty() ? 0 : MEDIA) | (calls.isEmpty() ? 0 : CALL);
        int enabled = (prefs.getBoolean("progress", true) ? PROGRESS : 0)
                | (prefs.getBoolean("power", true) ? POWER : 0)
                | (prefs.getBoolean("music", true) ? MEDIA : 0)
                | (prefs.getBoolean("call", true) ? CALL : 0);
        int next = select(active, enabled);
        if (next == 0) { hide(); return; }
        Map<String, ActivityInfo> entries = next == CALL ? calls : next == MEDIA ? media : progress;
        String id = next == POWER ? "" : current == next && entries.containsKey(source)
                ? source : entries.keySet().iterator().next();
        ActivityInfo data = next == POWER ? null : entries.get(id);
        if (island == null) island = new Island(this);
        if (next != current || !source.equals(id)) island.reset();
        current = next;
        source = id;
        String title = next == POWER ? "Battery" + (level >= 0 ? "   " + level + "%" : "")
                : next == CALL ? "Ongoing call" : next == MEDIA ? "♫   Media"
                : "Progress   " + data.percent + "%";
        island.show(title, data == null ? "Power connected" : data.app);
        island.timeline(data == null ? null : data.token, data == null ? 0 : data.started,
                data == null ? level : data.percent);
        if (island.isAttachedToWindow() || island.getParent() != null) return;
        WindowManager.LayoutParams layout = new WindowManager.LayoutParams(-2, -2,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_SECURE,
                PixelFormat.TRANSLUCENT);
        layout.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        layout.y = Math.round(6 * getResources().getDisplayMetrics().density);
        try { windows.addView(island, layout); }
        catch (WindowManager.BadTokenException | SecurityException denied) { island = null; }
    }

    private void hide() {
        if (island != null && island.getParent() != null) windows.removeViewImmediate(island);
        island = null;
        current = 0;
    }

    private void stopListening() {
        if (listening) unregisterReceiver(changes);
        listening = powered = false;
        progress.clear();
        calls.clear();
        media.clear();
        hide();
    }

    @Override public void onListenerDisconnected() {
        if (connected == this) connected = null;
        if (prefs != null) prefs.unregisterOnSharedPreferenceChangeListener(this);
        stopListening();
    }

    @Override public void onDestroy() {
        onListenerDisconnected();
        super.onDestroy();
    }
}
