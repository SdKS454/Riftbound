package ru.itis.game;

import java.util.Optional;

public final class AttackEvent {

    private final int number;
    private final UnitType attacker;
    private final PlayerPosition origin;
    private final PlayerPosition target;

    public AttackEvent(int number, UnitType attacker, PlayerPosition origin, PlayerPosition target) {
        if (number <= 0) {
            throw new IllegalArgumentException("Attack event number must be positive");
        }
        this.number = number;
        this.attacker = attacker;
        this.origin = copyPosition(origin);
        this.target = copyPosition(target);
    }

    public int getNumber() {
        return number;
    }

    public Optional<UnitType> getAttacker() {
        return Optional.ofNullable(attacker);
    }

    public PlayerPosition getOrigin() {
        return origin;
    }

    public PlayerPosition getTarget() {
        return target;
    }

    private PlayerPosition copyPosition(PlayerPosition position) {
        if (position == null || position.row() < 0 || position.column() < 0) {
            throw new IllegalArgumentException("Attack positions must have non-negative coordinates");
        }
        return new PlayerPosition(position.row(), position.column());
    }
}
