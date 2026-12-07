package ru.itis.game.ability;

import ru.itis.game.BasicAttack;
import ru.itis.game.Unit;

public class IceSeal {

    private static final long NANOS_PER_MILLISECOND = 1_000_000L;

    private final BasicAttack rangeCheck;
    private final double speedMultiplier;
    private final long durationMillis;

    public IceSeal(double range, double speedMultiplier, long durationMillis) {

        if (!Double.isFinite(speedMultiplier) || speedMultiplier <= 0 || speedMultiplier >= 1) {
            throw new IllegalArgumentException("The slow multiplier must be between 0 and 1");
        }

        if (durationMillis <= 0 || durationMillis > Long.MAX_VALUE / NANOS_PER_MILLISECOND) {
            throw new IllegalArgumentException("The slow duration must be positive and fit in nanoseconds");
        }

        this.rangeCheck = new BasicAttack(0, range);
        this.speedMultiplier = speedMultiplier;
        this.durationMillis = durationMillis;
    }

    public boolean use(Unit caster, Unit target) {

        if (caster == null || target == null) {
            throw new IllegalArgumentException("The caster and target are required");
        }

        if (!caster.tryAttack(target, rangeCheck)) {
            return false;
        }

        return target.applySlow(speedMultiplier, durationMillis);
    }
}
