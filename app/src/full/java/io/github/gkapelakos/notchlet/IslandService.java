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
    private static final int ALERT = 16, TORCH = 32, TIMER = 64, CLOCK = 128;
    private static boolean previewing;
    private final Device device = new Device(this, this::refresh);
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<String, ActivityInfo> timers = new LinkedHashMap<>();
    private Alert alert;
    private boolean replying, initialising;
    private long serial;
    private final Runnable expire = () -> { clearAlert(); refresh(); };

    static final class Alert {
        final String key, app, text;
        final long serial;
        PendingIntent action;
        RemoteInput input;

        Alert(StatusBarNotification item, long serial) {
            key = item.getKey();
            app = item.getPackageName();
            this.serial = serial;
            Notification n = item.getNotification();
            text = clean(n.extras.getCharSequence(Notification.EXTRA_TITLE)) + "\n"
                    + clean(n.extras.getCharSequence(Notification.EXTRA_TEXT));
            if (n.actions == null) return;
            for (Notification.Action candidate : n.actions) {
                if (candidate == null || candidate.actionIntent == null || candidate.getRemoteInputs() == null
                        || !app.equals(candidate.actionIntent.getCreatorPackage())) continue;
                if (Build.VERSION.SDK_INT >= 31 && (candidate.isAuthenticationRequired()
                        || candidate.actionIntent.isImmutable())) continue;
                for (RemoteInput r : candidate.getRemoteInputs()) {
                    if (r.getAllowFreeFormInput() && (Build.VERSION.SDK_INT < 28
                            || candidate.getSemanticAction() == Notification.Action.SEMANTIC_ACTION_REPLY
                            || (candidate.getSemanticAction() == Notification.Action.SEMANTIC_ACTION_NONE
                                && Notification.CATEGORY_MESSAGE.equals(n.category)))) {
                        input = r;
                        action = candidate.actionIntent;
                        return;
                    }
                }
            }
        }

        private static String clean(CharSequence text) {
            if (text == null) return "";
            return text.subSequence(0, Math.min(140, text.length())).toString().replace('\n', ' ');
        }
    }

    static Alert activeAlert() {
        return connected != null && connected.replying ? connected.alert : null;
    }

    static void endReply() {
        if (connected != null) {
            connected.clearAlert();
            connected.refresh();
        }
    }

    private void clearAlert() {
        handler.removeCallbacks(expire);
        alert = null;
        replying = false;
    }

    private boolean unlocked() {
        return getSystemService(PowerManager.class).isInteractive()
                && !getSystemService(KeyguardManager.class).isKeyguardLocked();
    }

    private void openReply() {
        if (alert == null || alert.action == null || !unlocked()) return;
        replying = true;
        handler.removeCallbacks(expire);
        handler.postDelayed(expire, 120000);
        try {
            startActivity(new Intent(this, ReplyActivity.class).putExtra("serial", alert.serial)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
                            | Intent.FLAG_ACTIVITY_MULTIPLE_TASK));
        } catch (SecurityException unavailable) { endReply(); }
        if (replying) hide();
    }

    private static IslandService connected;
    private SharedPreferences prefs;
    private WindowManager windows;
    private Context overlayContext;
    private Island island;
    private boolean listening, unplugged;
    private final Runnable clearPower = () -> { unplugged = false; refresh(); };
    private int current;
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
            String action = intent.getAction();
            if (Intent.ACTION_BATTERY_CHANGED.equals(action)) {
                boolean connectedBefore = device.plugged;
                device.battery(intent);
                if (connectedBefore && !device.plugged && unlocked() && !previewing) {
                    unplugged = true;
                    handler.removeCallbacks(clearPower);
                    handler.postDelayed(clearPower, 5000);
                }
            }
            if (AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED.equals(action)
                    || Intent.ACTION_TIMEZONE_CHANGED.equals(action) || Intent.ACTION_TIME_CHANGED.equals(action))
                device.readAlarm();
            if (NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED.equals(action)) clearAlert();
            if (Intent.ACTION_SCREEN_OFF.equals(action)) {
                clearAlert();
                hide();
            } else refresh();
        }
    };

    @Override public void onListenerConnected() {
        connected = this;
        prefs = getSharedPreferences("island", MODE_PRIVATE);
        overlayContext = this;
        if (Build.VERSION.SDK_INT >= 30) {
            android.view.Display display = getSystemService(android.hardware.display.DisplayManager.class)
                    .getDisplay(Display.DEFAULT_DISPLAY);
            if (display != null) overlayContext = createDisplayContext(display)
                    .createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null);
        }
        windows = overlayContext.getSystemService(WindowManager.class);
        prefs.registerOnSharedPreferenceChangeListener(this);
        configure();
    }

    @Override public void onSharedPreferenceChanged(SharedPreferences p, String key) {
        if ("enabled".equals(key) || "alerts".equals(key) || "clock".equals(key)) configure();
        else refresh();
    }

    private void configure() {
        stopListening();
        if (!prefs.getBoolean("enabled", false)) return;
        listening = true;
        device.start();
        IntentFilter filter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        filter.addAction(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED);
        filter.addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_USER_PRESENT);
        if (prefs.getBoolean("clock", false)) filter.addAction(Intent.ACTION_TIME_TICK);
        filter.addAction(Intent.ACTION_TIME_CHANGED);
        filter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        filter.addAction(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(changes, filter, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(changes, filter);
        initialising = true;
        StatusBarNotification[] all = getActiveNotifications();
        if (all != null) for (StatusBarNotification item : all) classify(item);
        initialising = false;
        refresh();
    }

    private boolean remove(String key) {
        return timers.remove(key) != null || calls.remove(key) != null || media.remove(key) != null || progress.remove(key) != null;
    }

    private boolean classify(StatusBarNotification item) {
        String key = item.getKey();
        boolean changed = remove(key);
        Notification n = item.getNotification();
        Bundle extras = n.extras;
        ActivityInfo data = new ActivityInfo(item);
        if (alert != null && alert.key.equals(key)) {
            clearAlert();
            changed = true;
        }
        if (item.isOngoing() && Notification.CATEGORY_CALL.equals(n.category)) {
            if (extras != null && extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER)
                    && !extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN)
                    && n.when > 0 && n.when <= System.currentTimeMillis()) data.started = n.when;
            calls.put(key, data);
        } else if (extras != null && extras.containsKey(Notification.EXTRA_MEDIA_SESSION)) {
            Object value = extras.get(Notification.EXTRA_MEDIA_SESSION);
            if (value instanceof MediaSession.Token) data.token = (MediaSession.Token) value;
            media.put(key, data);
        } else if (extras != null && (Notification.CATEGORY_ALARM.equals(n.category)
                || (item.isOngoing() && extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER)))) {
            if (extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER) && n.when > 0) {
                data.started = extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN) ? -n.when : n.when;
            }
            timers.put(key, data);
        } else if (extras != null && extras.getInt(Notification.EXTRA_PROGRESS_MAX) > 0
                && !extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE)) {
            int max = extras.getInt(Notification.EXTRA_PROGRESS_MAX);
            int done = extras.getInt(Notification.EXTRA_PROGRESS, -1);
            if (done < 0 || done >= max) return changed;
            data.percent = (int)(100L * done / max);
            progress.put(key, data);
        } else if (extras != null && !initialising && !replying && !previewing && !item.isOngoing()
                && (n.flags & Notification.FLAG_GROUP_SUMMARY) == 0 && n.visibility != Notification.VISIBILITY_SECRET
                && prefs.getBoolean("alerts", false) && unlocked() && Settings.canDrawOverlays(this)
                && !getPackageName().equals(item.getPackageName())
                && getSystemService(NotificationManager.class).getCurrentInterruptionFilter()
                    == NotificationManager.INTERRUPTION_FILTER_ALL) {
            clearAlert();
            alert = new Alert(item, ++serial);
            handler.postDelayed(expire, 12000);
        } else return changed;
        return true;
    }

    @Override public void onNotificationPosted(StatusBarNotification item) {
        if (listening && item != null && classify(item)) refresh();
    }

    @Override public void onNotificationRemoved(StatusBarNotification item) {
        if (item == null) return;
        boolean changed = remove(item.getKey());
        if (alert != null && alert.key.equals(item.getKey())) {
            clearAlert();
            changed = true;
        }
        if (changed) refresh();
    }

    private void refresh() {
        if (!listening || previewing || replying || !unlocked() || !Settings.canDrawOverlays(this)) {
            hide();
            return;
        }
        int active = CLOCK | (device.enabled ? TORCH : 0) | (alert != null ? ALERT : 0)
                | (timers.isEmpty() ? 0 : TIMER) | (progress.isEmpty() ? 0 : PROGRESS)
                | ((device.plugged || unplugged) ? POWER : 0) | (media.isEmpty() ? 0 : MEDIA) | (calls.isEmpty() ? 0 : CALL);
        int enabled = (prefs.getBoolean("alerts", false) ? ALERT : 0)
                | (prefs.getBoolean("clock", false) ? CLOCK : 0)
                | (prefs.getBoolean("torch", true) ? TORCH : 0)
                | (prefs.getBoolean("timers", true) ? TIMER : 0)
                | (prefs.getBoolean("progress", true) ? PROGRESS : 0)
                | (prefs.getBoolean("power", true) ? POWER : 0)
                | (prefs.getBoolean("music", true) ? MEDIA : 0)
                | (prefs.getBoolean("call", true) ? CALL : 0);
        int next = select(active, enabled);
        if (next == 0) { hide(); return; }
        Map<String, ActivityInfo> entries = next == CALL ? calls : next == MEDIA ? media :
                next == TIMER ? timers : next == PROGRESS ? progress : null;
        String id = entries == null ? "" : current == next && entries.containsKey(source)
                ? source : entries.keySet().iterator().next();
        ActivityInfo data = entries == null ? null : entries.get(id);
        if (next == ALERT) id = Long.toString(alert.serial);
        if (island == null) {
            island = new Island(overlayContext);
            island.addOnLayoutChangeListener((v,a,b,c,d,e,f,g,h) -> place(v));
            island.setOnApplyWindowInsetsListener((v,insets) -> { v.post(() -> place(v)); return insets; });
        }
        if (next != current || !source.equals(id)) island.reset();
        current = next;
        source = id;
        String title, detail = data == null ? device.status : data.app;
        switch (next) {
            case POWER: title = device.status; detail = device.details; break;
            case CALL: title = "Ongoing call"; break;
            case MEDIA: title = "♫   Media"; break;
            case TIMER: title = data.started < 0 ? "Timer" : data.started > 0 ? "Stopwatch" : "Alarm"; break;
            case TORCH: title = "Torch on"; break;
            case CLOCK:
                title = android.text.format.DateFormat.getTimeFormat(this).format(new java.util.Date());
                detail = device.alarm;
                break;
            case ALERT:
                title = alert.action == null ? "Notification" : "Hold to reply";
                detail = alert.app + "\n" + alert.text;
                break;
            default: title = "Progress   " + data.percent + "%";
        }
        island.setOnLongClickListener(next == ALERT && alert.action != null ? v -> { openReply(); return true; } : null);
        island.show(title, detail);
        island.timeline(data == null ? null : data.token, data == null ? 0 : data.started,
                next == POWER ? device.level : data == null ? -1 : data.percent);
        if (island.isAttachedToWindow() || island.getParent() != null) {
            return;
        }
        WindowManager.LayoutParams layout = new WindowManager.LayoutParams(-2, -2,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_SECURE,
                PixelFormat.TRANSLUCENT);
        layout.gravity = Gravity.TOP | Gravity.LEFT;
        layout.flags |= WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
        if (Build.VERSION.SDK_INT >= 28) layout.layoutInDisplayCutoutMode = Build.VERSION.SDK_INT >= 30 ? 3 : 1;
        if (Build.VERSION.SDK_INT >= 30) layout.setFitInsetsTypes(0);
        layout.x = getResources().getDisplayMetrics().widthPixels / 2 - Math.round(68 * getResources().getDisplayMetrics().density);
        layout.y = Math.round(6 * getResources().getDisplayMetrics().density);
        try { windows.addView(island, layout); }
        catch (WindowManager.BadTokenException | SecurityException denied) { island = null; }
    }

    private void place(View view) {
        if (view != island || !view.isAttachedToWindow()) return;
        WindowInsets insets = view.getRootWindowInsets();
        int width = getResources().getDisplayMetrics().widthPixels;
        if (Build.VERSION.SDK_INT >= 30) {
            WindowMetrics metrics = windows.getCurrentWindowMetrics();
            width = metrics.getBounds().width();
            insets = metrics.getWindowInsets();
        }
        Placement pos = new Placement(view, width, insets, prefs);
        pos.pad(view);
        WindowManager.LayoutParams lp = (WindowManager.LayoutParams)view.getLayoutParams();
        if (lp.x != pos.left || lp.y != pos.top) {
            lp.x = pos.left;
            lp.y = pos.top;
            windows.updateViewLayout(view, lp);
        }
    }

    @Override public void onConfigurationChanged(android.content.res.Configuration config) {
        super.onConfigurationChanged(config);
        hide();
        refresh();
    }

    private void hide() {
        if (island != null && island.getParent() != null) windows.removeViewImmediate(island);
        island = null;
        current = 0;
    }

    private void stopListening() {
        if (listening) unregisterReceiver(changes);
        listening = unplugged = device.plugged = false;
        handler.removeCallbacks(clearPower);
        clearAlert();
        timers.clear();
        device.stop();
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
