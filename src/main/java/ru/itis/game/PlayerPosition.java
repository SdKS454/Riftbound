package ru.itis.game;

public class PlayerPosition {

    private final double row;

    private final double column;

    public PlayerPosition(double row, double column) {

        if (!Double.isFinite(row) || !Double.isFinite(column)) {
            throw new IllegalArgumentException("Position coordinates must be finite");
        }

        this.row = row;

        this.column = column;
    }

    public double getRow() {
        return row;
    }

    public double getColumn() {
        return column;
    }
}
