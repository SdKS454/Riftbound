package ru.itis.network.lobby;

import ru.itis.game.Match;
import ru.itis.game.MatchState;
import ru.itis.game.PlayerPosition;
import ru.itis.game.UnitType;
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
        MessageType type = request.getType();

        if (type == MessageType.MOVE_REQUEST) {
            PlayerPosition target = messages.readMoveTarget(request);
            return match.move(character, (int) target.getRow(), (int) target.getColumn());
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
        long nowNanos = System.nanoTime();

        for (UnitType character : characters.values()) {
            positions.put(character, match.getPosition(character));
            currentHp.put(character, match.getCurrentHp(character));
            remainingRespawnSeconds.put(character, match.getRemainingRespawnSeconds(character, nowNanos));
        }

        return messages.createMatchState(new MatchState(positions, currentHp, remainingRespawnSeconds,
                match.getNeutralMonsterStates(), match.getPhase(), match.getRemainingPhaseSeconds(),
                match.getSafeZoneInset(), match.getResult()));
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
