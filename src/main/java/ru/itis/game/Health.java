package ru.itis.game;

public class Health {

    // Нужен для исключения ситуации, когда 10 раз по 0.1 ударят юнита с 1 hp, и он может не умереть, потому что может остаться крошечный положительный остаток
    // это все из-за того, что Java хранит double в 2 сс и 0.1 в ней - бесконечная дробь, поэтому там маленький остаток может остаться
    private static final double ZERO_HP_THRESHOLD = 0.000000001;
    private static final long REGENERATION_DELAY_NANOS = 5_000_000_000L;
    private static final double REGENERATION_PER_NANO = 0.005 / 1_000_000_000;

    private double maxHp;
    private double currentHp;
    private Long lastDamageNanos;

    public Health(double maxHp) {

        if (!Double.isFinite(maxHp) || maxHp <= 0) {
            throw new IllegalArgumentException("Maximum health must be finite and positive");
        }

        this.maxHp = maxHp;
        this.currentHp = maxHp;
    }

    public double getMaxHp() {
        return maxHp;
    }

    public double getCurrentHp() {
        return currentHp;
    }

    public boolean isAlive() {
        return currentHp > 0;
    }

    public void decreaseBy(double amount) {

        if (!Double.isFinite(amount) || amount < 0) {
            throw new IllegalArgumentException("The amount must be finite and non-negative");
        }

        currentHp -= amount;

        if (amount > 0) {
            lastDamageNanos = System.nanoTime();
            if (currentHp < ZERO_HP_THRESHOLD) {
                currentHp = 0;
            }
        }

    }

    double regenerate(long nowNanos, long elapsedNanos, double limit) {
        if (!isAlive()) {
            return 0;
        }
        if (lastDamageNanos != null) {
            long nanosSinceDelay = nowNanos - lastDamageNanos - REGENERATION_DELAY_NANOS;
            elapsedNanos = Math.min(elapsedNanos, Math.max(0, nanosSinceDelay));
        }
        double recovery = maxHp * REGENERATION_PER_NANO * elapsedNanos;
        double restored = Math.min(maxHp - currentHp, Math.min(recovery, limit));
        currentHp += restored;
        return restored;
    }

    void increaseMaxHp(double amount) {
        double newMaxHp = maxHp + amount;
        if (amount <= 0 || !Double.isFinite(newMaxHp)) {
            throw new IllegalArgumentException("The increase must be positive and keep maximum health finite");
        }
        if (!isAlive()) {
            throw new IllegalStateException("Health can only be increased while alive");
        }

        maxHp = newMaxHp;
        currentHp += amount;
    }

    // модификатор доступа - package private, только внутри пакета можно обращаться к этому методу
    void restoreToMax() {
        currentHp = maxHp;
        lastDamageNanos = null;
    }
}
