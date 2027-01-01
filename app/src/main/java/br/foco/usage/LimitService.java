package br.foco.usage;

import android.app.KeyguardManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.WindowManager;

import java.time.Clock;
import java.time.LocalDate;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class LimitService extends Service {
    static final String STOP = "br.foco.usage.STOP_BLOCKING";
    static boolean running;
    private static final String CHANNEL = "daily_limit_blocking";

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final ForegroundApp foreground = new ForegroundApp();
    private LimitStore limits;
    private ReleaseStore releases;
    private OverlayTime overlayTime;
    private BlockOverlay overlay;
    private String coveredPackage;
    private LocalDate coveredDay;
    private long accountedUntil;
    private long cursor;
    private String measuredPackage;
    private long nextMeasurement;
    private long measuredSince;
    private boolean closed;
    private final Runnable tick = this::evaluate;

    private record Check(String pkg, long changedAt, LocalDate day, long used) {}

    @Override public void onCreate() {
        super.onCreate();
        limits = new LimitStore(this);
        releases = new ReleaseStore(this);
        overlayTime = new OverlayTime(this);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null || STOP.equals(intent.getAction()) || !hasPermissions()) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (running) return START_NOT_STICKY;
        Notification notification = notification();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(41, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(41, notification);
        }
        running = true;
        main.post(tick);
        return START_NOT_STICKY;
    }

    private Notification notification() {
        NotificationManager manager = getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(CHANNEL,
                getString(R.string.blocking_notification_channel), NotificationManager.IMPORTANCE_LOW));
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, UsageActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent stop = PendingIntent.getService(this, 1, new Intent(this, LimitService.class).setAction(STOP),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.foco_notification)
                .setContentTitle(getString(R.string.blocking_active))
                .setContentText(getString(R.string.blocking_notification_text))
                .setContentIntent(open)
                .setOngoing(true)
                .addAction(new Notification.Action.Builder(null, getString(R.string.stop_blocking), stop).build())
                .build();
    }

    private boolean hasPermissions() {
        return Settings.canDrawOverlays(this) && new UsageReader(this, Clock.systemDefaultZone()).hasAccess();
    }

    private boolean screenAvailable() {
        return getSystemService(PowerManager.class).isInteractive()
                && !getSystemService(KeyguardManager.class).isKeyguardLocked();
    }

    private void evaluate() {
        if (closed) return;
        if (!hasPermissions()) {
            stopSelf();
            return;
        }
        if (!screenAvailable()) {
            removeOverlay();
            main.postDelayed(tick, 1200);
            return;
        }
        String alreadyCovered = coveredPackage;
        worker.execute(() -> {
            Clock clock = Clock.systemDefaultZone();
            LocalDate day = LocalDate.now(clock);
            long now = clock.millis();
            long used = -1;
            String pkg = null;
            try {
                readForeground(now);
                pkg = foreground.packageName();
                if (pkg != null && !pkg.equals(getPackageName()) && limits.isMonitored(pkg)) {
                    DailyLimit limit = limits.get(pkg);
                    if (limit != null && !releases.released(pkg) && !pkg.equals(alreadyCovered)
                            && (!pkg.equals(measuredPackage) || measuredSince != foreground.changedAt() || now >= nextMeasurement)) {
                        used = limit.allowance(day) == 0 ? 0 : new UsageReader(this, clock).usedOn(day, pkg);
                        measuredPackage = pkg;
                        measuredSince = foreground.changedAt();
                        nextMeasurement = now + 1500;
                    }
                }
            } catch (SecurityException | IllegalStateException unavailable) {
                // Usage events may be temporarily unavailable during system transitions.
            }
            Check result = new Check(pkg, foreground.changedAt(), day, used);
            main.post(() -> apply(result));
        });
    }

    private void readForeground(long now) {
        long end = now - 300;
        if (cursor == 0 || end < cursor || end - cursor > 120_000) {
            cursor = end - 120_000;
            foreground.reset(cursor);
            measuredPackage = null;
        }
        UsageEvents events = getSystemService(UsageStatsManager.class).queryEvents(cursor, end);
        if (events == null) throw new IllegalStateException("Usage events unavailable");
        UsageEvents.Event event = new UsageEvents.Event();
        while (events.getNextEvent(event)) {
            String pkg = event.getPackageName();
            long time = event.getTimeStamp();
            switch (event.getEventType()) {
                case UsageEvents.Event.ACTIVITY_RESUMED:
                    foreground.resume(pkg, event.getClassName(), time);
                    break;
                case UsageEvents.Event.ACTIVITY_PAUSED:
                case UsageEvents.Event.ACTIVITY_STOPPED:
                    foreground.leave(pkg, event.getClassName(), time);
                    break;
                case UsageEvents.Event.DEVICE_SHUTDOWN:
                case UsageEvents.Event.DEVICE_STARTUP:
                    foreground.reset(time);
                    break;
                default:
                    break;
            }
        }
        cursor = end - 2000;
    }

    private void apply(Check result) {
        if (closed) return;
        if (!hasPermissions()) {
            stopSelf();
            return;
        }
        boolean available = screenAvailable();
        String pkg = result.pkg();
        DailyLimit limit = pkg == null || !limits.isMonitored(pkg) ? null : limits.get(pkg);
        LocalDate day = LocalDate.now();
        long now = System.currentTimeMillis();
        if (overlay != null) {
            boolean sameApp = coveredPackage.equals(pkg);
            if (available) accountCoverage(sameApp ? now - 300 : Math.min(now, result.changedAt()));
            if (!available || !sameApp || !day.equals(coveredDay) || limit == null
                    || releases.released(pkg)) {
                if (!day.equals(coveredDay)) releases.cancel("app:" + coveredPackage);
                removeOverlay();
            } else overlay.update();
        }
        if (overlay == null && available && day.equals(result.day()) && limit != null
                && !pkg.equals(getPackageName()) && !releases.released(pkg)
                && result.used() >= limit.allowance(day)) {
            show(pkg, day, now);
        }
        main.postDelayed(tick, 500);
    }

    private void show(String pkg, LocalDate day, long now) {
        BlockOverlay blocker = new BlockOverlay(this, pkg, releases, () -> {
            accountCoverage(System.currentTimeMillis());
            removeOverlay();
        }, this::goHome);
        try {
            blocker.show();
        } catch (SecurityException | WindowManager.BadTokenException unavailable) {
            return;
        }
        overlay = blocker;
        coveredPackage = pkg;
        coveredDay = day;
        accountedUntil = now;
    }

    private void accountCoverage(long end) {
        if (overlay == null || !LocalDate.now().equals(coveredDay) || end <= accountedUntil) return;
        long slice = Math.min(end - accountedUntil, 2500);
        overlayTime.add(coveredDay, coveredPackage, slice);
        accountedUntil = end;
    }

    private void goHome() {
        try {
            startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            // The system Home gesture remains available outside the overlay.
        }
    }

    private void removeOverlay() {
        if (overlay == null) return;
        overlay.hide();
        overlay = null;
        coveredPackage = null;
        coveredDay = null;
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public void onDestroy() {
        closed = true;
        running = false;
        main.removeCallbacks(tick);
        removeOverlay();
        worker.shutdownNow();
        super.onDestroy();
    }
}
