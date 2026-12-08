package ru.itis.game;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

public class UnitBalance {

    private static final String BALANCE_RESOURCE = "/unit-balance.json";

    private final Map<UnitType, Double> maxHpByType;
    private final double kaelCircularStrikeDamage;
    private final double kaelCircularStrikeRadius;
    private final int lyraShadowStepMaxDistance;
    private final double eiraIceSealRange;
    private final double eiraIceSealSpeedMultiplier;
    private final int eiraIceSealDurationMillis;
    private final double morgatCrushingBlowDamage;
    private final double morgatCrushingBlowRadius;
    private final double morgatCrushingBlowSpeedMultiplier;
    private final int morgatCrushingBlowDurationMillis;
    private final int heroExperiencePerLevel;
    private final double normalMonsterMaxHp;
    private final double normalMonsterDetectionRange;
    private final double normalMonsterMaxDistanceFromCamp;
    private final double normalMonsterMovementSpeedMultiplier;
    private final double normalMonsterAttackDamage;
    private final double normalMonsterAttackRange;
    private final int normalMonsterAttackCooldownMillis;
    private final int normalMonsterExperienceReward;
    private final int normalMonsterGoldReward;

    public UnitBalance() {

        JsonNode root = loadBalance();
        maxHpByType = loadMaxHp(root);

        JsonNode circularStrike = root.path(UnitType.KAEL.name()).path("circularStrike");
        kaelCircularStrikeDamage = readNonNegative(circularStrike.path("damage"), "KAEL.circularStrike.damage");
        kaelCircularStrikeRadius = readNonNegative(circularStrike.path("radius"), "KAEL.circularStrike.radius");

        JsonNode shadowStep = root.path(UnitType.LYRA.name()).path("shadowStep");
        lyraShadowStepMaxDistance = readPositiveInt(shadowStep.path("maxDistance"), "LYRA.shadowStep.maxDistance");

        JsonNode iceSeal = root.path(UnitType.EIRA.name()).path("iceSeal");
        eiraIceSealRange = readNonNegative(iceSeal.path("range"), "EIRA.iceSeal.range");
        eiraIceSealSpeedMultiplier = readSlowMultiplier(
                iceSeal.path("speedMultiplier"), "EIRA.iceSeal.speedMultiplier"
        );
        eiraIceSealDurationMillis = readPositiveInt(iceSeal.path("durationMillis"), "EIRA.iceSeal.durationMillis");

        JsonNode crushingBlow = root.path(UnitType.MORGAT.name()).path("crushingBlow");
        morgatCrushingBlowDamage = readNonNegative(crushingBlow.path("damage"), "MORGAT.crushingBlow.damage");
        morgatCrushingBlowRadius = readNonNegative(crushingBlow.path("radius"), "MORGAT.crushingBlow.radius");
        morgatCrushingBlowSpeedMultiplier = readSlowMultiplier(
                crushingBlow.path("speedMultiplier"), "MORGAT.crushingBlow.speedMultiplier"
        );
        morgatCrushingBlowDurationMillis = readPositiveInt(
                crushingBlow.path("durationMillis"), "MORGAT.crushingBlow.durationMillis"
        );

        JsonNode heroProgression = root.path("HERO_PROGRESSION");
        heroExperiencePerLevel = readPositiveInt(
                heroProgression.path("experiencePerLevel"), "HERO_PROGRESSION.experiencePerLevel"
        );

        JsonNode normalMonster = root.path("NORMAL_MONSTER");
        normalMonsterMaxHp = readPositive(normalMonster.path("maxHp"), "NORMAL_MONSTER.maxHp");
        normalMonsterDetectionRange = readNonNegative(
                normalMonster.path("detectionRange"), "NORMAL_MONSTER.detectionRange"
        );
        normalMonsterMaxDistanceFromCamp = readPositive(
                normalMonster.path("maxDistanceFromCamp"), "NORMAL_MONSTER.maxDistanceFromCamp"
        );
        normalMonsterMovementSpeedMultiplier = readPositive(
                normalMonster.path("movementSpeedMultiplier"), "NORMAL_MONSTER.movementSpeedMultiplier"
        );
        normalMonsterAttackDamage = readNonNegative(normalMonster.path("attackDamage"), "NORMAL_MONSTER.attackDamage");
        normalMonsterAttackRange = readNonNegative(normalMonster.path("attackRange"), "NORMAL_MONSTER.attackRange");
        normalMonsterAttackCooldownMillis = readPositiveInt(
                normalMonster.path("attackCooldownMillis"), "NORMAL_MONSTER.attackCooldownMillis"
        );
        normalMonsterExperienceReward = readPositiveInt(
                normalMonster.path("experienceReward"), "NORMAL_MONSTER.experienceReward"
        );
        normalMonsterGoldReward = readPositiveInt(
                normalMonster.path("goldReward"), "NORMAL_MONSTER.goldReward"
        );
    }

    public double getMaxHp(UnitType type) {

        if (type == null) {
            throw new IllegalArgumentException("The unit type is required");
        }

        return maxHpByType.get(type);
    }

    public double getKaelCircularStrikeDamage() {
        return kaelCircularStrikeDamage;
    }

    public double getKaelCircularStrikeRadius() {
        return kaelCircularStrikeRadius;
    }

    public int getLyraShadowStepMaxDistance() {
        return lyraShadowStepMaxDistance;
    }

    public double getEiraIceSealRange() {
        return eiraIceSealRange;
    }

    public double getEiraIceSealSpeedMultiplier() {
        return eiraIceSealSpeedMultiplier;
    }

    public int getEiraIceSealDurationMillis() {
        return eiraIceSealDurationMillis;
    }

    public double getMorgatCrushingBlowDamage() {
        return morgatCrushingBlowDamage;
    }

    public double getMorgatCrushingBlowRadius() {
        return morgatCrushingBlowRadius;
    }

    public double getMorgatCrushingBlowSpeedMultiplier() {
        return morgatCrushingBlowSpeedMultiplier;
    }

    public int getMorgatCrushingBlowDurationMillis() {
        return morgatCrushingBlowDurationMillis;
    }

    public int getHeroExperiencePerLevel() {
        return heroExperiencePerLevel;
    }

    public double getNormalMonsterMaxHp() {
        return normalMonsterMaxHp;
    }

    public double getNormalMonsterDetectionRange() {
        return normalMonsterDetectionRange;
    }

    public double getNormalMonsterMaxDistanceFromCamp() {
        return normalMonsterMaxDistanceFromCamp;
    }

    public double getNormalMonsterMovementSpeedMultiplier() {
        return normalMonsterMovementSpeedMultiplier;
    }

    public double getNormalMonsterAttackDamage() {
        return normalMonsterAttackDamage;
    }

    public double getNormalMonsterAttackRange() {
        return normalMonsterAttackRange;
    }

    public int getNormalMonsterAttackCooldownMillis() {
        return normalMonsterAttackCooldownMillis;
    }

    public int getNormalMonsterExperienceReward() {
        return normalMonsterExperienceReward;
    }

    public int getNormalMonsterGoldReward() {
        return normalMonsterGoldReward;
    }

    private JsonNode loadBalance() {

        // Открываем байтовый поток, чтобы потом прочитать и достать всю нужную нам инфу из BALANCE_RESOURCE
        try (InputStream input = UnitBalance.class.getResourceAsStream(BALANCE_RESOURCE)) {

            if (input == null) {
                throw new IllegalStateException("Missing resource " + BALANCE_RESOURCE);
            }

            // Создаем ObjectMapper, в памяти через поток с помощью ObjectMapper строим дерево нашего файла, возвращаем корень дерева, через который можно добраться до любого дочернего узла
            JsonNode root = new ObjectMapper().readTree(input);

            if (root == null || !root.isObject()) {
                throw new IllegalStateException("Expected a JSON object in " + BALANCE_RESOURCE);
            }

            return root;

        } catch (IOException e) {
            throw new IllegalStateException("Could not read " + BALANCE_RESOURCE, e);
        }
    }

    private Map<UnitType, Double> loadMaxHp(JsonNode root) {

        Map<UnitType, Double> values = new HashMap<>();

        for (UnitType type : UnitType.values()) {
            values.put(type, readMaxHp(root, type));

        }
        return values;
    }

    private double readMaxHp(JsonNode root, UnitType type) {

        // Через корень идем сначала к узлу имени персонажа, а потом к его узлу с hp и достаем значение из этого узла
        // JsonNode - узел дерева, через него можно получить дочерние узлы, извлечь значение самого узла и тд, а из узлов можно получать значение дочерних узлов, у которых уже нет дочерних узлов(листики)
        JsonNode hpNode = root.path(type.name()).path("maxHp");

        double maxHp = hpNode.doubleValue();

        if (!hpNode.isNumber() || !Double.isFinite(maxHp) || maxHp <= 0) {
            throw new IllegalStateException("Expected positive and finite maxHp for " + type.name());
        }

        return maxHp;
    }

    private double readNonNegative(JsonNode node, String field) {

        double value = node.doubleValue();

        if (!node.isNumber() || !Double.isFinite(value) || value < 0) {
            throw new IllegalStateException("Expected a finite non-negative number for " + field);
        }

        return value;
    }

    private double readPositive(JsonNode node, String field) {

        double value = readNonNegative(node, field);

        if (value == 0) {
            throw new IllegalStateException("Expected a positive number for " + field);
        }

        return value;
    }

    private double readSlowMultiplier(JsonNode node, String field) {

        double value = readNonNegative(node, field);

        if (value == 0 || value >= 1) {
            throw new IllegalStateException("Expected a multiplier greater than 0 and less than 1 for " + field);
        }

        return value;
    }

    private int readPositiveInt(JsonNode node, String field) {

        int value = node.intValue();

        if (!node.isIntegralNumber() || !node.canConvertToInt() || value <= 0) {
            throw new IllegalStateException("Expected a positive int for " + field);
        }

        return value;
    }
}
