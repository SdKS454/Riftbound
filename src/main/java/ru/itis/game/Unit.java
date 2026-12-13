package ru.itis.game;

import java.util.List;
import java.util.Optional;

public class Unit {

    private final PlayerMovement movement;
    private final Health health;
    private BasicAttack basicAttack;
    private long speedBoostUntilNanos;
    private double boostedSpeedMultiplier = 1.0;

    public Unit(PlayerMovement movement, Health health, BasicAttack basicAttack) {

        if (movement == null || health == null || basicAttack == null) {
            throw new IllegalArgumentException("Movement, health and basic attack are required");
        }

        this.movement = movement;
        this.health = health;
        this.basicAttack = basicAttack;
    }

    public PlayerPosition getPosition() {
        return movement.getPosition();
    }

    Optional<PlayerPosition> getDestination() {
        return movement.getDestination();
    }

    void setMovementPath(List<PlayerPosition> path) {
        movement.setPath(path);
    }

    boolean dashTo(PlayerPosition target) {
        if (target == null) {
            throw new IllegalArgumentException("The dash target is required");
        }

        PlayerPosition start = getPosition();
        double distance = Math.abs(target.row() - start.row())
                + Math.abs(target.column() - start.column());
        if (!Double.isFinite(distance)) {
            throw new IllegalArgumentException("The dash distance must be finite");
        }
        if (!isAlive() || distance == 0) {
            return false;
        }

        setMovementPath(List.of(target));
        movement.move(distance);
        return true;
    }

    void advanceMovement(double stepDistance) {

        if (!Double.isFinite(stepDistance) || stepDistance < 0) {
            throw new IllegalArgumentException("The distance must be finite and non-negative");
        }

        if (isAlive()) {
            double speed = hasSpeedBoost(System.nanoTime()) ? boostedSpeedMultiplier : movement.getSpeedMultiplier();
            movement.move(stepDistance * speed);
        }
    }

    void startSpeedBoost(double multiplier, long durationNanos, long nowNanos) {
        boostedSpeedMultiplier = multiplier;
        speedBoostUntilNanos = nowNanos + durationNanos;
    }

    boolean hasSpeedBoost(long nowNanos) {
        return boostedSpeedMultiplier > 1 && speedBoostUntilNanos - nowNanos > 0;
    }

    double regenerateHealth(long nowNanos, long elapsedNanos, double limit) {
        return health.regenerate(nowNanos, elapsedNanos, limit);
    }

    double getMaxHp() {
        return health.getMaxHp();
    }

    public double getCurrentHp() {
        return health.getCurrentHp();
    }

    public boolean isAlive() {
        return health.isAlive();
    }

    void increaseMaxHp(double amount) {
        health.increaseMaxHp(amount);
    }

    void takeDamageFraction(double fraction) {
        health.decreaseBy(health.getMaxHp() * fraction);
    }

    public void respawnAt(PlayerPosition position) {

        if (isAlive()) {
            return;
        }

        resetAtFullHealth(position);
    }

    void resetAtFullHealth(PlayerPosition position) {
        movement.resetAt(position);
        health.restoreToMax();
        boostedSpeedMultiplier = 1.0;
    }

    public boolean applySlow(double speedMultiplier, long durationMillis) {

        if (!health.isAlive()) {
            return false;
        }

        movement.applySlow(speedMultiplier, durationMillis);
        return true;
    }

    void increaseBasicAttackDamage(double bonus) {
        basicAttack = basicAttack.withDamageBonus(bonus);
    }

    boolean canAttack(Unit target) {

        if (target == null) {
            throw new IllegalArgumentException("The target is required");
        }

        return target != this && basicAttack.canAttack(health, target.health, distanceTo(target));
    }

    public boolean tryAttack(Unit target) {
        return tryAttack(target, basicAttack);
    }

    public boolean tryAttack(Unit target, BasicAttack attack) {

        if (target == null) {
            throw new IllegalArgumentException("The target is required");
        }

        if (attack == null) {
            throw new IllegalArgumentException("The attack is required");
        }

        if (target == this) {
            return false;
        }

        return attack.tryAttack(health, target.health, distanceTo(target));
    }

    double distanceTo(Unit target) {

        if (target == null) {
            throw new IllegalArgumentException("The target is required");
        }

        PlayerPosition position = getPosition();
        PlayerPosition targetPosition = target.getPosition();

        double rowDifference = targetPosition.row() - position.row();
        double columnDifference = targetPosition.column() - position.column();
        return Math.sqrt(rowDifference * rowDifference + columnDifference * columnDifference);
    }
}
