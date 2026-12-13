package ru.itis.game;

public class PlayerGold {

    private static final int DEATH_LOSS_DIVISOR = 10;

    private long gold;

    public long getGold() {
        return gold;
    }

    public void addGold(int amount) {

        if (amount < 0) {
            throw new IllegalArgumentException("The gold reward must be non-negative");
        }

        if (amount > Long.MAX_VALUE - gold) {
            throw new IllegalArgumentException("The gold balance would exceed the supported range");
        }

        gold += amount;
    }

    boolean trySpendGold(int price) {
        if (price <= 0) {
            throw new IllegalArgumentException("The price must be positive");
        }
        if (gold < price) {
            return false;
        }

        gold -= price;
        return true;
    }

    public void applyDeathPenalty() {
        gold -= gold / DEATH_LOSS_DIVISOR;
    }
}
