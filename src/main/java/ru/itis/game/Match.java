package ru.itis.game;

import ru.itis.game.ability.CircularStrike;
import ru.itis.game.ability.CrushingBlow;
import ru.itis.game.ability.IceSeal;
import ru.itis.game.ability.ShadowStep;

import java.util.*;

public final class Match {

    public static final int UPGRADE_PRICE = 100;
    public static final int HEALTH_UPGRADE_BONUS = 50;
    public static final int DAMAGE_UPGRADE_BONUS = 5;
    public static final int MAX_MANA = 100;
    public static final int ABILITY_MANA_COST = 40;
    static final int RESPAWN_DELAY_SECONDS = 15;

    private static final long NANOS_PER_MILLISECOND = 1_000_000L;
    private static final long NANOS_PER_SECOND = 1_000_000_000L;
    private static final long CIRCULAR_STRIKE_COOLDOWN_NANOS = 5 * NANOS_PER_SECOND;
    private static final long CRUSHING_BLOW_COOLDOWN_NANOS = 5 * NANOS_PER_SECOND;
    private static final long ICE_SEAL_COOLDOWN_NANOS = 5 * NANOS_PER_SECOND;
    private static final long SHADOW_STEP_COOLDOWN_NANOS = 5 * NANOS_PER_SECOND;
    private static final long TYRANT_STRIDE_COOLDOWN_NANOS = 15 * NANOS_PER_SECOND;
    private static final long TYRANT_STRIDE_DURATION_NANOS = 4 * NANOS_PER_SECOND;
    private static final double TYRANT_STRIDE_SPEED_MULTIPLIER = 1.35;
    private static final double MANA_PER_NANO = 4.0 / NANOS_PER_SECOND;
    private static final double FINAL_MORGAT_RECOVERY_LIMIT = 0.20;
    private static final double MORGAT_BASIC_ATTACK_DAMAGE_BONUS = 15.0;
    private static final double RANGED_BASIC_ATTACK_RANGE = 3.0;
    private static final double HERO_ATTACK_DAMAGE_PER_LEVEL = 5.0;
    private static final long DEVELOPMENT_DURATION_NANOS = 180 * NANOS_PER_SECOND;
    private static final long GOLDEN_RIFT_OPEN_NANOS = 90 * NANOS_PER_SECOND;
    private static final int GOLDEN_RIFT_GOLD_REWARD = 450;
    private static final int GOLDEN_RIFT_EXPERIENCE_REWARD = 900;
    private static final long RESPAWN_DELAY_NANOS = RESPAWN_DELAY_SECONDS * NANOS_PER_SECOND;
    private static final long FINAL_PREPARATION_DURATION_NANOS = 15 * NANOS_PER_SECOND;
    private static final long ZONE_SHRINK_START_NANOS = 30 * NANOS_PER_SECOND;
    private static final long ZONE_SHRINK_INTERVAL_NANOS = 10 * NANOS_PER_SECOND;
    private static final long MAX_ZONE_DAMAGE_STEP_NANOS = 16 * NANOS_PER_MILLISECOND;
    private static final double ZONE_DAMAGE_FRACTION_PER_SECOND = 0.08;
    private static final int CAMP_REWARD_MULTIPLIER = 2;
    private static final int MAX_RECENT_ATTACKS = 12;

    private final Map<UnitType, Unit> units = new HashMap<>();
    private final Map<UnitType, PlayerGold> goldByCharacter = new HashMap<>();
    private final Map<UnitType, Double> manaByCharacter = new HashMap<>();
    private final Map<UnitType, HeroProgress> progressByCharacter = new HashMap<>();
    private final Map<UnitType, Long> lastAttackNanos = new HashMap<>();
    private final Deque<AttackEvent> recentAttacks = new ArrayDeque<>();
    private final Map<UnitType, Long> lastAbilityUseNanos = new HashMap<>();
    private final Map<UnitType, Long> deathTimesNanos = new HashMap<>();
    private final Map<UnitType, PlayerPosition> developmentStartingPositions = new HashMap<>();
    private final Map<UnitType, PlayerPosition> arenaStartingPositions = new HashMap<>();
    private final GoldenRift goldenRift = new GoldenRift();
    private final PlayerPosition goldenRiftPosition;
    private final List<NeutralMonster> neutralMonsters;
    private final double monsterMovementSpeedMultiplier;
    private final int monsterAttackCooldownMillis;
    private final int monsterGoldReward;
    private final int monsterExperienceReward;
    private final GameMap arena;
    private final UnitBalance balance;
    private final long attackIntervalNanos;
    private PathFinder pathFinder;
    private GameMap activeMap;
    private PlayerPosition iceSealTargetPosition;
    private int attackNumber;
    private Long lastTyrantStrideNanos;
    private Long lastRecoveryTickNanos;
    private Long lastManaRecoveryNanos;
    private double remainingFinalMorgatRecovery;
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
        this(map, startPositions, balance, basicAttack, attackIntervalMillis, arena, arenaStartingPositions,
                campPositions, null);
    }

    public Match(GameMap map, Map<UnitType, PlayerPosition> startPositions, UnitBalance balance,
                 BasicAttack basicAttack, int attackIntervalMillis, GameMap arena,
                 Map<UnitType, PlayerPosition> arenaStartingPositions, List<PlayerPosition> campPositions,
                 PlayerPosition goldenRiftPosition) {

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
        activeMap = map;
        this.arena = arena;
        this.balance = balance;
        attackIntervalNanos = attackIntervalMillis * NANOS_PER_MILLISECOND;
        monsterMovementSpeedMultiplier = balance.getNormalMonsterMovementSpeedMultiplier();
        monsterAttackCooldownMillis = balance.getNormalMonsterAttackCooldownMillis();
        monsterGoldReward = balance.getNormalMonsterGoldReward();
        monsterExperienceReward = balance.getNormalMonsterExperienceReward();
        neutralMonsters = createNeutralMonsters(map, campPositions, balance);
        this.goldenRiftPosition = goldenRiftPosition == null ? null : copyStartingPosition(map, goldenRiftPosition);

        for (UnitType character : UnitType.values()) {
            PlayerPosition start = copyStartingPosition(map, startPositions.get(character));
            PlayerPosition arenaStart = copyStartingPosition(arena, arenaStartingPositions.get(character));
            developmentStartingPositions.put(character, start);
            this.arenaStartingPositions.put(character, arenaStart);
            PlayerMovement movement = new PlayerMovement(start);
            Health health = new Health(balance.getMaxHp(character));
            BasicAttack characterAttack = switch (character) {
                case LYRA, EIRA -> basicAttack.withRange(RANGED_BASIC_ATTACK_RANGE);
                case MORGAT -> basicAttack.withDamageBonus(MORGAT_BASIC_ATTACK_DAMAGE_BONUS);
                default -> basicAttack;
            };
            units.put(character, new Unit(movement, health, characterAttack));
            goldByCharacter.put(character, new PlayerGold());
            manaByCharacter.put(character, (double) MAX_MANA);
            progressByCharacter.put(character, new HeroProgress(balance.getHeroExperiencePerLevel()));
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
        advanceRecovery(nowNanos);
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
            long previousElapsedNanos = phaseElapsedNanos;
            phaseElapsedNanos = elapsedNanos;
            if (phase == MatchPhase.DEVELOPMENT) {
                advanceGoldenRift(previousElapsedNanos);
            }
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
        activeMap = arena;
        iceSealTargetPosition = null;
        recentAttacks.clear();
        for (Map.Entry<UnitType, PlayerPosition> entry : arenaPositions.entrySet()) {
            units.get(entry.getKey()).resetAtFullHealth(entry.getValue());
            manaByCharacter.put(entry.getKey(), (double) MAX_MANA);
        }
        Unit morgat = units.get(UnitType.MORGAT);
        if (morgat != null) {
            remainingFinalMorgatRecovery = FINAL_MORGAT_RECOVERY_LIMIT * morgat.getMaxHp();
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
        recordAttack(attacker, targetUnit.getPosition(), nowNanos);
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

        long nowNanos = System.nanoTime();
        recordAttack(attacker, monster.getPosition(), nowNanos);
        finishNeutralMonsterHit(attacker, monster, nowNanos);
        return true;
    }

    public boolean useCircularStrike(UnitType character) {
        Unit attacker = findUnit(character);
        long nowNanos = System.nanoTime();
        if (character != UnitType.KAEL || !canUseAbility(character, attacker, nowNanos)
                || getRemainingCircularStrikeCooldownSeconds(nowNanos) > 0) {
            return false;
        }
        spendAbilityMana(character);
        lastAbilityUseNanos.put(character, nowNanos);

        Unit morgat = units.get(UnitType.MORGAT);
        CircularStrike circularStrike = createCircularStrike();
        if (morgat == null || circularStrike.use(attacker, List.of(morgat)) == 0) {
            return false;
        }

        scheduleRespawn(UnitType.MORGAT, morgat, nowNanos);
        updateFinalResult();
        return true;
    }

    public boolean useCrushingBlow(UnitType character) {
        Unit morgat = findUnit(character);
        long nowNanos = System.nanoTime();
        if (character != UnitType.MORGAT || !canUseAbility(character, morgat, nowNanos)
                || getRemainingCrushingBlowCooldownSeconds(nowNanos) > 0) {
            return false;
        }
        spendAbilityMana(character);
        lastAbilityUseNanos.put(character, nowNanos);

        CrushingBlow crushingBlow = createCrushingBlow();
        int heroHits = crushingBlow.use(morgat, findLivingHeroes());
        boolean hitNeutralMonster = phase == MatchPhase.DEVELOPMENT
                && hitNeutralMonstersWithCrushingBlow(morgat, crushingBlow, nowNanos);
        if (heroHits == 0 && !hitNeutralMonster) {
            return false;
        }

        scheduleRespawns(nowNanos);
        updateFinalResult();
        return true;
    }

    public boolean useIceSeal(UnitType character) {
        Unit eira = findUnit(character);
        Unit morgat = units.get(UnitType.MORGAT);
        long nowNanos = System.nanoTime();
        if (morgat == null || !canUseIceSeal(character, eira, nowNanos) || !createIceSeal().use(eira, morgat)) {
            return false;
        }

        iceSealTargetPosition = morgat.getPosition();
        spendAbilityMana(character);
        lastAbilityUseNanos.put(character, nowNanos);
        return true;
    }

    public boolean useIceSealOnMonster(UnitType character, int monsterIndex) {
        Unit eira = findUnit(character);
        long nowNanos = System.nanoTime();
        if (phase != MatchPhase.DEVELOPMENT || monsterIndex < 0 || monsterIndex >= neutralMonsters.size()
                || !canUseIceSeal(character, eira, nowNanos)) {
            return false;
        }

        NeutralMonster monster = neutralMonsters.get(monsterIndex);
        if (!monster.tryReceiveIceSeal(eira, createIceSeal())) {
            return false;
        }

        iceSealTargetPosition = monster.getPosition();
        spendAbilityMana(character);
        lastAbilityUseNanos.put(character, nowNanos);
        return true;
    }

    public boolean useShadowStep(UnitType character, int row, int column) {
        Unit lyra = findUnit(character);
        long nowNanos = System.nanoTime();
        if (character != UnitType.LYRA || !canUseAbility(character, lyra, nowNanos) || lyra.getDestination().isPresent()
                || getRemainingShadowStepCooldownSeconds(nowNanos) > 0) {
            return false;
        }

        PlayerPosition start = lyra.getPosition();
        int maxDistance = balance.getLyraShadowStepMaxDistance() + getAbilityRank(character) - 1;
        ShadowStep shadowStep = new ShadowStep(activeMap, maxDistance);
        if (!shadowStep.canDash((int) start.row(), (int) start.column(), row, column)
                || !lyra.dashTo(new PlayerPosition(row, column))) {
            return false;
        }

        spendAbilityMana(character);
        lastAbilityUseNanos.put(character, nowNanos);
        return true;
    }

    public boolean useTyrantStride(UnitType character) {
        Unit morgat = findUnit(character);
        long nowNanos = System.nanoTime();
        if (character != UnitType.MORGAT || !canUseAbility(character, morgat, nowNanos)
                || getRemainingTyrantStrideCooldownSeconds(nowNanos) > 0) {
            return false;
        }

        morgat.startSpeedBoost(TYRANT_STRIDE_SPEED_MULTIPLIER, TYRANT_STRIDE_DURATION_NANOS, nowNanos);
        spendAbilityMana(character);
        lastTyrantStrideNanos = nowNanos;
        return true;
    }

    public boolean buyHealthUpgrade(UnitType character) {
        Unit unit = findUnit(character);
        if (!tryPayForUpgrade(character, unit)) {
            return false;
        }

        unit.increaseMaxHp(HEALTH_UPGRADE_BONUS);
        return true;
    }

    public boolean buyDamageUpgrade(UnitType character) {
        Unit unit = findUnit(character);
        if (!tryPayForUpgrade(character, unit)) {
            return false;
        }

        unit.increaseBasicAttackDamage(DAMAGE_UPGRADE_BONUS);
        return true;
    }

    public boolean removeCharacter(UnitType character) {
        if (findUnit(character) == null) {
            return false;
        }

        units.remove(character);
        goldByCharacter.remove(character);
        manaByCharacter.remove(character);
        progressByCharacter.remove(character);
        lastAttackNanos.remove(character);
        lastAbilityUseNanos.remove(character);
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
        return progressByCharacter.get(character).getExperience();
    }

    public int getMana(UnitType character) {
        getUnit(character);
        return (int) Math.floor(manaByCharacter.get(character));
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

    public int getRemainingCircularStrikeCooldownSeconds(long nowNanos) {
        return getRemainingAbilityCooldownSeconds(UnitType.KAEL, nowNanos, CIRCULAR_STRIKE_COOLDOWN_NANOS);
    }

    public int getRemainingCrushingBlowCooldownSeconds(long nowNanos) {
        return getRemainingAbilityCooldownSeconds(UnitType.MORGAT, nowNanos, CRUSHING_BLOW_COOLDOWN_NANOS);
    }

    public int getRemainingIceSealCooldownSeconds(long nowNanos) {
        return getRemainingAbilityCooldownSeconds(UnitType.EIRA, nowNanos, ICE_SEAL_COOLDOWN_NANOS);
    }

    public Optional<PlayerPosition> getIceSealTargetPosition(long nowNanos) {
        return getRemainingIceSealCooldownSeconds(nowNanos) > 0 ? Optional.ofNullable(iceSealTargetPosition) : Optional.empty();
    }

    public List<AttackEvent> getRecentAttacks() {
        return List.copyOf(recentAttacks);
    }

    public int getRemainingShadowStepCooldownSeconds(long nowNanos) {
        return getRemainingAbilityCooldownSeconds(UnitType.LYRA, nowNanos, SHADOW_STEP_COOLDOWN_NANOS);
    }

    public int getRemainingTyrantStrideCooldownSeconds(long nowNanos) {
        return getRemainingCooldownSeconds(lastTyrantStrideNanos, nowNanos, TYRANT_STRIDE_COOLDOWN_NANOS);
    }

    public boolean isTyrantStrideActive(long nowNanos) {
        Unit morgat = units.get(UnitType.MORGAT);
        return morgat != null && morgat.isAlive() && morgat.hasSpeedBoost(nowNanos);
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

    public Optional<PlayerPosition> getGoldenRiftPosition() {
        if (phase != MatchPhase.DEVELOPMENT || phaseElapsedNanos < GOLDEN_RIFT_OPEN_NANOS
                || isReadyForArena() || goldenRift.isCaptured()) {
            return Optional.empty();
        }
        return Optional.ofNullable(goldenRiftPosition);
    }

    public int getGoldenRiftProgressPercent() {
        return getGoldenRiftPosition().isPresent() ? goldenRift.getCaptureProgressPercent() : 0;
    }

    private boolean canUseAbility(UnitType character, Unit unit, long nowNanos) {
        if (result != MatchResult.IN_PROGRESS || phase == MatchPhase.FINAL_PREPARATION || unit == null || !unit.isAlive()) {
            return false;
        }
        recoverMana(nowNanos);
        return manaByCharacter.get(character) >= ABILITY_MANA_COST;
    }

    private boolean canUseIceSeal(UnitType character, Unit caster, long nowNanos) {
        return character == UnitType.EIRA && canUseAbility(character, caster, nowNanos)
                && getRemainingIceSealCooldownSeconds(nowNanos) == 0;
    }

    private void spendAbilityMana(UnitType character) {
        manaByCharacter.put(character, manaByCharacter.get(character) - ABILITY_MANA_COST);
    }

    private int getAbilityRank(UnitType character) {
        int level = progressByCharacter.get(character).getLevel();
        if (level >= 8) {
            return 3;
        }
        if (level >= 4) {
            return 2;
        }
        return 1;
    }

    private CircularStrike createCircularStrike() {
        double bonus = switch (getAbilityRank(UnitType.KAEL)) {
            case 2 -> 50;
            case 3 -> 110;
            default -> 0;
        };
        return new CircularStrike(balance.getKaelCircularStrikeDamage() + bonus, balance.getKaelCircularStrikeRadius());
    }

    private CrushingBlow createCrushingBlow() {
        double damage = balance.getMorgatCrushingBlowDamage() + 10 * (getAbilityRank(UnitType.MORGAT) - 1);
        return new CrushingBlow(damage, balance.getMorgatCrushingBlowRadius(),
                balance.getMorgatCrushingBlowSpeedMultiplier(), balance.getMorgatCrushingBlowDurationMillis());
    }

    private IceSeal createIceSeal() {
        double range = balance.getEiraIceSealRange() + getAbilityRank(UnitType.EIRA) - 1;
        return new IceSeal(range, balance.getEiraIceSealSpeedMultiplier(), balance.getEiraIceSealDurationMillis());
    }

    private int getRemainingAbilityCooldownSeconds(UnitType character, long nowNanos, long cooldownNanos) {
        return getRemainingCooldownSeconds(lastAbilityUseNanos.get(character), nowNanos, cooldownNanos);
    }

    private int getRemainingCooldownSeconds(Long lastUseNanos, long nowNanos, long cooldownNanos) {
        if (lastUseNanos == null) {
            return 0;
        }

        long elapsedNanos = Math.max(0, nowNanos - lastUseNanos);
        long remainingNanos = Math.max(0, cooldownNanos - elapsedNanos);
        return (int) ((remainingNanos + NANOS_PER_SECOND - 1) / NANOS_PER_SECOND);
    }

    private List<Unit> findLivingHeroes() {
        List<Unit> heroes = new ArrayList<>();
        for (Map.Entry<UnitType, Unit> entry : units.entrySet()) {
            if (entry.getKey() != UnitType.MORGAT && entry.getValue().isAlive()) {
                heroes.add(entry.getValue());
            }
        }
        return heroes;
    }

    private boolean hitNeutralMonstersWithCrushingBlow(Unit morgat, CrushingBlow crushingBlow, long nowNanos) {
        boolean hit = false;
        for (NeutralMonster monster : neutralMonsters) {
            if (monster.tryReceiveCrushingBlow(morgat, crushingBlow)) {
                hit = true;
                finishNeutralMonsterHit(UnitType.MORGAT, monster, nowNanos);
            }
        }
        return hit;
    }

    private void finishNeutralMonsterHit(UnitType attacker, NeutralMonster monster, long nowNanos) {
        if (monster.getCurrentHp() == 0) {
            monster.markKilled(nowNanos);
            awardNeutralMonsterReward(attacker);
        }
    }

    private void advanceGoldenRift(long previousElapsedNanos) {
        if (goldenRiftPosition == null || goldenRift.isCaptured()) {
            return;
        }

        long start = Math.max(previousElapsedNanos, GOLDEN_RIFT_OPEN_NANOS);
        long end = Math.min(phaseElapsedNanos, DEVELOPMENT_DURATION_NANOS);
        if (end <= start) {
            return;
        }

        List<UnitType> heroes = findHeroesOnGoldenRift();
        boolean morgatPresent = isLivingUnitOnGoldenRift(units.get(UnitType.MORGAT));
        goldenRift.advance(end - start, !heroes.isEmpty(), morgatPresent, isMonsterOnGoldenRift());
        if (goldenRift.isCaptured()) {
            awardGoldenRiftReward(heroes);
        }
    }

    private List<UnitType> findHeroesOnGoldenRift() {
        List<UnitType> heroes = new ArrayList<>();
        for (UnitType character : UnitType.values()) {
            if (character != UnitType.MORGAT && isLivingUnitOnGoldenRift(units.get(character))) {
                heroes.add(character);
            }
        }
        return heroes;
    }

    private boolean isLivingUnitOnGoldenRift(Unit unit) {
        return unit != null && unit.isAlive() && isOnGoldenRift(unit.getPosition());
    }

    private boolean isMonsterOnGoldenRift() {
        for (NeutralMonster monster : neutralMonsters) {
            if (monster.getCurrentHp() > 0 && isOnGoldenRift(monster.getPosition())) {
                return true;
            }
        }
        return false;
    }

    private boolean isOnGoldenRift(PlayerPosition position) {
        return Math.round(position.row()) == goldenRiftPosition.row()
                && Math.round(position.column()) == goldenRiftPosition.column();
    }

    private void awardGoldenRiftReward(List<UnitType> heroes) {
        if (goldenRift.getCaptureProgressPercent() < 0) {
            goldByCharacter.get(UnitType.MORGAT).addGold(GOLDEN_RIFT_GOLD_REWARD);
            awardExperience(UnitType.MORGAT, GOLDEN_RIFT_EXPERIENCE_REWARD);
            return;
        }

        int goldPerHero = GOLDEN_RIFT_GOLD_REWARD / heroes.size();
        int experiencePerHero = GOLDEN_RIFT_EXPERIENCE_REWARD / heroes.size();
        for (UnitType hero : heroes) {
            goldByCharacter.get(hero).addGold(goldPerHero);
            awardExperience(hero, experiencePerHero);
        }
    }

    private void awardNeutralMonsterReward(UnitType character) {
        PlayerGold gold = goldByCharacter.get(character);
        for (int reward = 0; reward < CAMP_REWARD_MULTIPLIER; reward++) {
            gold.addGold(monsterGoldReward);
            awardExperience(character, monsterExperienceReward);
        }
    }

    private void awardExperience(UnitType character, int amount) {
        HeroProgress progress = progressByCharacter.get(character);
        int previousLevel = progress.getLevel();
        progress.addExperience(amount);
        int gainedLevels = progress.getLevel() - previousLevel;
        if (character != UnitType.MORGAT && gainedLevels > 0) {
            units.get(character).increaseBasicAttackDamage(gainedLevels * HERO_ATTACK_DAMAGE_PER_LEVEL);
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
            monster.respawnIfReady(nowNanos);
            if (monster.updateMovementAndAttack(targets, monsterStep, monsterAttackCooldownMillis)) {
                addAttackEvent(null, monster.getPosition(), monster.getLastAttackTargetPosition());
            }
        }
        scheduleRespawns(nowNanos);
    }

    private void scheduleRespawns(long nowNanos) {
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
                manaByCharacter.put(character, (double) MAX_MANA);
                deathTimesNanos.remove(character);
            }
        }
    }

    private void advanceRecovery(long nowNanos) {
        if (result != MatchResult.IN_PROGRESS) {
            return;
        }
        recoverMana(nowNanos);
        long elapsedNanos = lastRecoveryTickNanos == null ? 0 : Math.max(0, nowNanos - lastRecoveryTickNanos);
        lastRecoveryTickNanos = nowNanos;
        if (elapsedNanos == 0) {
            return;
        }
        for (Map.Entry<UnitType, Unit> entry : units.entrySet()) {
            UnitType character = entry.getKey();
            Unit unit = entry.getValue();
            if (!unit.isAlive()) {
                continue;
            }
            if (character == UnitType.MORGAT && phase == MatchPhase.FINAL) {
                remainingFinalMorgatRecovery -= unit.regenerateHealth(nowNanos, elapsedNanos, remainingFinalMorgatRecovery);
            } else {
                unit.regenerateHealth(nowNanos, elapsedNanos, Double.POSITIVE_INFINITY);
            }
        }
    }

    private void recoverMana(long nowNanos) {
        if (lastManaRecoveryNanos == null) {
            lastManaRecoveryNanos = nowNanos;
            return;
        }
        long elapsedNanos = nowNanos - lastManaRecoveryNanos;
        if (elapsedNanos <= 0) {
            return;
        }
        lastManaRecoveryNanos = nowNanos;
        for (Map.Entry<UnitType, Unit> entry : units.entrySet()) {
            if (entry.getValue().isAlive()) {
                UnitType character = entry.getKey();
                double mana = Math.min(MAX_MANA, manaByCharacter.get(character) + elapsedNanos * MANA_PER_NANO);
                manaByCharacter.put(character, mana);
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

        int smallerSide = Math.min(activeMap.getRowCount(), activeMap.getColumnCount());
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
        long row = Math.round(position.row());
        long column = Math.round(position.column());
        return row < inset || row >= activeMap.getRowCount() - inset
                || column < inset || column >= activeMap.getColumnCount() - inset;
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

    private boolean tryPayForUpgrade(UnitType character, Unit unit) {
        if (phase != MatchPhase.DEVELOPMENT || unit == null || !unit.isAlive()) {
            return false;
        }

        return goldByCharacter.get(character).trySpendGold(UPGRADE_PRICE);
    }

    private boolean hasAttackIntervalPassed(UnitType attacker) {
        Long lastAttack = lastAttackNanos.get(attacker);
        return lastAttack == null || System.nanoTime() - lastAttack >= attackIntervalNanos;
    }

    private void recordAttack(UnitType attacker, PlayerPosition target, long nowNanos) {
        lastAttackNanos.put(attacker, nowNanos);
        addAttackEvent(attacker, units.get(attacker).getPosition(), target);
    }

    private void addAttackEvent(UnitType attacker, PlayerPosition origin, PlayerPosition target) {
        if (recentAttacks.size() == MAX_RECENT_ATTACKS) {
            recentAttacks.removeFirst();
        }
        recentAttacks.addLast(new AttackEvent(++attackNumber, attacker, origin, target));
    }

    private boolean isAtCell(PlayerPosition position, int row, int column) {
        return position.row() == row && position.column() == column;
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

        double row = position.row();
        double column = position.column();
        int cellRow = (int) row;
        int cellColumn = (int) column;

        if (row != cellRow || column != cellColumn || !map.isWalkable(cellRow, cellColumn)) {
            throw new IllegalArgumentException("Starting position must be a walkable cell");
        }

        return new PlayerPosition(cellRow, cellColumn);
    }
}
