package ru.itis.game;

public class HeroProgress {

    private static final int MAX_LEVEL = 10;

    private final int experiencePerLevel;
    private long experience;

    public HeroProgress(int experiencePerLevel) {

        if (experiencePerLevel <= 0) {
            throw new IllegalArgumentException("The experience per level must be positive");
        }

        this.experiencePerLevel = experiencePerLevel;
    }

    public long getExperience() {
        return experience;
    }

    public int getLevel() {
        long completedLevels = experience / experiencePerLevel;
        return 1 + (int) Math.min(completedLevels, MAX_LEVEL - 1);
    }

    public void addExperience(int amount) {

        if (amount < 0) {
            throw new IllegalArgumentException("The experience gain must be non-negative");
        }

        if (amount > Long.MAX_VALUE - experience) {
            throw new IllegalArgumentException("The total experience would exceed the supported range");
        }

        experience += amount;
    }
}
