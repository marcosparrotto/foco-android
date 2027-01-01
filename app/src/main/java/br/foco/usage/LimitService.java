package br.foco.usage;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.view.accessibility.AccessibilityEvent;

import java.time.Clock;
import java.time.LocalDate;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class LimitService extends AccessibilityService {
    static boolean connected;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Runnable tick = this::evaluate;
    private LimitStore limits;
    private ReleaseStore releases;
    private String foreground;
    private boolean checking;
    private boolean closed;
    private long blockerRequestedAt;

    @Override
    protected void onServiceConnected() {
        limits = new LimitStore(this);
        releases = new ReleaseStore(this);
        connected = true;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (closed || limits == null || event.getPackageName() == null) return;
        String pkg = event.getPackageName().toString();
        if (pkg.equals(foreground)) return;
        foreground = pkg;
        blockerRequestedAt = 0L;
        main.removeCallbacks(tick);
        main.post(tick);
    }

    private void evaluate() {
        String pkg = foreground;
        if (closed || checking || pkg == null || pkg.equals(getPackageName()) || !limits.isMonitored(pkg)) return;
        DailyLimit limit = limits.get(pkg);
        if (limit == null) return;
        if (!getSystemService(PowerManager.class).isInteractive()
                || getSystemService(KeyguardManager.class).isKeyguardLocked()
                || releases.released(pkg)) {
            schedule();
            return;
        }
        Clock clock = Clock.systemDefaultZone();
        UsageReader reader = new UsageReader(this, clock);
        if (!reader.hasAccess()) {
            schedule();
            return;
        }
        LocalDate day = LocalDate.now(clock);
        checking = true;
        worker.execute(() -> {
            long used = -1L;
            try {
                used = limit.allowance(day) == 0 ? 0 : reader.usedOn(day, pkg);
            } catch (SecurityException | IllegalStateException unavailable) {
                // Recheck on the next tick if usage records become available.
            }
            long measured = used;
            main.post(() -> finishCheck(pkg, day, limit, measured));
        });
    }

    private void finishCheck(String pkg, LocalDate day, DailyLimit limit, long used) {
        checking = false;
        if (closed) return;
        if (pkg.equals(foreground) && day.equals(LocalDate.now())
                && limits.isMonitored(pkg) && limit.equals(limits.get(pkg))
                && !releases.released(pkg) && used >= limit.allowance(day)
                && new UsageReader(this, Clock.systemDefaultZone()).hasAccess()
                && getSystemService(PowerManager.class).isInteractive()
                && !getSystemService(KeyguardManager.class).isKeyguardLocked()) {
            long now = android.os.SystemClock.elapsedRealtime();
            if (blockerRequestedAt == 0 || now - blockerRequestedAt >= 3500) {
                blockerRequestedAt = now;
                Intent blocker = new Intent(this, BlockActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        .putExtra(BlockActivity.PACKAGE, pkg)
                        .putExtra(BlockActivity.DAY, day.toString())
                        .putExtra(BlockActivity.ALLOWANCE, limit.allowance(day));
                try {
                    startActivity(blocker);
                } catch (ActivityNotFoundException | SecurityException unavailable) {
                    // The platform may restrict activity launches on this device.
                }
            }
        }
        schedule();
    }

    private void schedule() {
        main.removeCallbacks(tick);
        main.postDelayed(tick, 1500);
    }

    @Override
    public void onInterrupt() {
        foreground = null;
        main.removeCallbacks(tick);
    }

    @Override
    public void onDestroy() {
        connected = false;
        closed = true;
        main.removeCallbacks(tick);
        worker.shutdownNow();
        super.onDestroy();
    }
}
