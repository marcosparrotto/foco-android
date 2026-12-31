package br.foco.usage;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

final class UsageTimeline {
    enum Event { RESUME, LEAVE, SCREEN_ON, SCREEN_OFF, LOCK, UNLOCK, DEVICE_RESET }

    private final Map<String, Long> totals = new HashMap<>();
    private final long start;
    private final long end;
    private long cursor;
    private String packageName;
    private String activity;
    private boolean interactive = true;
    private boolean unlocked = true;

    UsageTimeline(long start, long end) {
        this.start = start;
        this.end = end;
        cursor = start;
    }

    void accept(Event event, long timestamp, String pkg, String activityName) {
        if (timestamp > end) return;
        long boundary = Math.max(start, timestamp);
        if (boundary < cursor) return;
        accrue(boundary);

        switch (event) {
            case RESUME -> {
                packageName = pkg;
                activity = activityName;
            }
            case LEAVE -> {
                if (Objects.equals(pkg, packageName) && Objects.equals(activityName, activity)) clearActivity();
            }
            case SCREEN_ON -> interactive = true;
            case SCREEN_OFF -> interactive = false;
            case LOCK -> unlocked = false;
            case UNLOCK -> unlocked = true;
            case DEVICE_RESET -> {
                clearActivity();
                interactive = false;
                unlocked = false;
            }
        }
    }

    Map<String, Long> totals() {
        accrue(end);
        return new HashMap<>(totals);
    }

    private void accrue(long boundary) {
        if (packageName != null && interactive && unlocked && boundary > cursor) {
            totals.merge(packageName, boundary - cursor, Long::sum);
        }
        cursor = boundary;
    }

    private void clearActivity() {
        packageName = null;
        activity = null;
    }
}
