package br.foco.usage;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.time.Clock;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class UsageActivity extends Activity {
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private TextView status;
    private Button settings;
    private Button refresh;
    private LinearLayout rows;
    private int requestId;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.rgb(244, 247, 244));
        scroll.setOnApplyWindowInsetsListener((view, insets) -> {
            applyInsets(view, insets);
            return insets;
        });
        LinearLayout content = column();
        content.setPadding(dp(20), dp(20), dp(20), dp(20));
        scroll.addView(content);
        setContentView(scroll);

        TextView title = text(30, getString(R.string.title));
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        content.addView(title);
        content.addView(text(15, getString(R.string.description)));

        status = text(16, "");
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        content.addView(status);

        settings = button(R.string.open_settings, () -> {
            try {
                startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
            } catch (ActivityNotFoundException unavailable) {
                status.setText(R.string.unavailable);
            }
        });
        content.addView(settings);

        refresh = button(R.string.refresh, this::load);
        content.addView(refresh);
        rows = column();
        content.addView(rows);
    }

    @SuppressWarnings("deprecation")
    private void applyInsets(View view, WindowInsets insets) {
        view.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
    }

    @Override
    protected void onResume() {
        super.onResume();
        load();
    }

    @Override
    protected void onPause() {
        requestId++;
        rows.removeAllViews();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        requestId++;
        worker.shutdownNow();
        super.onDestroy();
    }

    private void load() {
        int id = ++requestId;
        UsageReader reader = new UsageReader(getApplicationContext(), Clock.systemDefaultZone());
        rows.removeAllViews();
        if (!reader.hasAccess()) {
            showPermission();
            return;
        }

        status.setText(R.string.loading);
        status.setVisibility(View.VISIBLE);
        settings.setVisibility(View.GONE);
        refresh.setVisibility(View.VISIBLE);
        refresh.setEnabled(false);
        worker.execute(() -> {
            try {
                List<UsageReader.Entry> entries = reader.today();
                runOnUiThread(() -> {
                    if (id != requestId) return;
                    if (reader.hasAccess()) display(entries);
                    else showPermission();
                });
            } catch (SecurityException | IllegalStateException unavailable) {
                runOnUiThread(() -> {
                    if (id != requestId) return;
                    if (!reader.hasAccess()) {
                        showPermission();
                        return;
                    }
                    status.setText(R.string.unavailable);
                    refresh.setEnabled(true);
                });
            }
        });
    }

    private void showPermission() {
        status.setVisibility(View.VISIBLE);
        status.setText(R.string.usage_permission);
        settings.setVisibility(View.VISIBLE);
        refresh.setVisibility(View.GONE);
    }

    private void display(List<UsageReader.Entry> entries) {
        refresh.setEnabled(true);
        status.setText(R.string.empty);
        status.setVisibility(entries.isEmpty() ? View.VISIBLE : View.GONE);
        for (UsageReader.Entry entry : entries) {
            long seconds = entry.milliseconds() / 1000;
            String duration = getString(R.string.duration, seconds / 3600, seconds / 60 % 60, seconds % 60);
            TextView label = text(17, entry.label());
            label.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            rows.addView(label);
            rows.addView(text(15, duration));
        }
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private TextView text(int size, String value) {
        TextView text = new TextView(this);
        text.setTextSize(size);
        text.setTextColor(Color.rgb(22, 49, 39));
        text.setText(value);
        text.setPadding(0, dp(6), 0, dp(6));
        return text;
    }

    private Button button(int caption, Runnable action) {
        Button button = new Button(this);
        button.setText(caption);
        button.setAllCaps(false);
        button.setOnClickListener(view -> action.run());
        return button;
    }

    private int dp(int amount) {
        return Math.round(getResources().getDisplayMetrics().density * amount);
    }
}
