package br.foco.usage;

import android.content.Context;
import android.content.SharedPreferences;

final class LimitStore {
    private final SharedPreferences preferences;

    LimitStore(Context context) {
        preferences = context.getSharedPreferences("daily_limits", Context.MODE_PRIVATE);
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
