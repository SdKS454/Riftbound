package ru.itis.network.protocol;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import ru.itis.game.MatchPhase;
import ru.itis.game.MatchResult;
import ru.itis.game.MatchState;
import ru.itis.game.NeutralMonsterState;
import ru.itis.game.PlayerPosition;
import ru.itis.game.UnitType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class MatchMessages {

    private final ObjectMapper mapper = new ObjectMapper()
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);

    public Message createMoveRequest(int row, int column, MatchPhase phase) {

        if (row < 0 || column < 0) {
            throw new IllegalArgumentException("Cell coordinates must be non-negative");
        }

        ObjectNode body = createRequestBody(phase);
        body.put("row", row);
        body.put("column", column);

        return new Message(MessageType.MOVE_REQUEST, body.toString());

    }

    public Message createAttackRequest(UnitType target, MatchPhase phase) {

        if (target == null) {
            throw new IllegalArgumentException("Attack target is required");
        }

        ObjectNode body = createRequestBody(phase);
        body.put("target", target.name());

        return new Message(MessageType.ATTACK_REQUEST, body.toString());

    }

    public Message createNeutralMonsterAttackRequest(int monsterIndex, MatchPhase phase) {
        if (monsterIndex < 0) {
            throw new IllegalArgumentException("Neutral monster index must be non-negative");
        }

        ObjectNode body = createRequestBody(phase);
        body.put("monsterIndex", monsterIndex);
        return new Message(MessageType.ATTACK_REQUEST, body.toString());
    }

    public Message createCircularStrikeRequest(MatchPhase phase) {
        return new Message(MessageType.CIRCULAR_STRIKE_REQUEST, createRequestBody(phase).toString());
    }

    public Message createMatchState(MatchState state) {

        if (state == null) {
            throw new IllegalArgumentException("Match state is required");
        }

        ObjectNode body = mapper.createObjectNode();
        body.put("phase", state.getPhase().name());
        body.put("remainingPhaseSeconds", state.getRemainingPhaseSeconds());
        body.put("safeZoneInset", state.getSafeZoneInset());
        body.put("result", state.getResult().name());
        ObjectNode characters = body.putObject("characters");

        for (UnitType character : UnitType.values()) {
            if (!state.hasCharacter(character)) {
                continue;
            }
            PlayerPosition position = state.getPosition(character);
            ObjectNode characterState = characters.putObject(character.name());
            characterState.put("row", position.getRow());
            characterState.put("column", position.getColumn());
            characterState.put("hp", state.getCurrentHp(character));
            int respawnSeconds = state.getRemainingRespawnSeconds(character);
            if (respawnSeconds > 0) {
                characterState.put("respawnSeconds", respawnSeconds);
            }
        }

        writeNeutralMonsterStates(body, state.getNeutralMonsterStates());
        return new Message(MessageType.MATCH_STATE, body.toString());

    }

    public PlayerPosition readMoveTarget(Message message) {

        JsonNode body = readBody(message, MessageType.MOVE_REQUEST);

        int row = readNonNegativeInt(body.path("row"), "row");
        int column = readNonNegativeInt(body.path("column"), "column");

        return new PlayerPosition(row, column);

    }

    public UnitType readAttackTarget(Message message) {

        JsonNode target = readAttackBody(message).path("target");

        if (!target.isTextual()) {
            throw new IllegalArgumentException("Attack target must be a character name");
        }

        String code = target.textValue();
        for (UnitType character : UnitType.values()) {
            if (character.name().equals(code)) {
                return character;
            }
        }

        throw new IllegalArgumentException("Unknown attack target " + code);

    }

    public Optional<Integer> readNeutralMonsterIndex(Message message) {
        JsonNode monsterIndex = readAttackBody(message).get("monsterIndex");
        if (monsterIndex == null) {
            return Optional.empty();
        }
        return Optional.of(readNonNegativeInt(monsterIndex, "monsterIndex"));
    }

    public MatchPhase readRequestPhase(Message message) {
        if (message == null) {
            throw new IllegalArgumentException("Match request is required");
        }
        MessageType type = message.getType();
        if (type != MessageType.MOVE_REQUEST && type != MessageType.ATTACK_REQUEST
                && type != MessageType.CIRCULAR_STRIKE_REQUEST) {
            throw new IllegalArgumentException("Unexpected match request type " + type);
        }

        JsonNode body = readBody(message, type);
        if (type == MessageType.CIRCULAR_STRIKE_REQUEST && body.size() != 1) {
            throw new IllegalArgumentException("Circular strike request must contain only the match phase");
        }
        return readMatchPhase(body.path("phase"));
    }

    public MatchState readMatchState(Message message) {

        JsonNode body = readBody(message, MessageType.MATCH_STATE);
        MatchPhase phase = readMatchPhase(body.path("phase"));
        int remainingPhaseSeconds = readNonNegativeInt(body.path("remainingPhaseSeconds"), "remainingPhaseSeconds");
        int safeZoneInset = readNonNegativeInt(body.path("safeZoneInset"), "safeZoneInset");
        MatchResult result = readMatchResult(body.path("result"));
        JsonNode characters = body.path("characters");
        if (!characters.isObject() || characters.size() == 0) {
            throw new IllegalArgumentException("Expected a non-empty object with character states");
        }

        Map<UnitType, PlayerPosition> positions = new HashMap<>();
        Map<UnitType, Double> currentHp = new HashMap<>();
        Map<UnitType, Integer> remainingRespawnSeconds = new HashMap<>();

        for (UnitType character : UnitType.values()) {
            JsonNode characterState = characters.get(character.name());
            if (characterState == null) {
                continue;
            }

            if (!characterState.isObject()) {
                throw new IllegalArgumentException("Expected an object for " + character);
            }

            double row = readNumber(characterState.path("row"), "row");
            double column = readNumber(characterState.path("column"), "column");

            positions.put(character, new PlayerPosition(row, column));
            currentHp.put(character, readNumber(characterState.path("hp"), "hp"));
            JsonNode respawnSeconds = characterState.get("respawnSeconds");
            remainingRespawnSeconds.put(character,
                    respawnSeconds == null ? 0 : readNonNegativeInt(respawnSeconds, "respawnSeconds"));
        }
        if (positions.size() != characters.size()) {
            throw new IllegalArgumentException("Match state contains an unknown character");
        }

        List<NeutralMonsterState> neutralMonsterStates = readNeutralMonsterStates(body.get("neutralMonsters"));
        return new MatchState(positions, currentHp, remainingRespawnSeconds, neutralMonsterStates,
                phase, remainingPhaseSeconds, safeZoneInset, result);
    }

    private void writeNeutralMonsterStates(ObjectNode body, List<NeutralMonsterState> states) {
        if (states.isEmpty()) {
            return;
        }

        ArrayNode monsters = body.putArray("neutralMonsters");
        for (NeutralMonsterState state : states) {
            PlayerPosition position = state.getPosition();
            ObjectNode monster = monsters.addObject();
            monster.put("row", position.getRow());
            monster.put("column", position.getColumn());
            monster.put("hp", state.getCurrentHp());
        }
    }

    private List<NeutralMonsterState> readNeutralMonsterStates(JsonNode monsters) {
        if (monsters == null) {
            return List.of();
        }
        if (!monsters.isArray()) {
            throw new IllegalArgumentException("Expected an array with neutral monster states");
        }

        List<NeutralMonsterState> states = new ArrayList<>();
        for (JsonNode monster : monsters) {
            if (!monster.isObject()) {
                throw new IllegalArgumentException("Expected an object with a neutral monster state");
            }
            double row = readNumber(monster.path("row"), "row");
            double column = readNumber(monster.path("column"), "column");
            double hp = readNumber(monster.path("hp"), "hp");
            states.add(new NeutralMonsterState(new PlayerPosition(row, column), hp));
        }
        return states;
    }

    private MatchPhase readMatchPhase(JsonNode node) {
        if (node.isTextual()) {
            for (MatchPhase phase : MatchPhase.values()) {
                if (phase.name().equals(node.textValue())) {
                    return phase;
                }
            }
        }
        throw new IllegalArgumentException("Expected a valid match phase");
    }

    private MatchResult readMatchResult(JsonNode node) {
        if (node.isTextual()) {
            for (MatchResult result : MatchResult.values()) {
                if (result.name().equals(node.textValue())) {
                    return result;
                }
            }
        }
        throw new IllegalArgumentException("Expected a valid match result");
    }

    private ObjectNode createRequestBody(MatchPhase phase) {
        if (phase == null) {
            throw new IllegalArgumentException("Match phase is required");
        }

        ObjectNode body = mapper.createObjectNode();
        body.put("phase", phase.name());
        return body;
    }

    private JsonNode readAttackBody(Message message) {
        JsonNode body = readBody(message, MessageType.ATTACK_REQUEST);
        if (body.get("target") != null && body.get("monsterIndex") != null) {
            throw new IllegalArgumentException("An attack request must contain only one target");
        }
        return body;
    }

    private int readNonNegativeInt(JsonNode node, String field) {

        if (!node.isIntegralNumber() || !node.canConvertToInt() || node.intValue() < 0) {
            throw new IllegalArgumentException("Expected a non-negative int for " + field);
        }

        return node.intValue();
    }

    private double readNumber(JsonNode node, String field) {

        if (!node.isNumber()) {
            throw new IllegalArgumentException("Expected a number for " + field);
        }

        return node.doubleValue();
    }

    private JsonNode readBody(Message message, MessageType expectedType) {

        if (message == null || message.getType() != expectedType) {
            throw new IllegalArgumentException("Expected message type " + expectedType);
        }

        try {
            JsonNode body = mapper.readTree(message.getJson());
            if (body == null || !body.isObject()) {
                throw new IllegalArgumentException("Expected a JSON object");
            }
            return body;
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("Invalid match message JSON", exception);
        }
    }
}
