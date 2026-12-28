package dev.nordfjell.regen;

/** The region worker writes progress. The global watchdog only reads the timestamp. */
final class CleanupProgress {
    private volatile long lastProgress;
    private int nextMilestone = 33;

    CleanupProgress(long now) {
        lastProgress = now;
    }

    void advance(long now) {
        lastProgress = now;
    }

    boolean stalled(long now) {
        return now - lastProgress >= 30_000_000_000L;
    }

    boolean announce(int percent) {
        if (percent < nextMilestone || percent >= 100) return false;
        nextMilestone = percent < 66 ? 66 : 100;
        return true;
    }
}
