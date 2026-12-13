package ru.itis.network.lobby;

import ru.itis.game.*;
import ru.itis.network.protocol.MatchMessages;
import ru.itis.network.protocol.Message;
import ru.itis.network.protocol.MessageType;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

final class MatchSession {

    private final Match match;
    private final Map<String, UnitType> characters = new HashMap<>();
    private final MatchMessages messages = new MatchMessages();

    MatchSession(Match match, Map<String, UnitType> characters) {

        if (match == null || characters == null || characters.size() != UnitType.values().length) {
            throw new IllegalArgumentException("Match and four character assignments are required");
        }

        this.match = match;

        for (Map.Entry<String, UnitType> assignment : characters.entrySet()) {
            String name = assignment.getKey() == null ? "" : assignment.getKey().trim();
            UnitType character = assignment.getValue();
            if (name.isEmpty() || character == null || findPlayerName(name).isPresent()
                    || this.characters.containsValue(character)) {
                throw new IllegalArgumentException("Match player names and characters must be distinct");
            }

            this.characters.put(name, character);
        }
    }

    boolean handleRequest(String playerName, Message request) {

        String name = findPlayerName(playerName).orElse(null);

        if (name == null || request == null) {
            throw new IllegalArgumentException("Match player and request are required");
        }
        if (messages.readRequestPhase(request) != match.getPhase()) {
            return false;
        }

        UnitType character = characters.get(name);
        MessageType type = request.type();

        if (type == MessageType.MOVE_REQUEST) {
            PlayerPosition target = messages.readMoveTarget(request);
            return match.move(character, (int) target.row(), (int) target.column());
        }

        if (type == MessageType.ATTACK_REQUEST) {
            Optional<Integer> monsterIndex = messages.readNeutralMonsterIndex(request);
            if (monsterIndex.isPresent()) {
                return match.attackNeutralMonster(character, monsterIndex.get());
            }
            return match.attack(character, messages.readAttackTarget(request));
        }

        if (type == MessageType.CIRCULAR_STRIKE_REQUEST) {
            return match.useCircularStrike(character);
        }

        if (type == MessageType.CRUSHING_BLOW_REQUEST) {
            return match.useCrushingBlow(character);
        }

        if (type == MessageType.TYRANT_STRIDE_REQUEST) {
            return match.useTyrantStride(character);
        }

        if (type == MessageType.ICE_SEAL_REQUEST) {
            Optional<Integer> monsterIndex = messages.readIceSealMonsterIndex(request);
            if (monsterIndex.isPresent()) {
                return match.useIceSealOnMonster(character, monsterIndex.get());
            }
            return match.useIceSeal(character);
        }

        if (type == MessageType.SHADOW_STEP_REQUEST) {
            PlayerPosition target = messages.readShadowStepTarget(request);
            return match.useShadowStep(character, (int) target.row(), (int) target.column());
        }

        if (type == MessageType.BUY_UPGRADE_REQUEST) {
            String upgrade = messages.readBuyUpgrade(request);
            if (MatchMessages.HEALTH_UPGRADE.equals(upgrade)) {
                return match.buyHealthUpgrade(character);
            }
            return match.buyDamageUpgrade(character);
        }

        throw new IllegalArgumentException("Unexpected match request type " + type);
    }

    void removePlayer(String playerName) {
        String name = findPlayerName(playerName).orElse(null);
        if (name == null) {
            return;
        }

        UnitType character = characters.remove(name);
        match.removeCharacter(character);
    }

    void advanceMovement(double stepDistance) {
        match.advanceTick(stepDistance, System.nanoTime());
    }

    Message createStateMessage() {

        Map<UnitType, PlayerPosition> positions = new HashMap<>();
        Map<UnitType, Double> currentHp = new HashMap<>();
        Map<UnitType, Integer> remainingRespawnSeconds = new HashMap<>();
        Map<UnitType, Integer> remainingAbilityCooldownSeconds = new HashMap<>();
        Map<UnitType, Integer> mana = new HashMap<>();
        Map<UnitType, PlayerProgressState> playerProgress = new HashMap<>();
        long nowNanos = System.nanoTime();

        for (UnitType character : characters.values()) {
            positions.put(character, match.getPosition(character));
            currentHp.put(character, match.getCurrentHp(character));
            mana.put(character, match.getMana(character));
            remainingRespawnSeconds.put(character, match.getRemainingRespawnSeconds(character, nowNanos));
            if (character == UnitType.KAEL) {
                remainingAbilityCooldownSeconds.put(character, match.getRemainingCircularStrikeCooldownSeconds(nowNanos));
            } else if (character == UnitType.MORGAT) {
                remainingAbilityCooldownSeconds.put(character, match.getRemainingCrushingBlowCooldownSeconds(nowNanos));
            } else if (character == UnitType.EIRA) {
                remainingAbilityCooldownSeconds.put(character, match.getRemainingIceSealCooldownSeconds(nowNanos));
            } else if (character == UnitType.LYRA) {
                remainingAbilityCooldownSeconds.put(character, match.getRemainingShadowStepCooldownSeconds(nowNanos));
            }
            playerProgress.put(character, new PlayerProgressState(match.getGold(character), match.getExperience(character)));
        }

        return messages.createMatchState(new MatchState(positions, currentHp, remainingRespawnSeconds,
                match.getNeutralMonsterStates(), playerProgress, remainingAbilityCooldownSeconds,
                match.getGoldenRiftPosition().orElse(null), match.getGoldenRiftProgressPercent(), match.getPhase(),
                match.getRemainingPhaseSeconds(), match.getSafeZoneInset(), match.getResult(),
                match.getIceSealTargetPosition(nowNanos).orElse(null), match.getRecentAttacks(), mana,
                match.getRemainingTyrantStrideCooldownSeconds(nowNanos), match.isTyrantStrideActive(nowNanos)));
    }

    private Optional<String> findPlayerName(String playerName) {

        if (playerName == null) {
            return Optional.empty();
        }

        String name = playerName.trim();
        for (String registeredName : characters.keySet()) {
            if (registeredName.equalsIgnoreCase(name)) {
                return Optional.of(registeredName);
            }
        }

        return Optional.empty();
    }
}
