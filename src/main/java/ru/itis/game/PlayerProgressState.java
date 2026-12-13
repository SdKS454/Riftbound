package ru.itis.game;

public record PlayerProgressState(long gold, long experience) {

    public PlayerProgressState {
        if (gold < 0 || experience < 0) {
            throw new IllegalArgumentException("Gold and experience must be non-negative");
        }

    }
}
