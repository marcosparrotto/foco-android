package br.foco.usage;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;

import static br.foco.usage.UsageTimeline.Event.*;

public final class UsageTimelineCheck {
    public static void main(String[] args) {
        crossesLocalMidnight();
        ignoresScreenOffAndLock();
        ignoresLateStopFromAnotherActivity();
        excludesShutdownGap();
        ignoresUnmonitoredApps();
        selectsAllowanceByDay();
        clampsRemainingAtZero();
        rejectsInvalidLimits();
        releaseConfirmationBoundaries();
        foregroundTransitions();
        System.out.println("Ten usage, daily limit, and release checks passed.");
    }

    private static void crossesLocalMidnight() {
        Clock clock = Clock.fixed(Instant.parse("2026-07-01T03:05:00Z"), ZoneId.of("America/Sao_Paulo"));
        long midnight = clock.instant().atZone(clock.getZone()).toLocalDate()
                .atStartOfDay(clock.getZone()).toInstant().toEpochMilli();
        UsageTimeline usage = new UsageTimeline(midnight, clock.millis(), pkg -> true);
        usage.accept(RESUME, midnight - 60_000, "example.video", "Player");
        usage.accept(LEAVE, midnight + 120_000, "example.video", "Player");
        expect(Map.of("example.video", 120_000L), usage);
    }

    private static void ignoresScreenOffAndLock() {
        UsageTimeline usage = new UsageTimeline(0, 100, pkg -> true);
        usage.accept(RESUME, 0, "example.video", "Player");
        usage.accept(SCREEN_OFF, 20, null, null);
        usage.accept(LOCK, 22, null, null);
        usage.accept(SCREEN_ON, 50, null, null);
        usage.accept(UNLOCK, 70, null, null);
        expect(Map.of("example.video", 50L), usage);
    }

    private static void ignoresLateStopFromAnotherActivity() {
        UsageTimeline usage = new UsageTimeline(0, 100, pkg -> true);
        usage.accept(RESUME, 10, "example.video", "Player");
        usage.accept(RESUME, 30, "example.video", "Settings");
        usage.accept(LEAVE, 35, "example.video", "Player");
        usage.accept(RESUME, 80, "example.notes", "Editor");
        expect(Map.of("example.video", 70L, "example.notes", 20L), usage);
    }

    private static void excludesShutdownGap() {
        UsageTimeline usage = new UsageTimeline(0, 100, pkg -> true);
        usage.accept(RESUME, 0, "example.notes", "Editor");
        usage.accept(DEVICE_RESET, 10, null, null);
        usage.accept(SCREEN_ON, 80, null, null);
        usage.accept(UNLOCK, 85, null, null);
        usage.accept(RESUME, 90, "example.video", "Player");
        expect(Map.of("example.notes", 10L, "example.video", 10L), usage);
    }

    private static void ignoresUnmonitoredApps() {
        UsageTimeline usage = new UsageTimeline(0, 100, "example.video"::equals);
        usage.accept(RESUME, 10, "example.video", "Player");
        usage.accept(RESUME, 40, "example.notes", "Editor");
        usage.accept(RESUME, 80, "example.video", "Player");
        expect(Map.of("example.video", 50L), usage);
    }

    private static void selectsAllowanceByDay() {
        DailyLimit limit = new DailyLimit(20, 45);
        LocalDate friday = LocalDate.of(2026, 7, 3);
        if (limit.allowance(friday) != 20 * 60_000L
                || limit.allowance(friday.plusDays(1)) != 45 * 60_000L
                || limit.allowance(friday.plusDays(2)) != 45 * 60_000L
                || limit.allowance(friday.plusDays(3)) != 20 * 60_000L) {
            throw new AssertionError("Incorrect weekday or weekend allowance");
        }
    }

    private static void clampsRemainingAtZero() {
        LocalDate day = LocalDate.of(2026, 7, 3);
        DailyLimit limit = new DailyLimit(1, 2);
        if (limit.remaining(day, 25_000) != 35_000 || limit.remaining(day, 65_000) != 0
                || new DailyLimit(0, 0).remaining(day, 0) != 0) {
            throw new AssertionError("Incorrect remaining time");
        }
    }

    private static void rejectsInvalidLimits() {
        try {
            new DailyLimit(-1, 60);
            throw new AssertionError("Negative weekday limit was accepted");
        } catch (IllegalArgumentException expected) {
            // The invalid value must be rejected.
        }
        try {
            new DailyLimit(60, 1441);
            throw new AssertionError("Weekend limit above 24 hours was accepted");
        } catch (IllegalArgumentException expected) {
            // The invalid value must be rejected.
        }
    }

    private static void releaseConfirmationBoundaries() {
        long start = 1_000;
        long ready = start + ReleaseWindow.WAIT;
        long expires = ready + ReleaseWindow.CONFIRM;
        if (ReleaseWindow.WAIT != 300_000L || ReleaseWindow.CONFIRM != 300_000L
                || ReleaseWindow.RELEASE != 600_000L
                || ReleaseWindow.state(ready - 1, ready) != ReleaseWindow.State.WAITING
                || ReleaseWindow.state(ready, ready) != ReleaseWindow.State.READY
                || ReleaseWindow.state(expires - 1, ready) != ReleaseWindow.State.READY
                || ReleaseWindow.state(expires, ready) != ReleaseWindow.State.EXPIRED) {
            throw new AssertionError("Incorrect release timing boundaries");
        }
    }

    private static void foregroundTransitions() {
        ForegroundApp foreground = new ForegroundApp();
        foreground.resume("example.video", "Player", 10);
        foreground.resume("example.notes", "Editor", 20);
        foreground.leave("example.video", "Player", 30);
        if (!"example.notes".equals(foreground.packageName()) || foreground.changedAt() != 20) {
            throw new AssertionError("A late stop cleared the wrong app");
        }
        foreground.leave("example.notes", "Editor", 40);
        if (foreground.packageName() != null || foreground.changedAt() != 40) {
            throw new AssertionError("Leaving the current app should clear it");
        }
    }

    private static void expect(Map<String, Long> expected, UsageTimeline timeline) {
        Map<String, Long> actual = timeline.totals();
        if (!expected.equals(actual)) throw new AssertionError("Expected " + expected + ", got " + actual);
    }
}
