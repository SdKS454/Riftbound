package ru.itis.game;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Optional;

public class PlayerMovement {

    private static final long NANOS_PER_MILLISECOND = 1_000_000L;

    private PlayerPosition position;
    private double slowMultiplier = 1.0;
    private long slowStartedAtNanos;
    private long slowDurationNanos;
    private Deque<PlayerPosition> remainingPath = new ArrayDeque<>();

    public PlayerMovement(PlayerPosition position) {

        if (position == null) {
            throw new IllegalArgumentException("The starting position is required");
        }

        this.position = position;
    }

    public PlayerPosition getPosition() {
        return position;
    }

    Optional<PlayerPosition> getDestination() {
        return Optional.ofNullable(remainingPath.peekLast());
    }

    public void applySlow(double speedMultiplier, long durationMillis) {

        if (!Double.isFinite(speedMultiplier) || speedMultiplier <= 0 || speedMultiplier >= 1) {
            throw new IllegalArgumentException("The slow multiplier must be between 0 and 1");
        }

        if (durationMillis <= 0 || durationMillis > Long.MAX_VALUE / NANOS_PER_MILLISECOND) {
            throw new IllegalArgumentException("The slow duration must be positive and fit in nanoseconds");
        }

        slowMultiplier = speedMultiplier;
        slowStartedAtNanos = System.nanoTime();
        slowDurationNanos = durationMillis * NANOS_PER_MILLISECOND;
    }

    public double getSpeedMultiplier() {
        if (slowDurationNanos == 0) {
            return 1.0;
        }

        long elapsedNanos = System.nanoTime() - slowStartedAtNanos;
        return elapsedNanos < slowDurationNanos ? slowMultiplier : 1.0;
    }

    public void setPath(List<PlayerPosition> path) {

        if (path == null) {
            throw new IllegalArgumentException("The path is required");
        }

        remainingPath = new ArrayDeque<>(path);
    }

    //package-private модификатор как в Health
    void resetAt(PlayerPosition position) {

        if (position == null) {
            throw new IllegalArgumentException("The starting position is required");
        }

        this.position = position;
        remainingPath.clear();
        slowDurationNanos = 0;
    }

    public void move(double distance) {

        if (!Double.isFinite(distance) || distance < 0) {
            throw new IllegalArgumentException("The distance must be finite and non-negative");
        }

        while (distance > 0 && !remainingPath.isEmpty()) {

            PlayerPosition target = remainingPath.getFirst();
            double rowDifference = target.getRow() - position.getRow();
            double columnDifference = target.getColumn() - position.getColumn();
            double distanceToTarget = Math.abs(rowDifference) + Math.abs(columnDifference);

            if (distance >= distanceToTarget) {

                position = remainingPath.removeFirst();
                distance -= distanceToTarget;

            } else {
                // тут просто проходим сколько можем до пути не до конца
                // доля оставшегося пути
                double fraction = distance / distanceToTarget;
                double row = position.getRow() + rowDifference * fraction;
                double column = position.getColumn() + columnDifference * fraction;
                position = new PlayerPosition(row, column);
                return;
            }
        }
    }
}
