package ru.itis.game;

public class GameMap {

    private final boolean[][] walkableCells;

    public GameMap(boolean[][] walkableCells) {

        if (walkableCells == null || walkableCells.length == 0
                || walkableCells[0] == null || walkableCells[0].length == 0) {
            throw new IllegalArgumentException("The map must contain at least one cell");
        }

        int columnCount = walkableCells[0].length;

        this.walkableCells = new boolean[walkableCells.length][columnCount];

        for (int row = 0; row < walkableCells.length; row++) {

            if (walkableCells[row] == null || walkableCells[row].length != columnCount) {
                throw new IllegalArgumentException("All map rows must have the same length");
            }

            for (int column = 0; column < columnCount; column++) {
                this.walkableCells[row][column] = walkableCells[row][column];
            }
        }
    }

    public int getRowCount() {
        return walkableCells.length;
    }

    public int getColumnCount() {
        return walkableCells[0].length;
    }

    public boolean isWalkable(int row, int column) {
        return row >= 0 && row < getRowCount()
                && column >= 0 && column < getColumnCount()
                && walkableCells[row][column];
    }
}
