package br.foco.usage;

import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Process;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class UsageReader {
    record App(String packageName, String label) {}
    record Entry(App app, long milliseconds) {}
    record Snapshot(LocalDate day, List<App> available, List<Entry> entries) {}

    private final Context context;
    private final Clock clock;

    UsageReader(Context context, Clock clock) {
        this.context = context;
        this.clock = clock;
    }

    boolean hasAccess() {
        return context.getSystemService(AppOpsManager.class).unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.getPackageName())
                == AppOpsManager.MODE_ALLOWED;
    }

    Snapshot today(Set<String> monitored) {
        Instant now = clock.instant();
        LocalDate day = now.atZone(clock.getZone()).toLocalDate();
        List<App> available = launchableApps();
        if (monitored.isEmpty()) return new Snapshot(day, available, new ArrayList<>());
        Map<String, Long> totals = totals(day, now.toEpochMilli(), monitored);
        List<Entry> entries = new ArrayList<>();
        for (App app : available) {
            if (monitored.contains(app.packageName())) {
                entries.add(new Entry(app, totals.getOrDefault(app.packageName(), 0L)));
            }
        }
        entries.sort(Comparator.comparingLong(Entry::milliseconds).reversed()
                .thenComparing(entry -> entry.app().label(), String.CASE_INSENSITIVE_ORDER));
        return new Snapshot(day, available, entries);
    }

    long usedOn(LocalDate day, String pkg) {
        return totals(day, clock.millis(), java.util.Collections.singleton(pkg)).getOrDefault(pkg, 0L);
    }

    private Map<String, Long> totals(LocalDate day, long end, Set<String> monitored) {
        long start = day.atStartOfDay(clock.getZone()).toInstant().toEpochMilli();
        long lookback = day.minusDays(1).atStartOfDay(clock.getZone()).toInstant().toEpochMilli();

        UsageEvents events = context.getSystemService(UsageStatsManager.class).queryEvents(lookback, end);
        if (events == null) throw new IllegalStateException("Usage events unavailable");

        UsageTimeline timeline = new UsageTimeline(start, end, monitored::contains);
        UsageEvents.Event event = new UsageEvents.Event();
        while (events.getNextEvent(event)) {
            UsageTimeline.Event type = type(event.getEventType());
            if (type != null) timeline.accept(type, event.getTimeStamp(), event.getPackageName(), event.getClassName());
        }
        Map<String, Long> measured = timeline.totals();
        OverlayTime covered = new OverlayTime(context);
        measured.replaceAll((pkg, duration) -> Math.max(0, duration - covered.get(day, pkg)));
        return measured;
    }

    private List<App> launchableApps() {
        PackageManager manager = context.getPackageManager();
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        Map<String, App> apps = new LinkedHashMap<>();
        for (ResolveInfo app : manager.queryIntentActivities(launcher, 0)) {
            String pkg = app.activityInfo.packageName;
            if (pkg.equals(context.getPackageName()) || apps.containsKey(pkg)) continue;
            apps.put(pkg, new App(pkg, app.activityInfo.applicationInfo.loadLabel(manager).toString()));
        }
        List<App> sorted = new ArrayList<>(apps.values());
        sorted.sort(Comparator.comparing(App::label, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(App::packageName));
        return sorted;
    }

    private static UsageTimeline.Event type(int event) {
        return switch (event) {
            case UsageEvents.Event.ACTIVITY_RESUMED -> UsageTimeline.Event.RESUME;
            case UsageEvents.Event.ACTIVITY_PAUSED, UsageEvents.Event.ACTIVITY_STOPPED -> UsageTimeline.Event.LEAVE;
            case UsageEvents.Event.SCREEN_INTERACTIVE -> UsageTimeline.Event.SCREEN_ON;
            case UsageEvents.Event.SCREEN_NON_INTERACTIVE -> UsageTimeline.Event.SCREEN_OFF;
            case UsageEvents.Event.KEYGUARD_SHOWN -> UsageTimeline.Event.LOCK;
            case UsageEvents.Event.KEYGUARD_HIDDEN -> UsageTimeline.Event.UNLOCK;
            case UsageEvents.Event.DEVICE_SHUTDOWN, UsageEvents.Event.DEVICE_STARTUP -> UsageTimeline.Event.DEVICE_RESET;
            default -> null;
        };
    }
}
