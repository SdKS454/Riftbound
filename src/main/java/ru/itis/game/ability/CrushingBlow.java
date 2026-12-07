package ru.itis.game.ability;

import java.util.List;

import ru.itis.game.Unit;

public class CrushingBlow {

    private static final long NANOS_PER_MILLISECOND = 1_000_000L;

    private final CircularStrike strike;
    private final double speedMultiplier;
    private final long durationMillis;

    public CrushingBlow(double damage, double radius, double speedMultiplier, long durationMillis) {

        if (!Double.isFinite(speedMultiplier) || speedMultiplier <= 0 || speedMultiplier >= 1) {
            throw new IllegalArgumentException("The slow multiplier must be between 0 and 1");
        }

        if (durationMillis <= 0 || durationMillis > Long.MAX_VALUE / NANOS_PER_MILLISECOND) {
            throw new IllegalArgumentException("The slow duration must be positive and fit in nanoseconds");
        }

        this.strike = new CircularStrike(damage, radius);
        this.speedMultiplier = speedMultiplier;
        this.durationMillis = durationMillis;
    }

    public int use(Unit attacker, List<Unit> targets) {

        List<Unit> hits = strike.hitTargets(attacker, targets);

        for (Unit target : hits) {
            target.applySlow(speedMultiplier, durationMillis);
        }

        return hits.size();
    }
}
