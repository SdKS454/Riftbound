package ru.itis.game.ability;

import ru.itis.game.GameMap;

public class ShadowStep {

    private final GameMap map;
    private final int maxDistance;

    public ShadowStep(GameMap map, int maxDistance) {

        if (map == null) {
            throw new IllegalArgumentException("The map is required");
        }

        if (maxDistance <= 0) {
            throw new IllegalArgumentException("The maximum distance must be positive");
        }

        this.map = map;
        this.maxDistance = maxDistance;
    }

    public boolean canDash(int startRow, int startColumn, int targetRow, int targetColumn) {

        if (startRow != targetRow && startColumn != targetColumn) {
            return false;
        }

        if (!map.isWalkable(startRow, startColumn) || !map.isWalkable(targetRow, targetColumn)) {
            return false;
        }

        int rowDifference = targetRow - startRow;
        int columnDifference = targetColumn - startColumn;
        int distance = Math.abs(rowDifference) + Math.abs(columnDifference);

        if (distance == 0 || distance > maxDistance) {
            return false;
        }

        int rowStep = rowDifference / distance;
        int columnStep = columnDifference / distance;

        for (int step = 1; step < distance; step++) {

            if (!map.isWalkable(startRow + step * rowStep, startColumn + step * columnStep)) {
                return false;
            }

        }
        return true;
    }
}
