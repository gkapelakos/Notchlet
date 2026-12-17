package io.github.gkapelakos.notchlet;

import android.app.AlarmManager;
import android.content.*;
import android.hardware.camera2.*;
import android.os.*;
import android.text.format.DateFormat;
import java.util.*;

final class Device {
    private final Context context;
    private final Runnable changed;
    private final Set<String> lit = new HashSet<>();
    private boolean registered;
    String status = "Battery", details = "", alarm = "", torch = "Unavailable";
    boolean charging, plugged, enabled;
    int level = -1;

    Device(Context c, Runnable changed) { context = c; this.changed = changed; }

    void battery(Intent intent) {
        int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 0);
        int raw = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        level = raw >= 0 && scale > 0 ? raw*100/scale : -1;
        plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
        int state = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        charging = state == BatteryManager.BATTERY_STATUS_CHARGING;
        status = state == BatteryManager.BATTERY_STATUS_FULL ? "Full" : charging ? "Charging"
                : plugged ? "Plugged in · paused" : "On battery";
        if (level >= 0) status += "   " + level + "%";
        details = plugged ? "Connected" : "Disconnected";
        if (!charging) return;
        BatteryManager bm = context.getSystemService(BatteryManager.class);
        int ua = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
        int mv = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0);
        details = ua > 0 ? Math.round(ua / 1000f) + " mA" : "Current unavailable";
        if (ua > 0 && mv > 0) details += String.format(Locale.getDefault(), " · ≈%.1f W", ua * (double)mv / 1e9);
        long ms = Build.VERSION.SDK_INT >= 28 ? bm.computeChargeTimeRemaining() : -1;
        details += ms > 0 ? "\nFull in ≈" + ((ms+59999)/60000) + " min" : "\nTime unavailable";
    }

    void readAlarm() {
        AlarmManager.AlarmClockInfo next = context.getSystemService(AlarmManager.class).getNextAlarmClock();
        alarm = next == null ? "No upcoming alarm" : "Next alarm · " +
                DateFormat.format(DateFormat.is24HourFormat(context) ? "EEE HH:mm" : "EEE h:mm a", next.getTriggerTime());
    }

    private final CameraManager.TorchCallback callback = new CameraManager.TorchCallback() {
        @Override public void onTorchModeChanged(String id, boolean on) {
            if (on) lit.add(id); else lit.remove(id);
            update("Off");
        }

        @Override public void onTorchModeUnavailable(String id) {
            lit.remove(id);
            update("Unavailable");
        }

        private void update(String fallback) {
            if (!registered) return;
            enabled = !lit.isEmpty();
            torch = enabled ? "On" : fallback;
            changed.run();
        }
    };

    void start() {
        readAlarm();
        try {
            context.getSystemService(CameraManager.class).registerTorchCallback(callback, new Handler(Looper.getMainLooper()));
            registered = true;
        } catch (SecurityException | IllegalArgumentException ignored) { torch = "Unavailable"; }
    }

    void stop() {
        if (registered) context.getSystemService(CameraManager.class).unregisterTorchCallback(callback);
        registered = enabled = false;
        lit.clear();
        torch = "Unavailable";
    }
}
