package br.foco.usage;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.provider.Settings;

final class ReleaseStore {
    record Request(String key, long readyAt) {}

    private final SharedPreferences preferences;
    private final int boot;

    ReleaseStore(Context context) {
        preferences = context.getSharedPreferences("release", Context.MODE_PRIVATE);
        boot = Settings.Global.getInt(context.getContentResolver(), Settings.Global.BOOT_COUNT, -1);
        int storedBoot = preferences.getInt("boot", Integer.MIN_VALUE);
        if (storedBoot != boot || boot < 0) preferences.edit().clear().putInt("boot", boot).apply();
    }

    Request pending() {
        String key = preferences.getString("request", null);
        long readyAt = preferences.getLong("ready", 0);
        if (key == null || ReleaseWindow.state(SystemClock.elapsedRealtime(), readyAt) == ReleaseWindow.State.EXPIRED) {
            return null;
        }
        return new Request(key, readyAt);
    }

    void start(String key) {
        preferences.edit().putString("request", key)
                .putLong("ready", SystemClock.elapsedRealtime() + ReleaseWindow.WAIT).apply();
    }

    void cancel(String key) {
        Request request = pending();
        if (request != null && request.key().equals(key)) {
            preferences.edit().remove("request").remove("ready").apply();
        }
    }

    boolean confirm(String key) {
        Request request = pending();
        long now = SystemClock.elapsedRealtime();
        if (request == null || !request.key().equals(key)
                || ReleaseWindow.state(now, request.readyAt()) != ReleaseWindow.State.READY) return false;
        SharedPreferences.Editor edit = preferences.edit().remove("request").remove("ready");
        if (key.startsWith("app:")) edit.putLong(key, now + ReleaseWindow.RELEASE);
        edit.apply();
        return true;
    }

    boolean released(String pkg) {
        return SystemClock.elapsedRealtime() < preferences.getLong("app:" + pkg, 0);
    }
}
