package ru.itis.game;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MatchTest {

    private static final double ATTACK_DAMAGE = 25.0;
    private static final double HP_DELTA = 0.000001;
    private static final long NANOS_PER_MILLISECOND = 1_000_000L;
    private static final long DEVELOPMENT_END_MILLIS = 180_000L;
    private static final long FINAL_START_MILLIS = 195_000L;

    @Test
    void repeatedMoveKeepsCurrentPath() {

        Match match = createMatch();
        assertTrue(match.move(UnitType.KAEL, 0, 2));
        match.advanceMovement(0.25);

        assertTrue(match.move(UnitType.KAEL, 0, 2));
        match.advanceMovement(0.25);

        assertEquals(0.5, match.getPosition(UnitType.KAEL).getColumn());
    }

    @Test
    void rejectsAttackDuringMovement() {

        Match match = createMatch();
        double bossHp = match.getCurrentHp(UnitType.MORGAT);
        assertTrue(match.move(UnitType.KAEL, 0, 2));
        match.advanceMovement(0.25);

        assertFalse(match.attack(UnitType.KAEL, UnitType.MORGAT));
        assertEquals(bossHp, match.getCurrentHp(UnitType.MORGAT));

        match.advanceMovement(1.75);
        PlayerPosition position = match.getPosition(UnitType.KAEL);
        assertEquals(0.0, position.getRow());
        assertEquals(2.0, position.getColumn());
        assertTrue(match.attack(UnitType.KAEL, UnitType.MORGAT));
        assertEquals(bossHp - ATTACK_DAMAGE, match.getCurrentHp(UnitType.MORGAT));
    }

    @Test
    void tracksAttackIntervalSeparatelyForEachCharacter() {

        Match match = createMatch();
        double bossHp = match.getCurrentHp(UnitType.MORGAT);

        assertTrue(match.attack(UnitType.KAEL, UnitType.MORGAT));
        assertFalse(match.attack(UnitType.KAEL, UnitType.MORGAT));
        assertTrue(match.attack(UnitType.LYRA, UnitType.MORGAT));
        assertFalse(match.attack(UnitType.KAEL, UnitType.MORGAT));
        assertFalse(match.attack(UnitType.LYRA, UnitType.MORGAT));

        assertEquals(bossHp - 2 * ATTACK_DAMAGE, match.getCurrentHp(UnitType.MORGAT));
    }

    @Test
    void neutralMonstersAttackOnlyDuringDevelopment() {
        GameMap map = new GameMap(new boolean[][]{
                {true, true, true, true, true, true},
                {true, true, true, true, true, true}
        });
        Map<UnitType, PlayerPosition> startPositions = Map.of(
                UnitType.KAEL, new PlayerPosition(0, 0), UnitType.LYRA, new PlayerPosition(0, 1),
                UnitType.EIRA, new PlayerPosition(1, 0), UnitType.MORGAT, new PlayerPosition(1, 1));
        PlayerPosition distantCamp = new PlayerPosition(0, 5);
        Map<UnitType, PlayerPosition> arenaPositions = new HashMap<>(startPositions);
        arenaPositions.put(UnitType.KAEL, distantCamp);
        UnitBalance balance = new UnitBalance();
        Match match = new Match(map, startPositions, balance, new BasicAttack(ATTACK_DAMAGE, 1), Integer.MAX_VALUE,
                map, arenaPositions, List.of(startPositions.get(UnitType.KAEL), distantCamp));

        double fullHp = match.getCurrentHp(UnitType.KAEL);
        match.advanceTick(0, 0);
        assertEquals(fullHp - balance.getNormalMonsterAttackDamage(), match.getCurrentHp(UnitType.KAEL), HP_DELTA);

        match.advanceTick(0, DEVELOPMENT_END_MILLIS * NANOS_PER_MILLISECOND);
        assertEquals(MatchPhase.FINAL_PREPARATION, match.getPhase());
        assertEquals(fullHp, match.getCurrentHp(UnitType.KAEL));

        match.advanceTick(0, (DEVELOPMENT_END_MILLIS + 1) * NANOS_PER_MILLISECOND);
        assertEquals(fullHp, match.getCurrentHp(UnitType.KAEL));

        advanceFinalTick(match, 0, 0);
        assertEquals(MatchPhase.FINAL, match.getPhase());
        assertEquals(fullHp, match.getCurrentHp(UnitType.KAEL));
    }

    @Test
    void campRewardGoesToCharacterWhoLandsFinalHit() {
        Match match = createMatch(new BasicAttack(50, 1),
                List.of(new PlayerPosition(0, 1), new PlayerPosition(0, 2)));

        assertTrue(match.attackNeutralMonster(UnitType.KAEL, 0));
        assertEquals(0L, match.getGold(UnitType.KAEL));
        assertEquals(0L, match.getExperience(UnitType.KAEL));

        assertTrue(match.attackNeutralMonster(UnitType.LYRA, 0));
        assertEquals(100L, match.getGold(UnitType.LYRA));
        assertEquals(200L, match.getExperience(UnitType.LYRA));
        assertEquals(0L, match.getGold(UnitType.KAEL));
        assertEquals(0L, match.getExperience(UnitType.KAEL));

        assertFalse(match.attackNeutralMonster(UnitType.MORGAT, 0));
        assertEquals(0L, match.getGold(UnitType.MORGAT));

        assertTrue(match.attackNeutralMonster(UnitType.EIRA, 1));
        assertTrue(match.attackNeutralMonster(UnitType.MORGAT, 1));
        assertEquals(100L, match.getGold(UnitType.MORGAT));
        assertEquals(0L, match.getExperience(UnitType.MORGAT));
        assertEquals(0L, match.getGold(UnitType.EIRA));
        assertEquals(0L, match.getExperience(UnitType.EIRA));
    }

    @Test
    void appliesZoneDamageWhileCharacterMoves() {
        Match match = createFinalMatch();
        double bossHp = match.getCurrentHp(UnitType.MORGAT);

        advanceFinalTick(match, 0, 30_000);
        assertTrue(match.move(UnitType.MORGAT, 0, 2));
        advanceFinalTick(match, 0.25, 30_250);

        assertEquals(5.75, match.getPosition(UnitType.MORGAT).getColumn());
        assertEquals(bossHp * 0.98, match.getCurrentHp(UnitType.MORGAT), HP_DELTA);
    }

    @Test
    void delayedTickStopsDamageAndShrinkingAtVictory() {
        Match match = createFinalMatch();
        assertTrue(match.removeCharacter(UnitType.LYRA));
        assertTrue(match.removeCharacter(UnitType.EIRA));
        double bossHp = match.getCurrentHp(UnitType.MORGAT);
        double kaelHp = match.getCurrentHp(UnitType.KAEL);

        assertTrue(match.move(UnitType.KAEL, 0, 3));
        advanceFinalTick(match, 3, 30_375);
        advanceFinalTick(match, 0, 42_250);
        assertEquals(bossHp * 0.02, match.getCurrentHp(UnitType.MORGAT), HP_DELTA);
        assertEquals(kaelHp * 0.05, match.getCurrentHp(UnitType.KAEL), HP_DELTA);

        advanceFinalTick(match, 0, 61_000);
        assertEquals(MatchResult.HEROES_WIN, match.getResult());
        assertTrue(match.getCurrentHp(UnitType.KAEL) > 0);
        assertEquals(2, match.getSafeZoneInset());

        advanceFinalTick(match, 0, 90_000);
        assertEquals(2, match.getSafeZoneInset());
    }

    private void advanceFinalTick(Match match, double stepDistance, long elapsedMillis) {
        match.advanceTick(stepDistance, (FINAL_START_MILLIS + elapsedMillis) * NANOS_PER_MILLISECOND);
    }

    private Match createFinalMatch() {
        boolean open = true;
        GameMap map = new GameMap(new boolean[][]{
                {open, open, open, open, open, open, open, open},
                {open, open, open, open, open, open, open, open},
                {open, open, open, open, open, open, open, open},
                {open, open, open, open, open, open, open, open},
                {open, open, open, open, open, open, open, open},
                {open, open, open, open, open, open, open, open},
                {open, open, open, open, open, open, open, open},
                {open, open, open, open, open, open, open, open}
        });
        Map<UnitType, PlayerPosition> startPositions = new HashMap<>();
        startPositions.put(UnitType.KAEL, new PlayerPosition(3, 3));
        startPositions.put(UnitType.LYRA, new PlayerPosition(3, 4));
        startPositions.put(UnitType.EIRA, new PlayerPosition(4, 3));
        startPositions.put(UnitType.MORGAT, new PlayerPosition(0, 6));

        Match match = new Match(map, startPositions, new UnitBalance(), new BasicAttack(ATTACK_DAMAGE, 1), Integer.MAX_VALUE);
        match.advanceTick(0, 0);
        match.advanceTick(0, DEVELOPMENT_END_MILLIS * NANOS_PER_MILLISECOND);
        advanceFinalTick(match, 0, 0);
        assertEquals(MatchPhase.FINAL, match.getPhase());
        return match;
    }

    private Match createMatch() {
        return createMatch(new BasicAttack(ATTACK_DAMAGE, 1), List.of());
    }

    private Match createMatch(BasicAttack attack, List<PlayerPosition> campPositions) {
        GameMap map = new GameMap(new boolean[][]{
                {true, true, true},
                {true, true, true}
        });
        Map<UnitType, PlayerPosition> startPositions = new HashMap<>();
        startPositions.put(UnitType.KAEL, new PlayerPosition(0, 0));
        startPositions.put(UnitType.LYRA, new PlayerPosition(1, 1));
        startPositions.put(UnitType.EIRA, new PlayerPosition(1, 2));
        startPositions.put(UnitType.MORGAT, new PlayerPosition(0, 1));

        return new Match(map, startPositions, new UnitBalance(), attack, Integer.MAX_VALUE,
                map, startPositions, campPositions);
    }
}
