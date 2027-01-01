package br.foco.usage;

import java.util.Objects;

final class ForegroundApp {
    private String pkg;
    private String activity;
    private long changedAt;

    void resume(String nextPackage, String nextActivity, long timestamp) {
        if (!Objects.equals(pkg, nextPackage)) changedAt = timestamp;
        pkg = nextPackage;
        activity = nextActivity;
    }

    void leave(String oldPackage, String oldActivity, long timestamp) {
        if (Objects.equals(pkg, oldPackage) && Objects.equals(activity, oldActivity)) reset(timestamp);
    }

    void reset(long timestamp) {
        if (pkg != null) changedAt = timestamp;
        pkg = null;
        activity = null;
    }

    String packageName() { return pkg; }
    long changedAt() { return changedAt; }
}
