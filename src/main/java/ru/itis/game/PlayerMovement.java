package ru.itis.game;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

public class PlayerMovement {

    private PlayerPosition position;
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

    public void setPath(List<PlayerPosition> path) {

        if (path == null) {
            throw new IllegalArgumentException("The path is required");
        }

        remainingPath = new ArrayDeque<>(path);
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
