package io.github.gkapelakos.notchlet;

import android.app.*;
import android.content.*;
import android.graphics.PixelFormat;
import android.os.*;
import android.provider.Settings;
import android.service.notification.*;
import android.view.*;
import java.util.LinkedHashMap;
import java.util.Map;

public final class IslandService extends NotificationListenerService
        implements SharedPreferences.OnSharedPreferenceChangeListener {
    static { System.loadLibrary("notchlet"); }
    private static native int select(int active, int enabled);
    private static final int POWER = 1, MEDIA = 2, CALL = 4;
    private static boolean previewing;
    private static IslandService connected;
    private SharedPreferences prefs;
    private WindowManager windows;
    private Island island;
    private boolean listening, powered;
    private int level, current;
    private String source = "";
    private final Map<String,String> calls = new LinkedHashMap<>();
    private final Map<String,String> media = new LinkedHashMap<>();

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
        filter.addAction(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_USER_PRESENT);
        registerReceiver(changes, filter);
        StatusBarNotification[] all = getActiveNotifications();
        if (all != null) for (StatusBarNotification item : all) classify(item);
        refresh();
    }

    private void classify(StatusBarNotification item) {
        String key = item.getKey();
        calls.remove(key);
        media.remove(key);
        Notification n = item.getNotification();
        if (item.isOngoing() && Notification.CATEGORY_CALL.equals(n.category))
            calls.put(key, item.getPackageName());
        else if (n.extras != null && n.extras.containsKey(Notification.EXTRA_MEDIA_SESSION))
            media.put(key, item.getPackageName());
    }

    @Override public void onNotificationPosted(StatusBarNotification item) {
        if (!listening || item == null) return;
        String key = item.getKey();
        boolean existing = calls.containsKey(key) || media.containsKey(key);
        classify(item);
        if (existing || calls.containsKey(key) || media.containsKey(key)) refresh();
    }

    @Override public void onNotificationRemoved(StatusBarNotification item) {
        if (item == null) return;
        if (calls.remove(item.getKey()) != null || media.remove(item.getKey()) != null) refresh();
    }

    private void refresh() {
        if (!listening || previewing || !getSystemService(PowerManager.class).isInteractive()
                || getSystemService(KeyguardManager.class).isKeyguardLocked()
                || !Settings.canDrawOverlays(this)) {
            hide();
            return;
        }
        int active = (powered ? POWER : 0) | (media.isEmpty() ? 0 : MEDIA) | (calls.isEmpty() ? 0 : CALL);
        int enabled = (prefs.getBoolean("power", true) ? POWER : 0)
                | (prefs.getBoolean("music", true) ? MEDIA : 0)
                | (prefs.getBoolean("call", true) ? CALL : 0);
        int next = select(active, enabled);
        if (next == 0) { hide(); return; }
        String id = next == POWER ? "" : (next == MEDIA ? media : calls).values().iterator().next();
        if (island == null) island = new Island(this);
        if (next != current || !source.equals(id)) island.reset();
        current = next;
        source = id;
        String charge = level >= 0 ? "   " + level + "%" : "";
        island.show(next == POWER ? "Battery" + charge : next == CALL ? "Ongoing call" : "♫   Media",
                next == POWER ? "Power connected" : id);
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
