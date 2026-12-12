package ru.itis.game;

import java.util.List;
import java.util.Optional;

public class Unit {

    private final PlayerMovement movement;
    private final Health health;
    private final BasicAttack basicAttack;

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

    void advanceMovement(double stepDistance) {

        if (!Double.isFinite(stepDistance) || stepDistance < 0) {
            throw new IllegalArgumentException("The distance must be finite and non-negative");
        }

        if (isAlive()) {
            movement.move(stepDistance * movement.getSpeedMultiplier());
        }
    }

    public double getCurrentHp() {
        return health.getCurrentHp();
    }

    public boolean isAlive() {
        return health.isAlive();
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
    }

    public boolean applySlow(double speedMultiplier, long durationMillis) {

        if (!health.isAlive()) {
            return false;
        }

        movement.applySlow(speedMultiplier, durationMillis);
        return true;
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

        double rowDifference = targetPosition.getRow() - position.getRow();
        double columnDifference = targetPosition.getColumn() - position.getColumn();
        return Math.sqrt(rowDifference * rowDifference + columnDifference * columnDifference);
    }
}
