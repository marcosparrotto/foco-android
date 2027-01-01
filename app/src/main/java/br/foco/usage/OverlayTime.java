package br.foco.usage;

import android.content.Context;
import android.content.SharedPreferences;

import java.time.LocalDate;

final class OverlayTime {
    private final SharedPreferences preferences;

    OverlayTime(Context context) {
        preferences = context.getSharedPreferences("overlay_time", Context.MODE_PRIVATE);
    }

    long get(LocalDate day, String pkg) {
        return day.toString().equals(preferences.getString("day", null)) ? preferences.getLong(pkg, 0) : 0;
    }

    void add(LocalDate day, String pkg, long milliseconds) {
        if (milliseconds <= 0) return;
        SharedPreferences.Editor edit = preferences.edit();
        if (!day.toString().equals(preferences.getString("day", null))) {
            edit.clear().putString("day", day.toString());
        }
        edit.putLong(pkg, get(day, pkg) + milliseconds).apply();
    }
}
