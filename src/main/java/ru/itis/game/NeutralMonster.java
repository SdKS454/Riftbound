package ru.itis.game;

import ru.itis.game.ability.CrushingBlow;
import ru.itis.game.ability.IceSeal;

import java.util.List;
import java.util.Optional;

public class NeutralMonster {

    private static final long NANOS_PER_MILLISECOND = 1_000_000L;
    private static final long RESPAWN_DELAY_NANOS = 30_000_000_000L;

    private final Unit unit;
    private final PathFinder pathFinder;
    private final double detectionRange;
    private final double maxDistanceFromCamp;
    private final PlayerPosition campPosition;
    private int destinationRow = -1;
    private int destinationColumn = -1;
    private boolean chasingDestination;
    private boolean returningToCamp;
    private PlayerPosition chaseBoundary;
    private boolean hasAttacked;
    private long lastAttackNanos;
    private PlayerPosition lastAttackTargetPosition;
    private Long deathAtNanos;

    public NeutralMonster(Unit unit, PathFinder pathFinder, double detectionRange) {
        this(unit, pathFinder, detectionRange, Double.MAX_VALUE);
    }

    public NeutralMonster(Unit unit, PathFinder pathFinder, double detectionRange, double maxDistanceFromCamp) {

        if (unit == null || pathFinder == null) {
            throw new IllegalArgumentException("The monster unit and path finder are required");
        }

        if (!Double.isFinite(detectionRange) || detectionRange < 0) {
            throw new IllegalArgumentException("The detection range must be finite and non-negative");
        }

        if (!Double.isFinite(maxDistanceFromCamp) || maxDistanceFromCamp <= 0) {
            throw new IllegalArgumentException("The maximum distance from camp must be finite and positive");
        }

        this.unit = unit;
        this.pathFinder = pathFinder;
        this.detectionRange = detectionRange;
        this.maxDistanceFromCamp = maxDistanceFromCamp;
        PlayerPosition position = unit.getPosition();
        this.campPosition = new PlayerPosition(toCellIndex(position.row()), toCellIndex(position.column()));
    }

    private static boolean isAt(PlayerPosition position, PlayerPosition destination) {
        return position.row() == destination.row() && position.column() == destination.column();
    }

    private static int toCellIndex(double coordinate) {
        long rounded = Math.round(coordinate);
        return rounded >= 0 && rounded <= Integer.MAX_VALUE ? (int) rounded : -1;
    }

    public Optional<Unit> findTarget(List<Unit> candidates) {

        if (candidates == null) {
            throw new IllegalArgumentException("The target candidates are required");
        }

        if (!unit.isAlive() || returningToCamp) {
            return Optional.empty();
        }

        Unit closestTarget = null;
        double closestDistance = Double.POSITIVE_INFINITY;

        for (Unit candidate : candidates) {
            if (candidate == null || candidate == unit || !candidate.isAlive()) {
                continue;
            }

            double distance = unit.distanceTo(candidate);
            if (distance <= detectionRange && distance < closestDistance) {
                closestTarget = candidate;
                closestDistance = distance;
            }
        }

        return Optional.ofNullable(closestTarget);
    }

    public void updateMovement(List<Unit> candidates, double stepDistance) {
        update(candidates, stepDistance, 0);
    }

    public boolean updateMovementAndAttack(List<Unit> candidates, double stepDistance, int attackCooldownMillis) {

        if (attackCooldownMillis <= 0) {
            throw new IllegalArgumentException("The attack cooldown must be positive");
        }

        return update(candidates, stepDistance, attackCooldownMillis * NANOS_PER_MILLISECOND);
    }

    PlayerPosition getPosition() {
        return unit.getPosition();
    }

    double getCurrentHp() {
        return unit.getCurrentHp();
    }

    PlayerPosition getLastAttackTargetPosition() {
        return lastAttackTargetPosition;
    }

    void markKilled(long nowNanos) {
        deathAtNanos = nowNanos;
        clearTargeting();
    }

    void respawnIfReady(long nowNanos) {
        if (deathAtNanos != null && nowNanos - deathAtNanos >= RESPAWN_DELAY_NANOS) {
            unit.respawnAt(campPosition);
            deathAtNanos = null;
        }
    }

    boolean tryReceiveAttack(Unit attacker) {
        if (attacker == null) {
            throw new IllegalArgumentException("The attacker is required");
        }
        return attacker.tryAttack(unit);
    }

    boolean tryReceiveIceSeal(Unit caster, IceSeal iceSeal) {
        if (iceSeal == null) {
            throw new IllegalArgumentException("The ice seal is required");
        }
        return iceSeal.use(caster, unit);
    }

    boolean tryReceiveCrushingBlow(Unit caster, CrushingBlow crushingBlow) {
        if (crushingBlow == null) {
            throw new IllegalArgumentException("The crushing blow is required");
        }
        return crushingBlow.use(caster, List.of(unit)) > 0;
    }

    private boolean update(List<Unit> candidates, double stepDistance, long attackCooldownNanos) {

        if (!Double.isFinite(stepDistance) || stepDistance < 0) {
            throw new IllegalArgumentException("The distance must be finite and non-negative");
        }

        if (candidates == null) {
            throw new IllegalArgumentException("The target candidates are required");
        }

        if (!unit.isAlive()) {
            clearTargeting();
            return false;
        }

        Unit target = selectTarget(candidates).orElse(null);
        if (attackCooldownNanos > 0 && target != null && unit.canAttack(target)) {
            return tryAttackWhenReady(target, attackCooldownNanos);
        }

        PlayerPosition destination = target == null ? campPosition : target.getPosition();
        updateMovementPath(destination, target != null);
        unit.advanceMovement(stepDistance);
        return false;
    }

    private void clearTargeting() {
        destinationRow = -1;
        destinationColumn = -1;
        chasingDestination = false;
        returningToCamp = false;
        chaseBoundary = null;
        hasAttacked = false;
    }

    private Optional<Unit> selectTarget(List<Unit> candidates) {
        PlayerPosition position = unit.getPosition();
        boolean atCamp = isAt(position, campPosition);
        returningToCamp = !atCamp && (returningToCamp || hasReachedChaseLimit(position));

        Optional<Unit> target = findTarget(candidates);
        returningToCamp = !atCamp && target.isEmpty();
        return target;
    }

    private boolean tryAttackWhenReady(Unit target, long attackCooldownNanos) {

        if (hasAttacked && System.nanoTime() - lastAttackNanos < attackCooldownNanos) {
            return false;
        }

        if (!unit.tryAttack(target)) {
            return false;
        }
        lastAttackTargetPosition = target.getPosition();

        lastAttackNanos = System.nanoTime();
        hasAttacked = true;
        return true;
    }

    private boolean hasReachedChaseLimit(PlayerPosition position) {
        return distanceFromCamp(position) >= maxDistanceFromCamp
                || (chaseBoundary != null && isAt(position, chaseBoundary));
    }

    private void updateMovementPath(PlayerPosition destination, boolean chasing) {
        int row = toCellIndex(destination.row());
        int column = toCellIndex(destination.column());

        if (row == destinationRow && column == destinationColumn && chasing == chasingDestination) {
            return;
        }

        PlayerPosition position = unit.getPosition();
        List<PlayerPosition> path = pathFinder.findPath(position, row, column);

        if (isOnFirstSegment(position, path)) {
            path.remove(0);
        }

        chaseBoundary = chasing ? trimChasePath(path, position) : null;
        unit.setMovementPath(path);
        destinationRow = row;
        destinationColumn = column;
        chasingDestination = chasing;
    }

    private PlayerPosition trimChasePath(List<PlayerPosition> path, PlayerPosition position) {
        for (int index = 0; index < path.size(); index++) {
            double distance = distanceFromCamp(path.get(index));
            if (distance >= maxDistanceFromCamp) {
                int firstExcluded = distance == maxDistanceFromCamp ? index + 1 : index;
                path.subList(firstExcluded, path.size()).clear();
                return firstExcluded == 0 ? position : path.get(firstExcluded - 1);
            }
        }

        return null;
    }

    private double distanceFromCamp(PlayerPosition position) {
        return Math.hypot(position.row() - campPosition.row(), position.column() - campPosition.column());
    }

    private boolean isOnFirstSegment(PlayerPosition position, List<PlayerPosition> path) {

        if (path.size() < 2) {
            return false;
        }

        PlayerPosition start = path.get(0);
        PlayerPosition end = path.get(1);
        return position.row() >= Math.min(start.row(), end.row())
                && position.row() <= Math.max(start.row(), end.row())
                && position.column() >= Math.min(start.column(), end.column())
                && position.column() <= Math.max(start.column(), end.column());
    }
}
