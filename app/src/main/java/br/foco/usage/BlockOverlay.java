package br.foco.usage;

import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.PixelFormat;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Locale;

final class BlockOverlay {
    private final Context context;
    private final WindowManager windows;
    private final ReleaseStore releases;
    private final String key;
    private final Runnable release;
    private final Runnable goHome;
    private final ScrollView view;
    private final TextView message;
    private final Button action;
    private final Button cancel;

    BlockOverlay(Context context, String pkg, ReleaseStore releases, Runnable release, Runnable goHome) {
        this.context = context;
        this.releases = releases;
        this.release = release;
        this.goHome = goHome;
        windows = context.getSystemService(WindowManager.class);
        key = "app:" + pkg;

        view = new ScrollView(context);
        view.setFillViewport(true);
        view.setBackgroundColor(0xff173f37);
        LinearLayout panel = new LinearLayout(context);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setGravity(Gravity.CENTER);
        panel.setPadding(dp(24), dp(28), dp(24), dp(28));
        view.addView(panel);

        panel.addView(text(16, context.getString(R.string.brand), 0xffd6f1a5));
        ImageView icon = new ImageView(context);
        CharSequence label = pkg;
        try {
            PackageManager manager = context.getPackageManager();
            icon.setImageDrawable(manager.getApplicationIcon(pkg));
            label = manager.getApplicationLabel(manager.getApplicationInfo(pkg, 0));
        } catch (PackageManager.NameNotFoundException missing) {
            icon.setImageResource(R.drawable.foco_mark);
        }
        panel.addView(icon, new LinearLayout.LayoutParams(dp(56), dp(56)));
        panel.addView(text(21, label, 0xffd6f1a5));
        panel.addView(text(30, context.getString(R.string.budget_reached), 0xffffffff));
        message = text(16, "", 0xffedf6ef);
        panel.addView(message);
        action = button(R.string.request_release, this::onAction);
        panel.addView(action, new LinearLayout.LayoutParams(-1, -2));
        panel.addView(button(R.string.go_home, goHome), new LinearLayout.LayoutParams(-1, -2));
        cancel = button(R.string.cancel_request, () -> {
            releases.cancel(key);
            update();
        });
        panel.addView(cancel);
    }

    void show() {
        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                -1, -1, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.OPAQUE);
        update();
        windows.addView(view, params);
    }

    void hide() {
        windows.removeViewImmediate(view);
    }

    void update() {
        ReleaseStore.Request pending = releases.pending();
        boolean matching = pending != null && key.equals(pending.key());
        cancel.setVisibility(matching ? View.VISIBLE : View.GONE);
        if (!matching) {
            message.setText(pending == null ? R.string.block_description : R.string.replace_request_description);
            action.setText(pending == null ? R.string.request_release : R.string.replace_and_wait);
            action.setEnabled(true);
            return;
        }
        long now = SystemClock.elapsedRealtime();
        boolean ready = ReleaseWindow.state(now, pending.readyAt()) == ReleaseWindow.State.READY;
        long seconds = Math.max(0, pending.readyAt() - now + 999) / 1000;
        message.setText(ready ? context.getString(R.string.release_ready)
                : context.getString(R.string.release_wait, String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60)));
        action.setText(R.string.confirm_release);
        action.setEnabled(ready);
    }

    private void onAction() {
        ReleaseStore.Request pending = releases.pending();
        if (pending == null || !key.equals(pending.key())) {
            releases.start(key);
            update();
        } else if (releases.confirm(key)) {
            release.run();
        }
    }

    private TextView text(int size, CharSequence value, int color) {
        TextView text = new TextView(context);
        text.setGravity(Gravity.CENTER);
        text.setTextColor(color);
        text.setTextSize(size);
        text.setPadding(0, dp(8), 0, dp(8));
        text.setText(value);
        return text;
    }

    private Button button(int caption, Runnable onClick) {
        Button button = new Button(context);
        button.setAllCaps(false);
        button.setText(caption);
        button.setMinHeight(dp(48));
        button.setOnClickListener(view -> onClick.run());
        return button;
    }

    private int dp(int amount) {
        return Math.round(context.getResources().getDisplayMetrics().density * amount);
    }
}
