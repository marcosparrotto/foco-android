package br.foco.usage;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Map;

import static br.foco.usage.UsageTimeline.Event.*;

public final class UsageTimelineCheck {
    public static void main(String[] args) {
        crossesLocalMidnight();
        ignoresScreenOffAndLock();
        ignoresLateStopFromAnotherActivity();
        excludesShutdownGap();
        System.out.println("Four usage timeline checks passed.");
    }

    private static void crossesLocalMidnight() {
        Clock clock = Clock.fixed(Instant.parse("2026-07-01T03:05:00Z"), ZoneId.of("America/Sao_Paulo"));
        long midnight = clock.instant().atZone(clock.getZone()).toLocalDate()
                .atStartOfDay(clock.getZone()).toInstant().toEpochMilli();
        UsageTimeline usage = new UsageTimeline(midnight, clock.millis());
        usage.accept(RESUME, midnight - 60_000, "example.video", "Player");
        usage.accept(LEAVE, midnight + 120_000, "example.video", "Player");
        expect(Map.of("example.video", 120_000L), usage);
    }

    private static void ignoresScreenOffAndLock() {
        UsageTimeline usage = new UsageTimeline(0, 100);
        usage.accept(RESUME, 0, "example.video", "Player");
        usage.accept(SCREEN_OFF, 20, null, null);
        usage.accept(LOCK, 22, null, null);
        usage.accept(SCREEN_ON, 50, null, null);
        usage.accept(UNLOCK, 70, null, null);
        expect(Map.of("example.video", 50L), usage);
    }

    private static void ignoresLateStopFromAnotherActivity() {
        UsageTimeline usage = new UsageTimeline(0, 100);
        usage.accept(RESUME, 10, "example.video", "Player");
        usage.accept(RESUME, 30, "example.video", "Settings");
        usage.accept(LEAVE, 35, "example.video", "Player");
        usage.accept(RESUME, 80, "example.notes", "Editor");
        expect(Map.of("example.video", 70L, "example.notes", 20L), usage);
    }

    private static void excludesShutdownGap() {
        UsageTimeline usage = new UsageTimeline(0, 100);
        usage.accept(RESUME, 0, "example.notes", "Editor");
        usage.accept(DEVICE_RESET, 10, null, null);
        usage.accept(SCREEN_ON, 80, null, null);
        usage.accept(UNLOCK, 85, null, null);
        usage.accept(RESUME, 90, "example.video", "Player");
        expect(Map.of("example.notes", 10L, "example.video", 10L), usage);
    }

    private static void expect(Map<String, Long> expected, UsageTimeline timeline) {
        Map<String, Long> actual = timeline.totals();
        if (!expected.equals(actual)) throw new AssertionError("Expected " + expected + ", got " + actual);
    }
}
