package br.foco.usage;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Locale;

public final class BlockActivity extends Activity {
    static final String PACKAGE = "blocked_package";
    static final String DAY = "blocked_day";
    static final String ALLOWANCE = "blocked_allowance";

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (update()) main.postDelayed(this, 250);
        }
    };
    private ReleaseStore releases;
    private LimitStore limits;
    private String pkg;
    private String key;
    private String day;
    private long allowance;
    private TextView instruction;
    private Button action;
    private Button cancel;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        releases = new ReleaseStore(this);
        limits = new LimitStore(this);
        populate(getIntent());
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        populate(intent);
        update();
    }

    @Override protected void onResume() {
        super.onResume();
        main.removeCallbacks(tick);
        main.post(tick);
    }

    @Override protected void onPause() {
        main.removeCallbacks(tick);
        super.onPause();
    }

    @Override @SuppressWarnings("deprecation") public void onBackPressed() {
        goHome();
    }

    private void populate(Intent intent) {
        pkg = intent.getStringExtra(PACKAGE);
        day = intent.getStringExtra(DAY);
        allowance = intent.getLongExtra(ALLOWANCE, -1);
        key = "app:" + pkg;
        if (pkg == null || allowance < 0 || pkg.equals(getPackageName())) {
            finishAndRemoveTask();
            return;
        }

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(0xff173f37);
        scroll.setOnApplyWindowInsetsListener((view, insets) -> {
            view.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                    insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            return insets;
        });
        getWindow().getDecorView().setSystemUiVisibility(0);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setGravity(Gravity.CENTER);
        panel.setPadding(dp(26), dp(28), dp(26), dp(28));
        scroll.addView(panel);

        ImageView icon = new ImageView(this);
        CharSequence label = pkg;
        try {
            PackageManager manager = getPackageManager();
            icon.setImageDrawable(manager.getApplicationIcon(pkg));
            label = manager.getApplicationLabel(manager.getApplicationInfo(pkg, 0));
        } catch (PackageManager.NameNotFoundException missing) {
            icon.setImageResource(R.drawable.foco_mark);
        }
        panel.addView(icon, new LinearLayout.LayoutParams(dp(56), dp(56)));
        panel.addView(text(21, label, 0xffd6f1a5));
        TextView title = text(30, getString(R.string.budget_reached), 0xffffffff);
        title.setAccessibilityHeading(true);
        panel.addView(title);
        instruction = text(16, "", 0xffedf6ef);
        panel.addView(instruction);

        action = button(R.string.request_release, this::releaseAction);
        panel.addView(action, new LinearLayout.LayoutParams(-1, -2));
        panel.addView(button(R.string.go_home, this::goHome), new LinearLayout.LayoutParams(-1, -2));
        cancel = button(R.string.cancel_request, () -> {
            releases.cancel(key);
            update();
        });
        panel.addView(cancel);
        setContentView(scroll);
    }

    private boolean update() {
        if (isFinishing() || pkg == null || instruction == null) return false;
        LocalDate now = LocalDate.now();
        DailyLimit limit = limits.get(pkg);
        if (!LimitService.connected || !new UsageReader(this, Clock.systemDefaultZone()).hasAccess()
                || !now.toString().equals(day) || !limits.isMonitored(pkg)
                || limit == null || limit.allowance(now) > allowance) {
            goHome();
            return false;
        }
        ReleaseStore.Request request = releases.pending();
        boolean matching = request != null && key.equals(request.key());
        cancel.setVisibility(matching ? android.view.View.VISIBLE : android.view.View.GONE);
        if (!matching) {
            instruction.setText(R.string.block_description);
            action.setText(request == null ? R.string.request_release : R.string.replace_request);
            action.setEnabled(true);
            return true;
        }
        long nowElapsed = SystemClock.elapsedRealtime();
        boolean ready = ReleaseWindow.state(nowElapsed, request.readyAt()) == ReleaseWindow.State.READY;
        long remaining = (Math.max(0, request.readyAt() - nowElapsed) + 999) / 1000;
        instruction.setText(ready ? getString(R.string.release_ready)
                : getString(R.string.release_wait, String.format(Locale.ROOT, "%d:%02d", remaining / 60, remaining % 60)));
        action.setText(R.string.confirm_release);
        action.setEnabled(ready);
        return true;
    }

    private void releaseAction() {
        if (!update()) return;
        ReleaseStore.Request request = releases.pending();
        if (request == null) {
            releases.start(key);
        } else if (!key.equals(request.key())) {
            new AlertDialog.Builder(this).setTitle(R.string.replace_request)
                    .setMessage(R.string.replace_request_description)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(R.string.request_release, (dialog, which) -> {
                        releases.start(key);
                        update();
                    }).show();
        } else {
            Intent launch = getPackageManager().getLaunchIntentForPackage(pkg);
            if (launch != null && releases.confirm(key)) {
                try {
                    startActivity(launch);
                    finishAndRemoveTask();
                } catch (ActivityNotFoundException | SecurityException unavailable) {
                    goHome();
                }
                return;
            }
        }
        update();
    }

    private void goHome() {
        startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        finishAndRemoveTask();
    }

    private TextView text(int size, CharSequence value, int color) {
        TextView text = new TextView(this);
        text.setGravity(Gravity.CENTER);
        text.setTextColor(color);
        text.setTextSize(size);
        text.setPadding(0, dp(8), 0, dp(8));
        text.setText(value);
        return text;
    }

    private Button button(int caption, Runnable action) {
        Button button = new Button(this);
        button.setAllCaps(false);
        button.setMinHeight(dp(48));
        button.setText(caption);
        button.setOnClickListener(view -> action.run());
        return button;
    }

    private int dp(int amount) {
        return Math.round(getResources().getDisplayMetrics().density * amount);
    }
}
