package ru.itis.game;

public final class PlayerProgressState {

    private final long gold;
    private final long experience;

    public PlayerProgressState(long gold, long experience) {
        if (gold < 0 || experience < 0) {
            throw new IllegalArgumentException("Gold and experience must be non-negative");
        }

        this.gold = gold;
        this.experience = experience;
    }

    public long getGold() {
        return gold;
    }

    public long getExperience() {
        return experience;
    }
}
