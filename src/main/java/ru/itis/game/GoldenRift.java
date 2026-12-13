package ru.itis.game;

final class GoldenRift {

    private static final long CAPTURE_DURATION_NANOS = 10_000_000_000L;

    private long captureProgressNanos;

    void advance(long elapsedNanos, boolean heroesPresent, boolean morgatPresent, boolean monsterPresent) {
        if (elapsedNanos < 0) {
            throw new IllegalArgumentException("The elapsed time must be non-negative");
        }
        if (isCaptured() || monsterPresent || (heroesPresent && morgatPresent)) {
            return;
        }
        if (!heroesPresent && !morgatPresent) {
            decayProgress(elapsedNanos);
            return;
        }

        long step = Math.min(elapsedNanos, 2 * CAPTURE_DURATION_NANOS);
        if (morgatPresent) {
            step = -step;
        }
        long progress = captureProgressNanos + step;
        captureProgressNanos = Math.max(-CAPTURE_DURATION_NANOS, Math.min(CAPTURE_DURATION_NANOS, progress));
    }

    boolean isCaptured() {
        return Math.abs(captureProgressNanos) == CAPTURE_DURATION_NANOS;
    }

    int getCaptureProgressPercent() {
        return (int) (captureProgressNanos * 100 / CAPTURE_DURATION_NANOS);
    }

    private void decayProgress(long elapsedNanos) {
        if (captureProgressNanos > 0) {
            captureProgressNanos = Math.max(0, captureProgressNanos - elapsedNanos);
        } else {
            captureProgressNanos = Math.min(0, captureProgressNanos + elapsedNanos);
        }
    }
}
