package br.foco.usage;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.HashSet;
import java.util.Set;

final class LimitStore {
    private final SharedPreferences preferences;

    LimitStore(Context context) {
        preferences = context.getSharedPreferences("daily_limits", Context.MODE_PRIVATE);
    }

    Set<String> monitoredApps() {
        Set<String> saved = preferences.getStringSet("monitored_apps", null);
        if (saved != null) return new HashSet<>(saved);
        Set<String> previousLimits = new HashSet<>();
        for (String key : preferences.getAll().keySet()) {
            if (key.endsWith(".weekday")) previousLimits.add(key.substring(0, key.length() - ".weekday".length()));
        }
        setMonitoredApps(previousLimits);
        return previousLimits;
    }

    boolean isMonitored(String pkg) {
        Set<String> saved = preferences.getStringSet("monitored_apps", null);
        return saved == null ? get(pkg) != null : saved.contains(pkg);
    }

    void setMonitoredApps(Set<String> apps) {
        preferences.edit().putStringSet("monitored_apps", new HashSet<>(apps)).apply();
    }

    DailyLimit get(String pkg) {
        if (!preferences.contains(pkg + ".weekday")) return null;
        return new DailyLimit(preferences.getInt(pkg + ".weekday", 0),
                preferences.getInt(pkg + ".weekend", 0));
    }

    void save(String pkg, DailyLimit limit) {
        preferences.edit()
                .putInt(pkg + ".weekday", limit.weekdayMinutes())
                .putInt(pkg + ".weekend", limit.weekendMinutes())
                .apply();
    }

    void remove(String pkg) {
        preferences.edit().remove(pkg + ".weekday").remove(pkg + ".weekend").apply();
    }
}
