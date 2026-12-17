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

public final class MainActivity extends Activity {
    private SharedPreferences prefs;
    private LinearLayout page;
    private TextView overlay, notifications;
    private Island sample;

    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }

    private void shape(View view, int colour, int radius) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(getColor(colour));
        bg.setCornerRadius(dp(radius));
        view.setBackground(bg);
    }

    private TextView row(String label, int size, int colour, int gap) {
        TextView text = new TextView(this);
        text.setText(label);
        text.setTextSize(size);
        text.setTextColor(getColor(colour));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(gap);
        page.addView(text, params);
        return text;
    }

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

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs = getSharedPreferences("island", MODE_PRIVATE);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(getColor(R.color.surface));
        boolean light = (getResources().getConfiguration().uiMode & 48) == 16;
        if (light) scroll.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR |
                View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        scroll.setOnApplyWindowInsetsListener((view, insets) -> {
            view.setPadding(dp(22), insets.getSystemWindowInsetTop() + dp(16),
                    dp(22), insets.getSystemWindowInsetBottom() + dp(24));
            return insets;
        });
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(page);
        TextView title = row("Notchlet", 36, R.color.ink, 8);
        title.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, getApplicationInfo().loadIcon(getPackageManager()), null);
        LinearLayout preview = new LinearLayout(this);
        preview.setOrientation(LinearLayout.VERTICAL);
        preview.setGravity(Gravity.CENTER);
        shape(preview, R.color.tint, 32);
        preview.setPadding(0, dp(32), 0, dp(24));
        sample = new Island(this);
        preview.addView(sample);
        TextView hint = new TextView(this);
        hint.setText("Tap the pill to expand or collapse");
        hint.setTextColor(getColor(R.color.on_tint));
        hint.setPadding(0, dp(18), 0, 0);
        preview.addView(hint);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(20);
        page.addView(preview, params);
        row("Balanced", 21, R.color.ink, 24);
        row("Expand the pill for live progress. Collapse it to stop the clock. Battery Saver pauses motion and timed updates.", 15, R.color.ink, 8);
        row("Live activities", 21, R.color.ink, 24);
        toggle("enabled", "Show over other apps", false);
        toggle("music", "Media sessions", true);
        toggle("call", "Ongoing calls", true);
        toggle("progress", "Downloads and progress", true);
        toggle("power", "Power connected", true);
        row("Access", 21, R.color.ink, 24);
        row("Both permissions are needed for live activities. Notification access lets Android share all notifications. Notchlet reads app identity, activity type, progress and playback timing locally. It never saves notification content.", 15, R.color.ink, 8);
        overlay = access(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + getPackageName())));
        notifications = access(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
        setContentView(scroll);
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
        int level = getSystemService(BatteryManager.class).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        sample.show(level >= 0 && level <= 100 ? "Battery   " + level + "%" : "Battery", "Notchlet preview");
        sample.timeline(null, 0, level);
        IslandService.preview(true);
    }

    @Override protected void onPause() {
        IslandService.preview(false);
        super.onPause();
    }
}
