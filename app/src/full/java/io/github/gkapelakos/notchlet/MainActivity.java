package io.github.gkapelakos.notchlet;

import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;

public final class MainActivity extends Dashboard {
    private TextView overlay, notifications;
    private void toggle(String key, String title, boolean initial) {
        Switch control = new Switch(this);
        control.setText(title);
        control.setTextColor(getColor(R.color.ink));
        control.setTextSize(17);
        control.setPadding(dp(20), dp(14), dp(18), dp(14));
        control.setChecked(prefs.getBoolean(key, initial));
        int[][] states = {{android.R.attr.state_checked}, {}};
        control.setTrackTintList(new ColorStateList(states,
                new int[]{getColor(R.color.accent), 0xff778580}));
        control.setThumbTintList(ColorStateList.valueOf(0xffffffff));
        control.setOnCheckedChangeListener((button, checked) ->
                prefs.edit().putBoolean(key, checked).apply());
        shape(control, R.color.card, 20);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(6);
        page.addView(control, params);
    }

    private TextView access(Intent intent) {
        TextView link = row("", 16, R.color.accent, 8);
        link.setPadding(dp(20), dp(16), dp(20), dp(16));
        shape(link, R.color.card, 22);
        link.setOnClickListener(v -> {
            try { startActivity(intent); }
            catch (ActivityNotFoundException e) { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
        });
        return link;
    }

    @Override void extras() {
        row("Live activities", 21, R.color.ink, 24);
        toggle("enabled", "Show over other apps", false);
        toggle("music", "Media sessions", true);
        toggle("call", "Ongoing calls", true);
        toggle("progress", "Downloads and progress", true);
        toggle("power", "Power connected", true);
        toggle("torch", "Torch indicator", true);
        toggle("timers", "Clock app timers", true);
        toggle("clock", "Clock when idle", false);
        toggle("alerts", "Notification previews and replies", false);
        row("New notifications appear for 12 seconds. Tap to see text, then hold to reply when supported. Anyone looking at the unlocked screen can read an expanded preview.", 15, R.color.ink, 8);
        row("Access", 21, R.color.ink, 24);
        row("Both permissions are needed for live activities. Notification access lets Android share all notifications. Notchlet reads app identity, activity type, progress and playback timing locally. When previews are on, it temporarily holds the latest notification text and reply action in memory. Nothing is written to disk. Replies go to the source app only when you tap Send.", 15, R.color.ink, 8);
        overlay = access(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + getPackageName())));
        notifications = access(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
    }
    private boolean listenerEnabled() {
        String list = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
        if (list == null) return false;
        ComponentName service = new ComponentName(this, IslandService.class);
        for (String name : list.split(":")) {
            if (service.equals(ComponentName.unflattenFromString(name))) return true;
        }
        return false;
    }

    @Override protected void onResume() {
        super.onResume();
        boolean allowed = Build.VERSION.SDK_INT >= 27 ? getSystemService(NotificationManager.class)
                .isNotificationListenerAccessGranted(new ComponentName(this, IslandService.class)) : listenerEnabled();
        overlay.setText("Display over other apps   ·   " + (Settings.canDrawOverlays(this) ? "Allowed" : "Set up  ›"));
        notifications.setText("Notification access   ·   " + (allowed ? "Allowed" : "Set up  ›"));
        IslandService.preview(true);
    }

    @Override protected void onPause() {
        IslandService.preview(false);
        super.onPause();
    }
}
