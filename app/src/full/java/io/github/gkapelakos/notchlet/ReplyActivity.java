package io.github.gkapelakos.notchlet;

import android.app.*;
import android.content.Intent;
import android.os.Bundle;
import android.view.WindowManager;
import android.widget.*;

public final class ReplyActivity extends Activity {
    private EditText input;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        IslandService.Alert alert = IslandService.activeAlert();
        if (alert == null || alert.action == null || alert.serial != getIntent().getLongExtra("serial", -1)) {
            finish();
            return;
        }
        setTitle("Reply via " + alert.app);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        int gap = Math.round(18 * getResources().getDisplayMetrics().density);
        form.setPadding(gap, gap, gap, gap);
        TextView original = new TextView(this);
        original.setText(alert.text);
        original.setMaxLines(5);
        form.addView(original);
        input = new EditText(this);
        input.setHint("Your reply");
        input.setSaveEnabled(false);
        input.setMaxLines(4);
        form.addView(input);
        Button send = new Button(this);
        send.setText("Send");
        send.setFilterTouchesWhenObscured(true);
        send.setOnClickListener(v -> {
            String message = input.getText().toString().trim();
            if (message.isEmpty()) return;
            if (IslandService.activeAlert() != alert || getSystemService(KeyguardManager.class).isKeyguardLocked()) {
                Toast.makeText(this, "Notification changed. Reply cancelled.", Toast.LENGTH_SHORT).show();
                finish();
                return;
            }
            send.setEnabled(false);
            Bundle result = new Bundle();
            result.putCharSequence(alert.input.getResultKey(), message);
            Intent data = new Intent();
            RemoteInput.addResultsToIntent(new RemoteInput[]{alert.input}, data, result);
            try {
                alert.action.send(this, 0, data);
            } catch (PendingIntent.CanceledException | SecurityException unavailable) {
                Toast.makeText(this, "Reply unavailable. Open the source app.", Toast.LENGTH_LONG).show();
            }
            finish();
        });
        form.addView(send);
        setContentView(form);
        input.requestFocus();
    }

    @Override protected void onStop() {
        super.onStop();
        if (!isChangingConfigurations()) {
            IslandService.endReply();
            finish();
        }
    }
}
