package ru.itis.game;

public record PlayerPosition(double row, double column) {

    public PlayerPosition {

        if (!Double.isFinite(row) || !Double.isFinite(column)) {
            throw new IllegalArgumentException("Position coordinates must be finite");
        }

    }
}
