package br.foco.usage;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.Manifest;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class UsageActivity extends Activity {
    private static final int BACKGROUND = 0xfff5f7f2;
    private static final int DARK = 0xff173f37;
    private static final int TEXT = 0xff192e29;
    private static final int MUTED = 0xff4c625a;
    private static final int LIME = 0xffd6f1a5;
    private static final int WHITE = 0xffffffff;

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private LimitStore limits;
    private ReleaseStore releases;
    private UsageReader.Snapshot current;
    private TextView status;
    private Button settings;
    private Button refresh;
    private LinearLayout dashboard;
    private int requestId;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        limits = new LimitStore(this);
        releases = new ReleaseStore(this);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BACKGROUND);
        scroll.setFillViewport(true);
        scroll.setOnApplyWindowInsetsListener((view, insets) -> {
            applyInsets(view, insets);
            return insets;
        });

        LinearLayout content = column();
        content.setPadding(dp(20), dp(16), dp(20), dp(24));
        scroll.addView(content);
        setContentView(scroll);

        LinearLayout brand = new LinearLayout(this);
        brand.setGravity(Gravity.CENTER_VERTICAL);
        ImageView mark = new ImageView(this);
        mark.setImageResource(R.drawable.foco_mark);
        LinearLayout.LayoutParams markSize = new LinearLayout.LayoutParams(dp(38), dp(38));
        markSize.setMarginEnd(dp(10));
        brand.addView(mark, markSize);
        brand.addView(text(23, getString(R.string.brand), TEXT, true),
                new LinearLayout.LayoutParams(0, -2, 1));
        refresh = button(R.string.refresh, false, this::load);
        brand.addView(refresh);
        content.addView(brand);

        status = text(16, "", MUTED, false);
        status.setPadding(0, dp(16), 0, dp(8));
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        content.addView(status);
        settings = button(R.string.open_settings, true, this::openSettings);
        content.addView(settings);
        dashboard = column();
        content.addView(dashboard);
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
        dashboard.removeAllViews();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        requestId++;
        worker.shutdownNow();
        super.onDestroy();
    }

    private void openSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
        } catch (ActivityNotFoundException unavailable) {
            status.setText(R.string.unavailable);
        }
    }

    private void load() {
        int id = ++requestId;
        UsageReader reader = new UsageReader(getApplicationContext(), Clock.systemDefaultZone());
        dashboard.removeAllViews();
        current = null;
        if (!reader.hasAccess()) {
            showPermission();
            return;
        }

        status.setText(R.string.loading);
        status.setVisibility(View.VISIBLE);
        settings.setVisibility(View.GONE);
        refresh.setVisibility(View.GONE);
        Set<String> monitored = limits.monitoredApps();
        worker.execute(() -> {
            try {
                UsageReader.Snapshot snapshot = reader.today(monitored);
                runOnUiThread(() -> {
                    if (id != requestId) return;
                    if (reader.hasAccess()) display(snapshot);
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
                    refresh.setVisibility(View.VISIBLE);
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

    private void display(UsageReader.Snapshot snapshot) {
        status.setVisibility(View.GONE);
        refresh.setVisibility(View.VISIBLE);
        current = snapshot;
        List<UsageReader.Entry> entries = snapshot.entries();
        long total = entries.stream().mapToLong(UsageReader.Entry::milliseconds).sum();

        LinearLayout hero = card(DARK, 22);
        hero.addView(text(18, getString(R.string.title), WHITE, true));
        hero.addView(text(34, duration(total), LIME, true));
        hero.addView(text(14, getString(R.string.screen_time), WHITE, false));
        addSpaced(dashboard, hero, 16);
        showBlockingControls();
        addSpaced(dashboard, button(R.string.select_apps, true,
                () -> chooseMonitoredApps(snapshot.available())), 12);
        if (entries.isEmpty()) {
            addSpaced(dashboard, text(15, getString(R.string.selection_empty), MUTED, false), 8);
            return;
        }

        addSection(R.string.limits_title);
        dashboard.addView(text(15, getString(R.string.limits_preview), MUTED, false));
        addSpaced(dashboard, button(R.string.choose_limit, false, () -> chooseLimitApp(entries)), 10);

        for (UsageReader.Entry entry : entries) {
            DailyLimit limit = limits.get(entry.app().packageName());
            if (limit != null) addLimitCard(entry, limit, snapshot.day());
        }
        addSection(R.string.used_apps);
        for (UsageReader.Entry entry : entries) {
            LinearLayout row = card(WHITE, 14);
            row.addView(appLabel(entry.app(), 17));
            row.addView(text(15, duration(entry.milliseconds()), MUTED, false));
            addSpaced(dashboard, row, 6);
        }
    }

    private void showBlockingControls() {
        boolean overlayAllowed = Settings.canDrawOverlays(this);
        int statusText = !overlayAllowed ? R.string.blocking_needs_overlay
                : LimitService.running ? R.string.blocking_active : R.string.blocking_inactive;
        addSpaced(dashboard, text(15, getString(statusText), MUTED, false), 12);
        if (!overlayAllowed) {
            addSpaced(dashboard, button(R.string.open_overlay_settings, false, this::openOverlaySettings), 6);
        } else if (LimitService.running) {
            addSpaced(dashboard, button(R.string.stop_blocking, false, () -> {
                stopService(new Intent(this, LimitService.class));
                refreshBlockingControls();
            }), 6);
        } else {
            addSpaced(dashboard, button(R.string.start_blocking, false, this::requestBlocking), 6);
        }
    }

    private void openOverlaySettings() {
        try {
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())));
        } catch (ActivityNotFoundException unavailable) {
            new AlertDialog.Builder(this).setMessage(R.string.overlay_unavailable)
                    .setPositiveButton(android.R.string.ok, null).show();
        }
    }

    private void requestBlocking() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED && !getPreferences(MODE_PRIVATE).getBoolean("asked_notifications", false)) {
            getPreferences(MODE_PRIVATE).edit().putBoolean("asked_notifications", true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 41);
            return;
        }
        startBlocking();
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == 41) startBlocking();
    }

    private void startBlocking() {
        if (Settings.canDrawOverlays(this)) {
            startForegroundService(new Intent(this, LimitService.class));
        }
        refreshBlockingControls();
    }

    private void refreshBlockingControls() {
        int id = requestId;
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            if (!isFinishing() && requestId == id) load();
        }, 350);
    }

    private void addLimitCard(UsageReader.Entry entry, DailyLimit limit, LocalDate day) {
        long used = entry.milliseconds();
        long allowance = limit.allowance(day);
        long remaining = limit.remaining(day, used);
        LinearLayout card = card(WHITE, 16);
        card.addView(appLabel(entry.app(), 18));
        card.addView(text(15, getString(R.string.budget_status, duration(used), duration(allowance)), MUTED, false));
        ProgressBar progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        progress.setProgress(remaining == 0 ? 100 : (int) (used * 100 / allowance));
        progress.setProgressTintList(ColorStateList.valueOf(DARK));
        progress.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        card.addView(progress, new LinearLayout.LayoutParams(-1, dp(14)));
        String state = remaining == 0 ? getString(R.string.budget_reached)
                : getString(R.string.budget_remaining, duration(remaining));
        card.addView(text(15, state, remaining == 0 ? 0xff8a3a21 : DARK, true));
        Button edit = button(R.string.edit_limit, false, () -> editLimit(entry.app()));
        addSpaced(card, edit, 6);
        addSpaced(dashboard, card, 8);
    }

    private void chooseMonitoredApps(List<UsageReader.App> apps) {
        Set<String> selected = limits.monitoredApps();
        ListView list = new ListView(this);
        list.setChoiceMode(ListView.CHOICE_MODE_MULTIPLE);
        list.setAdapter(appAdapter(apps, android.R.layout.simple_list_item_multiple_choice));
        for (int i = 0; i < apps.size(); i++) {
            list.setItemChecked(i, selected.contains(apps.get(i).packageName()));
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.select_apps)
                .setView(list)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.save_selection, (dialog, which) -> {
                    Set<String> updated = new TreeSet<>(selected);
                    for (int i = 0; i < apps.size(); i++) {
                        String pkg = apps.get(i).packageName();
                        if (list.isItemChecked(i)) updated.add(pkg);
                        else updated.remove(pkg);
                    }
                    boolean relaxes = selected.stream().anyMatch(pkg -> !updated.contains(pkg) && isBlocking(pkg));
                    applyOrWait(relaxes, "rule:selection:" + String.join(",", updated), () -> {
                        limits.setMonitoredApps(updated);
                        load();
                    });
                })
                .show();
    }

    private void chooseLimitApp(List<UsageReader.Entry> entries) {
        List<UsageReader.App> apps = new ArrayList<>();
        for (UsageReader.Entry entry : entries) apps.add(entry.app());
        apps.sort(Comparator.comparing(UsageReader.App::label, String.CASE_INSENSITIVE_ORDER));
        new AlertDialog.Builder(this)
                .setTitle(R.string.choose_limit)
                .setAdapter(appAdapter(apps, android.R.layout.simple_list_item_1),
                        (dialog, index) -> editLimit(apps.get(index)))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private ArrayAdapter<UsageReader.App> appAdapter(List<UsageReader.App> apps, int layout) {
        return new ArrayAdapter<>(this, layout, apps) {
            @Override
            public View getView(int position, View recycled, ViewGroup parent) {
                TextView row = (TextView) super.getView(position, recycled, parent);
                UsageReader.App app = getItem(position);
                row.setText(app.label());
                setAppIcon(row, app);
                return row;
            }
        };
    }

    private TextView appLabel(UsageReader.App app, int size) {
        TextView label = text(size, app.label(), TEXT, true);
        setAppIcon(label, app);
        return label;
    }

    private void setAppIcon(TextView label, UsageReader.App app) {
        PackageManager manager = getPackageManager();
        Drawable icon;
        try {
            icon = manager.getApplicationIcon(app.packageName());
        } catch (PackageManager.NameNotFoundException missing) {
            icon = manager.getDefaultActivityIcon();
        }
        int size = dp(32);
        icon.setBounds(0, 0, size, size);
        label.setCompoundDrawablePadding(dp(12));
        label.setCompoundDrawablesRelative(icon, null, null, null);
    }

    private void editLimit(UsageReader.App app) {
        DailyLimit previous = limits.get(app.packageName());
        LinearLayout form = column();
        form.setPadding(dp(24), dp(12), dp(24), dp(12));
        EditText weekdays = minuteField(form, R.string.weekdays, previous == null ? 20 : previous.weekdayMinutes());
        EditText weekends = minuteField(form, R.string.weekends, previous == null ? 45 : previous.weekendMinutes());
        TextView title = appLabel(app, 20);
        title.setPadding(dp(24), dp(20), dp(24), dp(8));
        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setCustomTitle(title)
                .setView(form)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.save, null);
        if (previous != null) builder.setNeutralButton(R.string.remove, (dialog, which) -> {
            String pkg = app.packageName();
            applyOrWait(isBlocking(pkg), "rule:remove:" + pkg, () -> {
                limits.remove(pkg);
                load();
            });
        });
        AlertDialog dialog = builder.create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            Integer weekdayMinutes = readMinutes(weekdays);
            Integer weekendMinutes = readMinutes(weekends);
            if (weekdayMinutes == null || weekendMinutes == null) return;
            String pkg = app.packageName();
            DailyLimit updated = new DailyLimit(weekdayMinutes, weekendMinutes);
            LocalDate today = LocalDate.now();
            boolean relaxes = previous != null && updated.allowance(today) > previous.allowance(today)
                    && isBlocking(pkg);
            dialog.dismiss();
            applyOrWait(relaxes, "rule:edit:" + pkg + ":" + weekdayMinutes + ":" + weekendMinutes, () -> {
                limits.save(pkg, updated);
                load();
            });
        }));
        dialog.show();
    }

    private boolean isBlocking(String pkg) {
        DailyLimit limit = limits.get(pkg);
        LocalDate today = LocalDate.now();
        if (!LimitService.running || current == null || !current.day().equals(today)
                || limit == null || !limits.isMonitored(pkg)) return false;
        for (UsageReader.Entry entry : current.entries()) {
            if (entry.app().packageName().equals(pkg)) return entry.milliseconds() >= limit.allowance(today);
        }
        return false;
    }

    private void applyOrWait(boolean relaxes, String key, Runnable change) {
        if (!relaxes) {
            releases.cancel(key);
            change.run();
            return;
        }
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(R.string.rule_wait_title)
                .setMessage(R.string.rule_wait_description)
                .setNegativeButton(android.R.string.cancel, null)
                .setNeutralButton(R.string.cancel_request, (ignored, which) -> releases.cancel(key))
                .setPositiveButton(R.string.request_release, null).create();
        Handler handler = new Handler(Looper.getMainLooper());
        Runnable update = new Runnable() {
            @Override public void run() {
                ReleaseStore.Request request = releases.pending();
                boolean matching = request != null && key.equals(request.key());
                long now = SystemClock.elapsedRealtime();
                boolean ready = matching && ReleaseWindow.state(now, request.readyAt()) == ReleaseWindow.State.READY;
                long seconds = matching ? (Math.max(0, request.readyAt() - now) + 999) / 1000 : 0;
                dialog.setMessage(!matching ? getString(R.string.rule_wait_description)
                        : ready ? getString(R.string.release_ready)
                        : getString(R.string.release_wait, String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60)));
                Button positive = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
                positive.setText(matching ? R.string.confirm_rule
                        : request == null ? R.string.request_release : R.string.replace_request);
                positive.setEnabled(!matching || ready);
                dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setVisibility(matching ? View.VISIBLE : View.GONE);
                handler.postDelayed(this, 250);
            }
        };
        dialog.setOnShowListener(ignored -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
                ReleaseStore.Request request = releases.pending();
                if (request == null || !key.equals(request.key())) releases.start(key);
                else if (releases.confirm(key)) {
                    dialog.dismiss();
                    change.run();
                }
            });
            handler.post(update);
        });
        dialog.setOnDismissListener(ignored -> handler.removeCallbacks(update));
        dialog.show();
    }

    private EditText minuteField(LinearLayout form, int caption, int value) {
        EditText field = new EditText(this);
        field.setId(View.generateViewId());
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_NUMBER);
        field.setText(Integer.toString(value));
        TextView label = text(15, getString(caption), TEXT, false);
        label.setLabelFor(field.getId());
        form.addView(label);
        form.addView(field);
        return field;
    }

    private Integer readMinutes(EditText field) {
        try {
            int value = Integer.parseInt(field.getText().toString().trim());
            if (value >= 0 && value <= DailyLimit.MAX_MINUTES) return value;
        } catch (NumberFormatException ignored) {
            // Show the same validation message for blank and malformed input.
        }
        field.setError(getString(R.string.invalid_limit));
        return null;
    }

    private String duration(long milliseconds) {
        long seconds = milliseconds / 1000;
        return seconds < 3600 ? getString(R.string.short_duration, seconds / 60, seconds % 60)
                : getString(R.string.duration, seconds / 3600, seconds / 60 % 60, seconds % 60);
    }

    private void addSection(int title) {
        TextView heading = text(22, getString(title), TEXT, true);
        heading.setAccessibilityHeading(true);
        addSpaced(dashboard, heading, 20);
    }

    private void addSpaced(LinearLayout parent, View child, int top) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(top);
        parent.addView(child, params);
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private LinearLayout card(int color, int padding) {
        LinearLayout card = column();
        card.setPadding(dp(padding), dp(padding), dp(padding), dp(padding));
        card.setBackground(surface(color, 20));
        return card;
    }

    private GradientDrawable surface(int color, int radius) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(color);
        background.setCornerRadius(dp(radius));
        return background;
    }

    private TextView text(int size, String value, int color, boolean bold) {
        TextView text = new TextView(this);
        text.setTextSize(size);
        text.setTextColor(color);
        text.setText(value);
        text.setPadding(0, dp(3), 0, dp(3));
        if (bold) text.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return text;
    }

    private Button button(int caption, boolean primary, Runnable action) {
        return button(getString(caption), primary, action);
    }

    private Button button(String caption, boolean primary, Runnable action) {
        Button button = new Button(this);
        button.setText(caption);
        button.setAllCaps(false);
        button.setMinHeight(dp(48));
        button.setPadding(dp(12), dp(8), dp(12), dp(8));
        button.setTextColor(primary ? WHITE : DARK);
        int fill = primary ? DARK : 0xffe7efe7;
        int pressed = primary ? 0x33ffffff : 0x29173f37;
        button.setBackground(new android.graphics.drawable.RippleDrawable(
                ColorStateList.valueOf(pressed), surface(fill, 14), null));
        button.setOnClickListener(view -> action.run());
        return button;
    }

    private int dp(int amount) {
        return Math.round(getResources().getDisplayMetrics().density * amount);
    }
}
