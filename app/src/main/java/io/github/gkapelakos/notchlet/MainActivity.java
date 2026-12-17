package io.github.gkapelakos.notchlet;

import android.app.Activity;
import android.content.*;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.widget.*;

public final class MainActivity extends Activity {
    static { System.loadLibrary("notchlet"); }
    private static native int transition(int state, int event);
    private static final int HIDE = 0, SHOW = 1, TOGGLE = 2;
    private TextView pill;
    private int state, percent = -1;
    private boolean powered;

    private final BroadcastReceiver battery = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 0);
            int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            powered = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
            update(powered ? SHOW : HIDE, scale > 0 && level >= 0 ? level * 100 / scale : -1);
        }
    };

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            view.setPadding(0, insets.getSystemWindowInsetTop() + dp(12), 0, 0);
            return insets;
        });
        pill = new TextView(this);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(Color.BLACK);
        shape.setCornerRadius(dp(28));
        pill.setBackground(shape);
        pill.setTextColor(0xff95efbe);
        pill.setGravity(Gravity.CENTER);
        pill.setPadding(dp(24), dp(12), dp(24), dp(12));
        pill.setMinHeight(dp(48));
        pill.setVisibility(View.INVISIBLE);
        pill.setOnClickListener(v -> update(TOGGLE, percent));
        root.addView(pill);

        Button preview = new Button(this);
        preview.setText("Preview • tap the pill to expand");
        preview.setOnClickListener(v -> update(SHOW, percent));
        root.addView(preview);
        setContentView(root);
    }

    private void update(int event, int level) {
        int next = transition(state, event);
        String charge = level < 0 ? "Battery" : level + "%";
        String label = next == 2 ? charge + "\n" +
            (powered ? "Power connected" : "On battery") : "⚡  " + charge;
        percent = level;
        if (next == state && (next == 0 || label.contentEquals(pill.getText()))) return;
        state = next;
        pill.setVisibility(state == 0 ? View.INVISIBLE : View.VISIBLE);
        if (state != 0) pill.setText(label);
    }

    @Override protected void onStart() {
        super.onStart();
        registerReceiver(battery, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
    }

    @Override protected void onStop() {
        unregisterReceiver(battery);
        update(HIDE, percent);
        super.onStop();
    }
}
