package ru.itis.game;

import java.util.HashMap;
import java.util.Map;

public final class MatchState {

    private final Map<UnitType, PlayerPosition> positions = new HashMap<>();
    private final Map<UnitType, Double> currentHp = new HashMap<>();
    private final MatchPhase phase;
    private final int remainingPhaseSeconds;
    private final int safeZoneInset;
    private final MatchResult result;

    public MatchState(Map<UnitType, PlayerPosition> positions, Map<UnitType, Double> currentHp,
                      MatchPhase phase, int remainingPhaseSeconds, int safeZoneInset, MatchResult result) {

        if (positions == null || currentHp == null) {
            throw new IllegalArgumentException("Positions and health are required");
        }
        if (phase == null || remainingPhaseSeconds < 0 || (phase == MatchPhase.FINAL && remainingPhaseSeconds != 0)) {
            throw new IllegalArgumentException("A valid phase and remaining time are required");
        }
        if (safeZoneInset < 0 || result == null
                || (phase != MatchPhase.FINAL && (safeZoneInset != 0 || result != MatchResult.IN_PROGRESS))) {
            throw new IllegalArgumentException("Zone and result must match the match phase");
        }
        if (positions.isEmpty() || !positions.keySet().equals(currentHp.keySet())) {
            throw new IllegalArgumentException("Positions and health must contain the same characters");
        }

        for (Map.Entry<UnitType, PlayerPosition> entry : positions.entrySet()) {
            UnitType character = entry.getKey();
            if (character == null) {
                throw new IllegalArgumentException("Character is required");
            }

            PlayerPosition position = entry.getValue();
            Double hp = currentHp.get(character);

            if (position == null || hp == null) {
                throw new IllegalArgumentException("Position and health are required for " + character);
            }

            if (!Double.isFinite(hp) || hp < 0) {
                throw new IllegalArgumentException("Health must be finite and non-negative");
            }

            double row = position.getRow();
            double column = position.getColumn();

            if (row < 0 || column < 0) {
                throw new IllegalArgumentException("Position must be non-negative");
            }

            this.positions.put(character, new PlayerPosition(row, column));
            this.currentHp.put(character, hp);
        }
        this.phase = phase;
        this.remainingPhaseSeconds = remainingPhaseSeconds;
        this.safeZoneInset = safeZoneInset;
        this.result = result;
    }

    public MatchPhase getPhase() {
        return phase;
    }

    public int getRemainingPhaseSeconds() {
        return remainingPhaseSeconds;
    }

    public int getSafeZoneInset() {
        return safeZoneInset;
    }

    public MatchResult getResult() {
        return result;
    }

    public boolean hasCharacter(UnitType character) {
        if (character == null) {
            throw new IllegalArgumentException("Character is required");
        }
        return positions.containsKey(character);
    }

    public PlayerPosition getPosition(UnitType character) {
        checkCharacter(character);
        return positions.get(character);
    }

    public double getCurrentHp(UnitType character) {
        checkCharacter(character);
        return currentHp.get(character);
    }

    private void checkCharacter(UnitType character) {
        if (!hasCharacter(character)) {
            throw new IllegalArgumentException("Character is not in the match state: " + character);
        }
    }
}
