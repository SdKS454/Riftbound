package ru.itis.game;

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

    public double getCurrentHp() {
        return health.getCurrentHp();
    }

    public boolean applySlow(double speedMultiplier, long durationMillis) {

        if (!health.isAlive()) {
            return false;
        }

        movement.applySlow(speedMultiplier, durationMillis);
        return true;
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

        PlayerPosition position = getPosition();
        PlayerPosition targetPosition = target.getPosition();

        double rowDifference = targetPosition.getRow() - position.getRow();
        double columnDifference = targetPosition.getColumn() - position.getColumn();
        double distance = Math.sqrt(rowDifference * rowDifference + columnDifference * columnDifference);

        return attack.tryAttack(health, target.health, distance);
    }
}
