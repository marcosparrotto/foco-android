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
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class UsageReader {
    record Entry(String label, long milliseconds) {}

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

    List<Entry> today() {
        Instant now = clock.instant();
        LocalDate day = now.atZone(clock.getZone()).toLocalDate();
        long start = day.atStartOfDay(clock.getZone()).toInstant().toEpochMilli();
        long lookback = day.minusDays(1).atStartOfDay(clock.getZone()).toInstant().toEpochMilli();
        long end = now.toEpochMilli();

        UsageEvents events = context.getSystemService(UsageStatsManager.class).queryEvents(lookback, end);
        if (events == null) throw new IllegalStateException("Usage events unavailable");

        UsageTimeline timeline = new UsageTimeline(start, end);
        UsageEvents.Event event = new UsageEvents.Event();
        while (events.getNextEvent(event)) {
            UsageTimeline.Event type = type(event.getEventType());
            if (type != null) timeline.accept(type, event.getTimeStamp(), event.getPackageName(), event.getClassName());
        }
        return launchableApps(timeline.totals());
    }

    private List<Entry> launchableApps(Map<String, Long> totals) {
        PackageManager manager = context.getPackageManager();
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        Set<String> seen = new HashSet<>();
        List<Entry> entries = new ArrayList<>();
        for (ResolveInfo app : manager.queryIntentActivities(launcher, 0)) {
            String pkg = app.activityInfo.packageName;
            Long duration = totals.get(pkg);
            if (duration != null && seen.add(pkg)) {
                String label = app.activityInfo.applicationInfo.loadLabel(manager).toString();
                entries.add(new Entry(label, duration));
            }
        }
        entries.sort(Comparator.comparingLong(Entry::milliseconds).reversed()
                .thenComparing(Entry::label, String.CASE_INSENSITIVE_ORDER));
        return entries;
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
