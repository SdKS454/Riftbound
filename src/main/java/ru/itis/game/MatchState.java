package ru.itis.game;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class MatchState {

    private final Map<UnitType, PlayerPosition> positions = new HashMap<>();
    private final Map<UnitType, Double> currentHp = new HashMap<>();
    private final Map<UnitType, Integer> remainingRespawnSeconds = new HashMap<>();
    private final Map<UnitType, Integer> remainingAbilityCooldownSeconds = new HashMap<>();
    private final Map<UnitType, Integer> manaByCharacter = new HashMap<>();
    private final Map<UnitType, PlayerProgressState> playerProgress = new HashMap<>();
    private final List<NeutralMonsterState> neutralMonsterStates;
    private final PlayerPosition goldenRiftPosition;
    private final PlayerPosition iceSealTargetPosition;
    private final List<AttackEvent> recentAttacks;
    private final int tyrantStrideCooldownSeconds;
    private final boolean tyrantStrideActive;
    private final int goldenRiftProgressPercent;
    private final MatchPhase phase;
    private final int remainingPhaseSeconds;
    private final int safeZoneInset;
    private final MatchResult result;

    public MatchState(Map<UnitType, PlayerPosition> positions, Map<UnitType, Double> currentHp,
                      Map<UnitType, Integer> remainingRespawnSeconds, MatchPhase phase,
                      int remainingPhaseSeconds, int safeZoneInset, MatchResult result) {
        this(positions, currentHp, remainingRespawnSeconds, List.of(), phase,
                remainingPhaseSeconds, safeZoneInset, result);
    }

    public MatchState(Map<UnitType, PlayerPosition> positions, Map<UnitType, Double> currentHp,
                      Map<UnitType, Integer> remainingRespawnSeconds, List<NeutralMonsterState> neutralMonsterStates,
                      MatchPhase phase, int remainingPhaseSeconds, int safeZoneInset, MatchResult result) {
        this(positions, currentHp, remainingRespawnSeconds, neutralMonsterStates, initialProgress(positions),
                phase, remainingPhaseSeconds, safeZoneInset, result);
    }

    public MatchState(Map<UnitType, PlayerPosition> positions, Map<UnitType, Double> currentHp,
                      Map<UnitType, Integer> remainingRespawnSeconds, List<NeutralMonsterState> neutralMonsterStates,
                      Map<UnitType, PlayerProgressState> playerProgress, MatchPhase phase,
                      int remainingPhaseSeconds, int safeZoneInset, MatchResult result) {
        this(positions, currentHp, remainingRespawnSeconds, neutralMonsterStates, playerProgress,
                null, 0, phase, remainingPhaseSeconds, safeZoneInset, result);
    }

    public MatchState(Map<UnitType, PlayerPosition> positions, Map<UnitType, Double> currentHp,
                      Map<UnitType, Integer> remainingRespawnSeconds, List<NeutralMonsterState> neutralMonsterStates,
                      Map<UnitType, PlayerProgressState> playerProgress, PlayerPosition goldenRiftPosition,
                      int goldenRiftProgressPercent, MatchPhase phase, int remainingPhaseSeconds,
                      int safeZoneInset, MatchResult result) {
        this(positions, currentHp, remainingRespawnSeconds, neutralMonsterStates, playerProgress, Map.of(),
                goldenRiftPosition, goldenRiftProgressPercent, phase, remainingPhaseSeconds, safeZoneInset, result);
    }

    public MatchState(Map<UnitType, PlayerPosition> positions, Map<UnitType, Double> currentHp,
                      Map<UnitType, Integer> remainingRespawnSeconds, List<NeutralMonsterState> neutralMonsterStates,
                      Map<UnitType, PlayerProgressState> playerProgress,
                      Map<UnitType, Integer> remainingAbilityCooldownSeconds, PlayerPosition goldenRiftPosition,
                      int goldenRiftProgressPercent, MatchPhase phase, int remainingPhaseSeconds,
                      int safeZoneInset, MatchResult result) {
        this(positions, currentHp, remainingRespawnSeconds, neutralMonsterStates, playerProgress,
                remainingAbilityCooldownSeconds, goldenRiftPosition, goldenRiftProgressPercent, phase,
                remainingPhaseSeconds, safeZoneInset, result, null, List.of(), Map.of(), 0, false);
    }

    public MatchState(Map<UnitType, PlayerPosition> positions, Map<UnitType, Double> currentHp,
                      Map<UnitType, Integer> remainingRespawnSeconds, List<NeutralMonsterState> neutralMonsterStates,
                      Map<UnitType, PlayerProgressState> playerProgress,
                      Map<UnitType, Integer> remainingAbilityCooldownSeconds, PlayerPosition goldenRiftPosition,
                      int goldenRiftProgressPercent, MatchPhase phase, int remainingPhaseSeconds,
                      int safeZoneInset, MatchResult result, PlayerPosition iceSealTargetPosition,
                      List<AttackEvent> recentAttacks,
                      Map<UnitType, Integer> mana, int tyrantStrideCooldownSeconds, boolean tyrantStrideActive) {

        if (positions == null || currentHp == null || remainingRespawnSeconds == null) {
            throw new IllegalArgumentException("Positions, health and respawn times are required");
        }
        if (phase == null || remainingPhaseSeconds < 0 || (phase == MatchPhase.FINAL && remainingPhaseSeconds != 0)) {
            throw new IllegalArgumentException("A valid phase and remaining time are required");
        }
        if (safeZoneInset < 0 || result == null
                || (phase != MatchPhase.FINAL && (safeZoneInset != 0 || result != MatchResult.IN_PROGRESS))) {
            throw new IllegalArgumentException("Zone and result must match the match phase");
        }
        if (positions.isEmpty() || !positions.keySet().equals(currentHp.keySet())
                || !positions.keySet().equals(remainingRespawnSeconds.keySet())) {
            throw new IllegalArgumentException("Positions, health and respawn times must contain the same characters");
        }
        if (playerProgress == null || !positions.keySet().equals(playerProgress.keySet())) {
            throw new IllegalArgumentException("Progress must contain the same characters as positions");
        }
        this.neutralMonsterStates = copyNeutralMonsterStates(neutralMonsterStates, phase);
        this.goldenRiftPosition = copyGoldenRiftPosition(goldenRiftPosition, goldenRiftProgressPercent, phase);
        this.goldenRiftProgressPercent = goldenRiftProgressPercent;
        this.iceSealTargetPosition = copyEffectPosition(iceSealTargetPosition);
        this.recentAttacks = copyRecentAttacks(recentAttacks);
        if (tyrantStrideCooldownSeconds < 0) {
            throw new IllegalArgumentException("Tyrant stride cooldown must be non-negative");
        }
        this.tyrantStrideCooldownSeconds = tyrantStrideCooldownSeconds;
        this.tyrantStrideActive = tyrantStrideActive;

        for (Map.Entry<UnitType, PlayerPosition> entry : positions.entrySet()) {
            UnitType character = entry.getKey();
            if (character == null) {
                throw new IllegalArgumentException("Character is required");
            }

            PlayerPosition position = entry.getValue();
            Double hp = currentHp.get(character);
            Integer respawnSeconds = remainingRespawnSeconds.get(character);
            PlayerProgressState progress = playerProgress.get(character);

            if (position == null || hp == null) {
                throw new IllegalArgumentException("Position and health are required for " + character);
            }
            if (progress == null) {
                throw new IllegalArgumentException("Progress is required for " + character);
            }

            if (!Double.isFinite(hp) || hp < 0) {
                throw new IllegalArgumentException("Health must be finite and non-negative");
            }
            if (respawnSeconds == null || respawnSeconds < 0 || respawnSeconds > Match.RESPAWN_DELAY_SECONDS
                    || (respawnSeconds > 0 && (hp > 0 || phase != MatchPhase.DEVELOPMENT))) {
                throw new IllegalArgumentException("Respawn time must be in range and match health and phase");
            }

            double row = position.row();
            double column = position.column();

            if (row < 0 || column < 0) {
                throw new IllegalArgumentException("Position must be non-negative");
            }

            this.positions.put(character, new PlayerPosition(row, column));
            this.currentHp.put(character, hp);
            this.remainingRespawnSeconds.put(character, respawnSeconds);
            this.playerProgress.put(character, progress);
        }
        copyAbilityCooldowns(remainingAbilityCooldownSeconds);
        copyMana(mana);
        this.phase = phase;
        this.remainingPhaseSeconds = remainingPhaseSeconds;
        this.safeZoneInset = safeZoneInset;
        this.result = result;
    }

    private static Map<UnitType, PlayerProgressState> initialProgress(Map<UnitType, PlayerPosition> positions) {
        Map<UnitType, PlayerProgressState> progress = new HashMap<>();
        if (positions != null) {
            for (UnitType character : positions.keySet()) {
                progress.put(character, new PlayerProgressState(0, 0));
            }
        }
        return progress;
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

    public int getRemainingRespawnSeconds(UnitType character) {
        checkCharacter(character);
        return remainingRespawnSeconds.get(character);
    }

    public int getRemainingAbilityCooldownSeconds(UnitType character) {
        checkCharacter(character);
        Integer cooldownSeconds = remainingAbilityCooldownSeconds.get(character);
        return cooldownSeconds == null ? 0 : cooldownSeconds;
    }

    public PlayerProgressState getPlayerProgress(UnitType character) {
        checkCharacter(character);
        return playerProgress.get(character);
    }

    public List<NeutralMonsterState> getNeutralMonsterStates() {
        return neutralMonsterStates;
    }

    public Optional<PlayerPosition> getGoldenRiftPosition() {
        return Optional.ofNullable(goldenRiftPosition);
    }

    public int getGoldenRiftProgressPercent() {
        return goldenRiftProgressPercent;
    }

    public Optional<PlayerPosition> getIceSealTargetPosition() {
        return Optional.ofNullable(iceSealTargetPosition);
    }

    public List<AttackEvent> getRecentAttacks() {
        return recentAttacks;
    }

    public int getLastAttackNumber() {
        return recentAttacks.isEmpty() ? 0 : recentAttacks.get(recentAttacks.size() - 1).getNumber();
    }

    public int getMana(UnitType character) {
        checkCharacter(character);
        return manaByCharacter.getOrDefault(character, Match.MAX_MANA);
    }

    public int getTyrantStrideCooldownSeconds() {
        return tyrantStrideCooldownSeconds;
    }

    public boolean isTyrantStrideActive() {
        return tyrantStrideActive;
    }

    private PlayerPosition copyEffectPosition(PlayerPosition position) {
        if (position == null) {
            return null;
        }
        double row = position.row();
        double column = position.column();
        if (row < 0 || column < 0) {
            throw new IllegalArgumentException("Effect target coordinates must be non-negative");
        }
        return new PlayerPosition(row, column);
    }

    private List<AttackEvent> copyRecentAttacks(List<AttackEvent> events) {
        if (events == null) {
            throw new IllegalArgumentException("Recent attack events are required");
        }
        int previous = 0;
        for (AttackEvent event : events) {
            if (event == null || event.getNumber() <= previous) {
                throw new IllegalArgumentException("Attack event numbers must be increasing");
            }
            previous = event.getNumber();
        }
        return List.copyOf(events);
    }

    private void copyAbilityCooldowns(Map<UnitType, Integer> cooldowns) {
        if (cooldowns == null) {
            throw new IllegalArgumentException("Ability cooldowns are required");
        }

        for (Map.Entry<UnitType, Integer> entry : cooldowns.entrySet()) {
            UnitType character = entry.getKey();
            checkCharacter(character);
            Integer cooldownSeconds = entry.getValue();
            if (cooldownSeconds == null || cooldownSeconds < 0) {
                throw new IllegalArgumentException("Ability cooldown must be non-negative for " + character);
            }
            remainingAbilityCooldownSeconds.put(character, cooldownSeconds);
        }
    }

    private List<NeutralMonsterState> copyNeutralMonsterStates(List<NeutralMonsterState> states, MatchPhase phase) {
        if (states == null) {
            throw new IllegalArgumentException("Neutral monster states are required");
        }
        if (phase != MatchPhase.DEVELOPMENT && !states.isEmpty()) {
            throw new IllegalArgumentException("Neutral monsters are only allowed during development");
        }
        for (NeutralMonsterState state : states) {
            if (state == null) {
                throw new IllegalArgumentException("Neutral monster state is required");
            }
        }
        return List.copyOf(states);
    }

    private void copyMana(Map<UnitType, Integer> mana) {
        if (mana == null) {
            throw new IllegalArgumentException("Mana is required");
        }
        for (Map.Entry<UnitType, Integer> entry : mana.entrySet()) {
            checkCharacter(entry.getKey());
            Integer value = entry.getValue();
            if (value == null || value < 0 || value > Match.MAX_MANA) {
                throw new IllegalArgumentException("Mana must be between zero and maximum mana");
            }
            manaByCharacter.put(entry.getKey(), value);
        }
    }

    private PlayerPosition copyGoldenRiftPosition(PlayerPosition position, int progressPercent, MatchPhase phase) {
        if (progressPercent < -100 || progressPercent > 100) {
            throw new IllegalArgumentException("Golden rift progress must be between -100 and 100");
        }
        if (position == null) {
            if (progressPercent != 0) {
                throw new IllegalArgumentException("Golden rift progress requires a position");
            }
            return null;
        }
        if (phase != MatchPhase.DEVELOPMENT) {
            throw new IllegalArgumentException("The golden rift is only available during development");
        }

        double row = position.row();
        double column = position.column();
        if (row < 0 || column < 0 || row != (int) row || column != (int) column) {
            throw new IllegalArgumentException("Golden rift coordinates must be non-negative integers");
        }
        return new PlayerPosition(row, column);
    }

    private void checkCharacter(UnitType character) {
        if (!hasCharacter(character)) {
            throw new IllegalArgumentException("Character is not in the match state: " + character);
        }
    }
}
