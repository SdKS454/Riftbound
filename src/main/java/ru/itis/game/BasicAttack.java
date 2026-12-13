package ru.itis.game;

public class BasicAttack {

    private final double damage;
    private final double range;

    public BasicAttack(double damage, double range) {

        if (!Double.isFinite(damage) || damage < 0) {
            throw new IllegalArgumentException("The damage must be finite and non-negative");
        }

        if (!Double.isFinite(range) || range < 0) {
            throw new IllegalArgumentException("The range must be finite and non-negative");
        }

        this.damage = damage;
        this.range = range;
    }

    public boolean tryAttack(Health attacker, Health target, double distanceToTarget) {

        if (!canAttack(attacker, target, distanceToTarget)) {
            return false;
        }

        target.decreaseBy(damage);
        return true;
    }

    BasicAttack withDamageBonus(double bonus) {
        if (!Double.isFinite(bonus) || bonus <= 0) {
            throw new IllegalArgumentException("The damage bonus must be finite and positive");
        }

        return new BasicAttack(damage + bonus, range);
    }

    BasicAttack withRange(double newRange) {
        return new BasicAttack(damage, newRange);
    }

    boolean canAttack(Health attacker, Health target, double distanceToTarget) {

        if (attacker == null || target == null) {
            throw new IllegalArgumentException("The attacker and target are required");
        }

        if (!Double.isFinite(distanceToTarget) || distanceToTarget < 0) {
            throw new IllegalArgumentException("The distance must be finite and non-negative");
        }

        return attacker.isAlive() && target.isAlive() && distanceToTarget <= range;
    }
}
