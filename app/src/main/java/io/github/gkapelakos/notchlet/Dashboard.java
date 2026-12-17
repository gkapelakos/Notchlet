package io.github.gkapelakos.notchlet;

import android.app.*;
import android.content.*;

import android.graphics.drawable.GradientDrawable;

import android.os.*;

import android.view.*;
import android.widget.*;

abstract class Dashboard extends Activity {
    SharedPreferences prefs;
    LinearLayout page;
    TextView charge, sensors, position;
    Device device;
    long timer;
    FrameLayout root;
    Island sample;

    int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }

    void shape(View view, int colour, int radius) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(getColor(colour));
        bg.setCornerRadius(dp(radius));
        view.setBackground(bg);
    }

    TextView row(String label, int size, int colour, int gap) {
        TextView text = new TextView(this);
        text.setText(label);
        text.setTextSize(size);
        text.setTextColor(getColor(colour));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(gap);
        page.addView(text, params);
        return text;
    }

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs = getSharedPreferences("island", MODE_PRIVATE);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(getColor(R.color.surface));
        boolean light = (getResources().getConfiguration().uiMode & 48) == 16;
        if (light) scroll.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR |
                View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);

        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        else scroll.setSystemUiVisibility(scroll.getSystemUiVisibility() | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.layoutInDisplayCutoutMode = Build.VERSION.SDK_INT >= 30 ? 3 : 1;
            getWindow().setAttributes(lp);
        }
        scroll.setOnApplyWindowInsetsListener((v, i) -> {
            v.setPadding(dp(20),dp(160),dp(20),dp(28)+i.getSystemWindowInsetBottom());
            v.post(this::place);
            return i;
        });
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(page);
        TextView title = row("Notchlet", 36, R.color.ink, 8);
        title.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, getApplicationInfo().loadIcon(getPackageManager()), null);

        root = new FrameLayout(this);
        root.addView(scroll);
        sample = new Island(this);
        root.addView(sample, new FrameLayout.LayoutParams(-2,-2));
        sample.addOnLayoutChangeListener((v,x,y,r,b,ox,oy,or,ob) -> place());
        device = new Device(this, this::refresh);
        timer = saved == null ? 0 : saved.getLong("timer");
        position = row("", 15, R.color.accent, 10);
        row("Tap the pill to expand. If it misses the camera, adjust the offsets below.", 16, R.color.ink, 8);
        Switch manual = new Switch(this);
        manual.setText("Manual calibration");
        manual.setTextColor(getColor(R.color.ink));
        manual.setMinHeight(dp(48));
        manual.setChecked(prefs.getBoolean("manual", false));
        page.addView(manual);
        SeekBar x = slider("Horizontal", "dx", 220);
        SeekBar y = slider("Vertical", "dy", 100);
        x.setEnabled(manual.isChecked());
        y.setEnabled(manual.isChecked());
        manual.setOnCheckedChangeListener((v, checked) -> {
            prefs.edit().putBoolean("manual", checked).apply();
            x.setEnabled(checked);
            y.setEnabled(checked);
            place();
        });
        row("Live status", 21, R.color.ink, 18);
        TextClock clock = new TextClock(this);
        clock.setTextColor(getColor(R.color.accent));
        clock.setTextSize(32);
        page.addView(clock);
        sensors = row("", 16, R.color.ink, 6);
        charge = row("", 16, R.color.ink, 12);
        Button countdown = new Button(this);
        countdown.setText("Timer / stop");
        countdown.setOnClickListener(v -> {
            if (timer != 0) setTimer(0);
            else new AlertDialog.Builder(this).setTitle("Silent countdown")
                    .setItems(new String[]{"1 minute", "5 minutes", "15 minutes", "30 minutes"},
                        (dialog, index) -> setTimer(System.currentTimeMillis() +
                                new int[]{1, 5, 15, 30}[index] * 60000L)).show();
        });
        page.addView(countdown);
        Button stopwatch = new Button(this);
        stopwatch.setText("Stopwatch / stop");
        stopwatch.setOnClickListener(v -> setTimer(timer == 0 ? -System.currentTimeMillis() : 0));
        page.addView(stopwatch);
        row("Battery power is estimated from net current and voltage. The timer is a silent preview.", 14, R.color.ink, 6);
        row("Balanced", 21, R.color.ink, 24);
        row("Expand the pill for live progress. Collapse it to stop the clock. Battery Saver pauses motion and timed updates.", 15, R.color.ink, 8);

        extras();
        setContentView(root);
    }

    abstract void extras();

    private SeekBar slider(String name, String key, int range) {
        TextView label = row("", 15, R.color.ink, 4);
        SeekBar bar = new SeekBar(this);
        bar.setContentDescription(name);
        bar.setMax(range*2);
        bar.setProgress(range + prefs.getInt(key, 0));
        label.setText(name + "   " + (bar.getProgress()-range) + " dp");
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
            public void onProgressChanged(SeekBar s, int value, boolean fromUser) {
                prefs.edit().putInt(key, value-range).apply();
                label.setText(name + "   " + (value-range) + " dp");
                place();
            }
        });
        page.addView(bar, new LinearLayout.LayoutParams(-1, dp(44)));
        return bar;
    }

    private void place() {
        if (root.getWidth() == 0) return;
        Placement pos = new Placement(sample, root.getWidth(), root.getRootWindowInsets(), prefs);
        pos.pad(sample);
        sample.setX(pos.left);
        sample.setY(pos.top);
        position.setText(pos.detected ? "Camera cutout detected" : "No top cutout reported · centred fallback");
        View content = root.getChildAt(0);
        int inset = Math.max(dp(112), pos.top + sample.getMeasuredHeight() + dp(8));
        if (content.getPaddingTop() != inset)
            content.setPadding(dp(20), inset, dp(20), content.getPaddingBottom());
    }

    private void setTimer(long value) {
        timer = value;
        sample.reset();
        refresh();
        if (value != 0) sample.performClick();
    }

    private void refresh() {
        sensors.setText(device.alarm + "\nTorch · " + device.torch);
        charge.setText(device.status + "\n" + device.details);
        boolean timing = timer != 0;
        sample.show(timing ? (timer > 0 ? "Timer" : "Stopwatch") : device.enabled ? "Torch on" : device.status,
                timing ? "Silent preview" : device.enabled ? device.status : device.details);
        sample.timeline(null, -timer, timing ? -1 : device.level);
    }

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        public void onReceive(Context c, Intent i) {
            if (Intent.ACTION_BATTERY_CHANGED.equals(i.getAction())) device.battery(i);
            else device.readAlarm();
            refresh();
        }
    };

    @Override protected void onStart() {
        super.onStart();
        device.start();
        IntentFilter filter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        filter.addAction(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED);
        filter.addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED);
        registerReceiver(receiver, filter);
        refresh();
    }

    @Override protected void onStop() {
        unregisterReceiver(receiver);
        device.stop();
        super.onStop();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        out.putLong("timer", timer);
        super.onSaveInstanceState(out);
    }
}
