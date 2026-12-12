package ru.itis.game;

import ru.itis.game.ability.CircularStrike;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class Match {

    static final int RESPAWN_DELAY_SECONDS = 5;

    private static final long NANOS_PER_MILLISECOND = 1_000_000L;
    private static final long NANOS_PER_SECOND = 1_000_000_000L;
    private static final long DEVELOPMENT_DURATION_NANOS = 180 * NANOS_PER_SECOND;
    private static final long RESPAWN_DELAY_NANOS = RESPAWN_DELAY_SECONDS * NANOS_PER_SECOND;
    private static final long FINAL_PREPARATION_DURATION_NANOS = 15 * NANOS_PER_SECOND;
    private static final long ZONE_SHRINK_START_NANOS = 30 * NANOS_PER_SECOND;
    private static final long ZONE_SHRINK_INTERVAL_NANOS = 10 * NANOS_PER_SECOND;
    private static final long MAX_ZONE_DAMAGE_STEP_NANOS = 16 * NANOS_PER_MILLISECOND;
    private static final double ZONE_DAMAGE_FRACTION_PER_SECOND = 0.08;
    private static final int CAMP_REWARD_MULTIPLIER = 2;

    private final Map<UnitType, Unit> units = new HashMap<>();
    private final Map<UnitType, PlayerGold> goldByCharacter = new HashMap<>();
    private final Map<UnitType, HeroProgress> progressByHero = new HashMap<>();
    private final Map<UnitType, Long> lastAttackNanos = new HashMap<>();
    private final Map<UnitType, Long> deathTimesNanos = new HashMap<>();
    private final Map<UnitType, PlayerPosition> developmentStartingPositions = new HashMap<>();
    private final Map<UnitType, PlayerPosition> arenaStartingPositions = new HashMap<>();
    private final List<NeutralMonster> neutralMonsters;
    private final double monsterMovementSpeedMultiplier;
    private final int monsterAttackCooldownMillis;
    private final int monsterGoldReward;
    private final int monsterExperienceReward;
    private final GameMap arena;
    private final CircularStrike circularStrike;
    private final long attackIntervalNanos;
    private PathFinder pathFinder;
    private GameMap activeArena;
    private MatchPhase phase = MatchPhase.DEVELOPMENT;
    private MatchResult result = MatchResult.IN_PROGRESS;
    private Long phaseStartedAtNanos;
    private long phaseElapsedNanos;
    private long zoneDamageProcessedUntilNanos = ZONE_SHRINK_START_NANOS;
    private int finalSafeZoneInset;

    public Match(GameMap map, Map<UnitType, PlayerPosition> startPositions, UnitBalance balance,
                 BasicAttack basicAttack, int attackIntervalMillis) {
        this(map, startPositions, balance, basicAttack, attackIntervalMillis, map, startPositions);
    }

    public Match(GameMap map, Map<UnitType, PlayerPosition> startPositions, UnitBalance balance,
                 BasicAttack basicAttack, int attackIntervalMillis, GameMap arena,
                 Map<UnitType, PlayerPosition> arenaStartingPositions) {
        this(map, startPositions, balance, basicAttack, attackIntervalMillis, arena, arenaStartingPositions, List.of());
    }

    public Match(GameMap map, Map<UnitType, PlayerPosition> startPositions, UnitBalance balance,
                 BasicAttack basicAttack, int attackIntervalMillis, GameMap arena,
                 Map<UnitType, PlayerPosition> arenaStartingPositions, List<PlayerPosition> campPositions) {

        if (map == null || startPositions == null || balance == null || basicAttack == null) {
            throw new IllegalArgumentException("Map, starting positions, balance and basic attack are required");
        }
        if (arena == null || arenaStartingPositions == null) {
            throw new IllegalArgumentException("Arena and starting positions are required");
        }

        if (attackIntervalMillis <= 0) {
            throw new IllegalArgumentException("Attack interval must be positive");
        }

        pathFinder = new PathFinder(map);
        this.arena = arena;
        circularStrike = new CircularStrike(balance.getKaelCircularStrikeDamage(), balance.getKaelCircularStrikeRadius());
        attackIntervalNanos = attackIntervalMillis * NANOS_PER_MILLISECOND;
        monsterMovementSpeedMultiplier = balance.getNormalMonsterMovementSpeedMultiplier();
        monsterAttackCooldownMillis = balance.getNormalMonsterAttackCooldownMillis();
        monsterGoldReward = balance.getNormalMonsterGoldReward();
        monsterExperienceReward = balance.getNormalMonsterExperienceReward();
        neutralMonsters = createNeutralMonsters(map, campPositions, balance);

        for (UnitType character : UnitType.values()) {
            PlayerPosition start = copyStartingPosition(map, startPositions.get(character));
            PlayerPosition arenaStart = copyStartingPosition(arena, arenaStartingPositions.get(character));
            developmentStartingPositions.put(character, start);
            this.arenaStartingPositions.put(character, arenaStart);
            PlayerMovement movement = new PlayerMovement(start);
            Health health = new Health(balance.getMaxHp(character));
            units.put(character, new Unit(movement, health, basicAttack));
            goldByCharacter.put(character, new PlayerGold());
            if (character != UnitType.MORGAT) {
                progressByHero.put(character, new HeroProgress(balance.getHeroExperiencePerLevel()));
            }
        }

    }

    public boolean move(UnitType character, int row, int column) {

        Unit unit = findUnit(character);

        if (result != MatchResult.IN_PROGRESS || unit == null || !unit.isAlive()) {
            return false;
        }

        Optional<PlayerPosition> destination = unit.getDestination();

        if (destination.isPresent() && isAtCell(destination.get(), row, column)) {
            return true;
        }

        PlayerPosition position = unit.getPosition();

        List<PlayerPosition> path = pathFinder.findPath(position, row, column);

        if (path.isEmpty() && !isAtCell(position, row, column)) {
            return false;
        }

        unit.setMovementPath(path);

        return true;

    }

    public void advanceMovement(double stepDistance) {
        if (result != MatchResult.IN_PROGRESS) {
            return;
        }
        for (Unit unit : units.values()) {
            unit.advanceMovement(stepDistance);
        }
    }

    public void advanceTick(double stepDistance, long nowNanos) {
        if (!Double.isFinite(stepDistance) || stepDistance < 0) {
            throw new IllegalArgumentException("The distance must be finite and non-negative");
        }
        if (result != MatchResult.IN_PROGRESS) {
            return;
        }

        updatePhase(nowNanos);
        if (isReadyForArena()) {
            enterFinalArena(arena, arenaStartingPositions, nowNanos);
        } else if (phase == MatchPhase.DEVELOPMENT) {
            respawnReadyCharacters(nowNanos);
            advanceNeutralMonsters(stepDistance, nowNanos);
        }
        if (phase == MatchPhase.FINAL) {
            updateFinalResult();
            applyZoneDamage();
        }
        advanceMovement(stepDistance);
    }

    public void updatePhase(long nowNanos) {
        if (result != MatchResult.IN_PROGRESS) {
            return;
        }
        if (phaseStartedAtNanos == null) {
            phaseStartedAtNanos = nowNanos;
        }

        long elapsedNanos = nowNanos - phaseStartedAtNanos;
        if (elapsedNanos < phaseElapsedNanos) {
            throw new IllegalArgumentException("Match time cannot go backwards");
        }

        if (phase == MatchPhase.FINAL_PREPARATION && elapsedNanos >= FINAL_PREPARATION_DURATION_NANOS) {
            beginPhase(MatchPhase.FINAL, nowNanos);
        } else {
            phaseElapsedNanos = elapsedNanos;
        }
    }

    public boolean isReadyForArena() {
        return phase == MatchPhase.DEVELOPMENT && phaseElapsedNanos >= DEVELOPMENT_DURATION_NANOS;
    }

    public void enterFinalArena(GameMap arena, Map<UnitType, PlayerPosition> startingPositions, long nowNanos) {
        if (!isReadyForArena()) {
            throw new IllegalStateException("The final arena can only be entered after development ends");
        }
        if (arena == null || startingPositions == null) {
            throw new IllegalArgumentException("Arena and starting positions are required");
        }

        Map<UnitType, PlayerPosition> arenaPositions = new HashMap<>();
        for (UnitType character : units.keySet()) {
            arenaPositions.put(character, copyStartingPosition(arena, startingPositions.get(character)));
        }

        updatePhase(nowNanos);
        deathTimesNanos.clear();
        pathFinder = new PathFinder(arena);
        activeArena = arena;
        for (Map.Entry<UnitType, PlayerPosition> entry : arenaPositions.entrySet()) {
            units.get(entry.getKey()).resetAtFullHealth(entry.getValue());
        }
        beginPhase(MatchPhase.FINAL_PREPARATION, nowNanos);
    }

    public MatchPhase getPhase() {
        return phase;
    }

    public int getRemainingPhaseSeconds() {
        if (phase == MatchPhase.FINAL) {
            return 0;
        }

        long duration = phase == MatchPhase.DEVELOPMENT ? DEVELOPMENT_DURATION_NANOS : FINAL_PREPARATION_DURATION_NANOS;
        long remaining = Math.max(0, duration - phaseElapsedNanos);
        return (int) ((remaining + NANOS_PER_SECOND - 1) / NANOS_PER_SECOND);
    }

    public int getSafeZoneInset() {
        if (result != MatchResult.IN_PROGRESS) {
            return finalSafeZoneInset;
        }
        return phase == MatchPhase.FINAL ? getSafeZoneInsetAt(phaseElapsedNanos) : 0;
    }

    public MatchResult getResult() {
        return result;
    }

    public boolean attack(UnitType attacker, UnitType target) {

        Unit attackerUnit = findUnit(attacker);
        Unit targetUnit = findUnit(target);

        boolean attackerIsBoss = attacker == UnitType.MORGAT;
        boolean targetIsBoss = target == UnitType.MORGAT;

        if (result != MatchResult.IN_PROGRESS || phase == MatchPhase.FINAL_PREPARATION
                || attackerUnit == null || targetUnit == null || attackerIsBoss == targetIsBoss
                || attackerUnit.getDestination().isPresent()
                || !hasAttackIntervalPassed(attacker)) {
            return false;
        }

        if (!attackerUnit.tryAttack(targetUnit)) {
            return false;
        }

        long nowNanos = System.nanoTime();
        lastAttackNanos.put(attacker, nowNanos);
        scheduleRespawn(target, targetUnit, nowNanos);
        updateFinalResult();
        return true;
    }

    public boolean attackNeutralMonster(UnitType attacker, int monsterIndex) {
        Unit attackerUnit = findUnit(attacker);
        if (result != MatchResult.IN_PROGRESS || phase != MatchPhase.DEVELOPMENT
                || monsterIndex < 0 || monsterIndex >= neutralMonsters.size()
                || attackerUnit == null || attackerUnit.getDestination().isPresent()
                || !hasAttackIntervalPassed(attacker)) {
            return false;
        }

        NeutralMonster monster = neutralMonsters.get(monsterIndex);
        if (!monster.tryReceiveAttack(attackerUnit)) {
            return false;
        }

        lastAttackNanos.put(attacker, System.nanoTime());
        if (monster.getCurrentHp() == 0) {
            awardNeutralMonsterReward(attacker);
        }
        return true;
    }

    public boolean useCircularStrike(UnitType character) {
        Unit attacker = findUnit(character);
        if (result != MatchResult.IN_PROGRESS || phase == MatchPhase.FINAL_PREPARATION
                || character != UnitType.KAEL || attacker == null) {
            return false;
        }

        Unit morgat = units.get(UnitType.MORGAT);
        if (morgat == null || circularStrike.use(attacker, List.of(morgat)) == 0) {
            return false;
        }

        scheduleRespawn(UnitType.MORGAT, morgat, System.nanoTime());
        updateFinalResult();
        return true;
    }

    public boolean removeCharacter(UnitType character) {
        if (findUnit(character) == null) {
            return false;
        }

        units.remove(character);
        goldByCharacter.remove(character);
        progressByHero.remove(character);
        lastAttackNanos.remove(character);
        deathTimesNanos.remove(character);
        updateFinalResult();
        return true;
    }

    public PlayerPosition getPosition(UnitType character) {
        return getUnit(character).getPosition();
    }

    public double getCurrentHp(UnitType character) {
        return getUnit(character).getCurrentHp();
    }

    public long getGold(UnitType character) {
        getUnit(character);
        return goldByCharacter.get(character).getGold();
    }

    public long getExperience(UnitType character) {
        getUnit(character);
        HeroProgress progress = progressByHero.get(character);
        return progress == null ? 0 : progress.getExperience();
    }

    public int getRemainingRespawnSeconds(UnitType character, long nowNanos) {
        getUnit(character);
        Long deathTimeNanos = deathTimesNanos.get(character);
        if (deathTimeNanos == null) {
            return 0;
        }

        long elapsedNanos = Math.max(0, nowNanos - deathTimeNanos);
        long remainingNanos = Math.max(1, RESPAWN_DELAY_NANOS - elapsedNanos);
        return (int) ((remainingNanos + NANOS_PER_SECOND - 1) / NANOS_PER_SECOND);
    }

    public List<NeutralMonsterState> getNeutralMonsterStates() {
        if (phase != MatchPhase.DEVELOPMENT || neutralMonsters.isEmpty()) {
            return List.of();
        }

        List<NeutralMonsterState> states = new ArrayList<>();
        for (NeutralMonster monster : neutralMonsters) {
            states.add(new NeutralMonsterState(monster.getPosition(), monster.getCurrentHp()));
        }
        return List.copyOf(states);
    }

    private void awardNeutralMonsterReward(UnitType character) {
        PlayerGold gold = goldByCharacter.get(character);
        HeroProgress progress = progressByHero.get(character);
        for (int reward = 0; reward < CAMP_REWARD_MULTIPLIER; reward++) {
            gold.addGold(monsterGoldReward);
            if (progress != null) {
                progress.addExperience(monsterExperienceReward);
            }
        }
    }

    private List<NeutralMonster> createNeutralMonsters(GameMap map, List<PlayerPosition> campPositions,
                                                      UnitBalance balance) {
        if (campPositions == null) {
            throw new IllegalArgumentException("Camp positions are required");
        }

        List<NeutralMonster> monsters = new ArrayList<>();
        BasicAttack attack = new BasicAttack(balance.getNormalMonsterAttackDamage(), balance.getNormalMonsterAttackRange());
        for (PlayerPosition camp : campPositions) {
            PlayerPosition start = copyStartingPosition(map, camp);
            Unit unit = new Unit(new PlayerMovement(start), new Health(balance.getNormalMonsterMaxHp()), attack);
            monsters.add(new NeutralMonster(unit, pathFinder, balance.getNormalMonsterDetectionRange(),
                    balance.getNormalMonsterMaxDistanceFromCamp()));
        }
        return monsters;
    }

    private void advanceNeutralMonsters(double stepDistance, long nowNanos) {
        if (neutralMonsters.isEmpty()) {
            return;
        }

        List<Unit> targets = new ArrayList<>(units.values());
        double monsterStep = stepDistance * monsterMovementSpeedMultiplier;
        for (NeutralMonster monster : neutralMonsters) {
            monster.updateMovementAndAttack(targets, monsterStep, monsterAttackCooldownMillis);
        }
        for (Map.Entry<UnitType, Unit> entry : units.entrySet()) {
            scheduleRespawn(entry.getKey(), entry.getValue(), nowNanos);
        }
    }

    private void scheduleRespawn(UnitType character, Unit unit, long nowNanos) {
        if (phase == MatchPhase.DEVELOPMENT && !unit.isAlive()) {
            deathTimesNanos.putIfAbsent(character, nowNanos);
        }
    }

    private void respawnReadyCharacters(long nowNanos) {
        for (Map.Entry<UnitType, Unit> entry : units.entrySet()) {
            UnitType character = entry.getKey();
            Long deathTimeNanos = deathTimesNanos.get(character);
            if (deathTimeNanos != null && nowNanos - deathTimeNanos >= RESPAWN_DELAY_NANOS) {
                entry.getValue().respawnAt(developmentStartingPositions.get(character));
                deathTimesNanos.remove(character);
            }
        }
    }

    private void beginPhase(MatchPhase nextPhase, long nowNanos) {
        phase = nextPhase;
        phaseStartedAtNanos = nowNanos;
        phaseElapsedNanos = 0;
    }

    private int getSafeZoneInsetAt(long elapsedNanos) {
        if (elapsedNanos < ZONE_SHRINK_START_NANOS) {
            return 0;
        }

        int smallerSide = Math.min(activeArena.getRowCount(), activeArena.getColumnCount());
        int maximumInset = (smallerSide + 1) / 2;
        long shrinkSteps = 1 + (elapsedNanos - ZONE_SHRINK_START_NANOS) / ZONE_SHRINK_INTERVAL_NANOS;
        return (int) Math.min(shrinkSteps, maximumInset);
    }

    private void applyZoneDamage() {
        while (result == MatchResult.IN_PROGRESS && zoneDamageProcessedUntilNanos < phaseElapsedNanos) {
            long start = zoneDamageProcessedUntilNanos;
            long elapsedSinceFirstShrink = start - ZONE_SHRINK_START_NANOS;
            long nanosUntilNextShrink = ZONE_SHRINK_INTERVAL_NANOS - elapsedSinceFirstShrink % ZONE_SHRINK_INTERVAL_NANOS;
            long stepLimitNanos = Math.min(MAX_ZONE_DAMAGE_STEP_NANOS, nanosUntilNextShrink);
            long durationNanos = Math.min(phaseElapsedNanos - start, stepLimitNanos);
            int inset = getSafeZoneInsetAt(start);
            applyZoneDamage(inset, durationNanos);
            zoneDamageProcessedUntilNanos += durationNanos;
            updateFinalResult(inset);
        }
    }

    private void applyZoneDamage(int inset, long durationNanos) {
        double durationSeconds = (double) durationNanos / NANOS_PER_SECOND;
        double damageFraction = ZONE_DAMAGE_FRACTION_PER_SECOND * durationSeconds;
        for (Unit unit : units.values()) {
            if (unit.isAlive() && isOutsideSafeZone(unit.getPosition(), inset)) {
                unit.takeDamageFraction(damageFraction);
            }
        }
    }

    private boolean isOutsideSafeZone(PlayerPosition position, int inset) {
        long row = Math.round(position.getRow());
        long column = Math.round(position.getColumn());
        return row < inset || row >= activeArena.getRowCount() - inset
                || column < inset || column >= activeArena.getColumnCount() - inset;
    }

    private void updateFinalResult() {
        updateFinalResult(getSafeZoneInset());
    }

    private void updateFinalResult(int safeZoneInset) {
        if (phase != MatchPhase.FINAL || result != MatchResult.IN_PROGRESS) {
            return;
        }

        Unit morgat = units.get(UnitType.MORGAT);
        boolean morgatAlive = morgat != null && morgat.isAlive();
        boolean heroAlive = hasLivingHero();
        if (morgatAlive && heroAlive) {
            return;
        }

        finalSafeZoneInset = safeZoneInset;
        if (!morgatAlive && !heroAlive) {
            result = MatchResult.DRAW;
        } else {
            result = heroAlive ? MatchResult.HEROES_WIN : MatchResult.MORGAT_WINS;
        }
    }

    private boolean hasLivingHero() {
        for (Map.Entry<UnitType, Unit> entry : units.entrySet()) {
            if (entry.getKey() != UnitType.MORGAT && entry.getValue().isAlive()) {
                return true;
            }
        }
        return false;
    }

    private boolean hasAttackIntervalPassed(UnitType attacker) {
        Long lastAttack = lastAttackNanos.get(attacker);
        return lastAttack == null || System.nanoTime() - lastAttack >= attackIntervalNanos;
    }

    private boolean isAtCell(PlayerPosition position, int row, int column) {
        return position.getRow() == row && position.getColumn() == column;
    }

    private Unit getUnit(UnitType character) {
        Unit unit = findUnit(character);
        if (unit == null) {
            throw new IllegalArgumentException("Character is not in the match: " + character);
        }
        return unit;
    }

    private Unit findUnit(UnitType character) {
        if (character == null) {
            throw new IllegalArgumentException("Character is required");
        }

        return units.get(character);
    }

    private PlayerPosition copyStartingPosition(GameMap map, PlayerPosition position) {

        if (position == null) {
            throw new IllegalArgumentException("A starting position is required");
        }

        double row = position.getRow();
        double column = position.getColumn();
        int cellRow = (int) row;
        int cellColumn = (int) column;

        if (row != cellRow || column != cellColumn || !map.isWalkable(cellRow, cellColumn)) {
            throw new IllegalArgumentException("Starting position must be a walkable cell");
        }

        return new PlayerPosition(cellRow, cellColumn);
    }
}
