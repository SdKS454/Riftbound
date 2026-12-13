package ru.itis.game;

public record NeutralMonsterState(PlayerPosition position, double currentHp) {

    public NeutralMonsterState(PlayerPosition position, double currentHp) {
        if (position == null) {
            throw new IllegalArgumentException("Monster position is required");
        }
        if (!Double.isFinite(currentHp) || currentHp < 0) {
            throw new IllegalArgumentException("Monster health must be finite and non-negative");
        }

        double row = position.row();
        double column = position.column();
        if (row < 0 || column < 0) {
            throw new IllegalArgumentException("Monster position must be non-negative");
        }

        this.position = new PlayerPosition(row, column);
        this.currentHp = currentHp;
    }
}
