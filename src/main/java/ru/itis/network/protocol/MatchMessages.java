package ru.itis.network.protocol;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import ru.itis.game.*;

import java.util.*;

public final class MatchMessages {

    public static final String HEALTH_UPGRADE = "HEALTH";
    public static final String DAMAGE_UPGRADE = "DAMAGE";

    private final ObjectMapper mapper = new ObjectMapper()
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);

    public Message createMoveRequest(int row, int column, MatchPhase phase) {
        return createCellRequest(MessageType.MOVE_REQUEST, row, column, phase);
    }

    public Message createShadowStepRequest(int row, int column, MatchPhase phase) {
        return createCellRequest(MessageType.SHADOW_STEP_REQUEST, row, column, phase);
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

    public Message createCrushingBlowRequest(MatchPhase phase) {
        return new Message(MessageType.CRUSHING_BLOW_REQUEST, createRequestBody(phase).toString());
    }

    public Message createTyrantStrideRequest(MatchPhase phase) {
        return new Message(MessageType.TYRANT_STRIDE_REQUEST, createRequestBody(phase).toString());
    }

    public Message createIceSealRequest(Integer monsterIndex, MatchPhase phase) {
        ObjectNode body = createRequestBody(phase);
        if (monsterIndex == null) {
            body.put("target", UnitType.MORGAT.name());
        } else {
            if (monsterIndex < 0) {
                throw new IllegalArgumentException("Monster index must be non-negative");
            }
            body.put("monsterIndex", monsterIndex.intValue());
        }
        return new Message(MessageType.ICE_SEAL_REQUEST, body.toString());
    }

    public Message createBuyUpgradeRequest(String upgrade, MatchPhase phase) {
        checkUpgrade(upgrade);
        ObjectNode body = createRequestBody(phase);
        body.put("upgrade", upgrade);
        return new Message(MessageType.BUY_UPGRADE_REQUEST, body.toString());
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
        if (state.getTyrantStrideCooldownSeconds() > 0) {
            body.put("tyrantStrideCooldownSeconds", state.getTyrantStrideCooldownSeconds());
        }
        if (state.isTyrantStrideActive()) {
            body.put("tyrantStrideActive", true);
        }
        ObjectNode characters = body.putObject("characters");

        for (UnitType character : UnitType.values()) {
            if (!state.hasCharacter(character)) {
                continue;
            }
            PlayerPosition position = state.getPosition(character);
            ObjectNode characterState = characters.putObject(character.name());
            characterState.put("row", position.row());
            characterState.put("column", position.column());
            characterState.put("hp", state.getCurrentHp(character));
            characterState.put("mana", state.getMana(character));
            PlayerProgressState progress = state.getPlayerProgress(character);
            characterState.put("gold", progress.gold());
            characterState.put("experience", progress.experience());
            int respawnSeconds = state.getRemainingRespawnSeconds(character);
            if (respawnSeconds > 0) {
                characterState.put("respawnSeconds", respawnSeconds);
            }
            int cooldownSeconds = state.getRemainingAbilityCooldownSeconds(character);
            if (cooldownSeconds > 0) {
                characterState.put("abilityCooldownSeconds", cooldownSeconds);
            }
        }

        writeNeutralMonsterStates(body, state.getNeutralMonsterStates());
        writeGoldenRiftState(body, state);
        state.getIceSealTargetPosition().ifPresent(position -> writeEffectPosition(body.putObject("iceSealTarget"), position));
        writeAttacks(body, state.getRecentAttacks());
        return new Message(MessageType.MATCH_STATE, body.toString());

    }

    public PlayerPosition readMoveTarget(Message message) {
        return readCellTarget(message, MessageType.MOVE_REQUEST);
    }

    public PlayerPosition readShadowStepTarget(Message message) {
        return readCellTarget(message, MessageType.SHADOW_STEP_REQUEST);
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

    public Optional<Integer> readIceSealMonsterIndex(Message message) {
        JsonNode body = readBody(message, MessageType.ICE_SEAL_REQUEST);
        if (body.size() != 2 || !body.has("phase")) {
            throw new IllegalArgumentException("An ice seal request must contain the match phase and one target");
        }

        JsonNode monsterIndex = body.get("monsterIndex");
        if (monsterIndex != null) {
            return Optional.of(readNonNegativeInt(monsterIndex, "monsterIndex"));
        }
        if (!UnitType.MORGAT.name().equals(body.path("target").textValue())) {
            throw new IllegalArgumentException("Ice seal target must be Morgat or a neutral monster");
        }
        return Optional.empty();
    }

    public String readBuyUpgrade(Message message) {
        JsonNode body = readBody(message, MessageType.BUY_UPGRADE_REQUEST);
        if (body.size() != 2 || !body.has("phase")) {
            throw new IllegalArgumentException("An upgrade request must contain only the match phase and upgrade");
        }

        String upgrade = body.path("upgrade").textValue();
        checkUpgrade(upgrade);
        return upgrade;
    }

    public MatchPhase readRequestPhase(Message message) {
        if (message == null) {
            throw new IllegalArgumentException("Match request is required");
        }
        MessageType type = message.type();
        boolean phaseOnlyRequest = type == MessageType.CIRCULAR_STRIKE_REQUEST || type == MessageType.CRUSHING_BLOW_REQUEST
                || type == MessageType.TYRANT_STRIDE_REQUEST;
        if (type != MessageType.MOVE_REQUEST && type != MessageType.ATTACK_REQUEST && type != MessageType.SHADOW_STEP_REQUEST
                && !phaseOnlyRequest && type != MessageType.BUY_UPGRADE_REQUEST && type != MessageType.ICE_SEAL_REQUEST) {
            throw new IllegalArgumentException("Unexpected match request type " + type);
        }

        JsonNode body = readBody(message, type);
        if (phaseOnlyRequest && body.size() != 1) {
            throw new IllegalArgumentException(type + " must contain only the match phase");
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
        Map<UnitType, Integer> remainingAbilityCooldownSeconds = new HashMap<>();
        Map<UnitType, Integer> mana = new HashMap<>();
        Map<UnitType, PlayerProgressState> playerProgress = new HashMap<>();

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
            JsonNode manaValue = characterState.get("mana");
            if (manaValue != null) {
                mana.put(character, readNonNegativeInt(manaValue, "mana"));
            }
            JsonNode respawnSeconds = characterState.get("respawnSeconds");
            remainingRespawnSeconds.put(character,
                    respawnSeconds == null ? 0 : readNonNegativeInt(respawnSeconds, "respawnSeconds"));
            JsonNode cooldownSeconds = characterState.get("abilityCooldownSeconds");
            if (cooldownSeconds != null) {
                remainingAbilityCooldownSeconds.put(character, readNonNegativeInt(cooldownSeconds, "abilityCooldownSeconds"));
            }
            long gold = readOptionalNonNegativeLong(characterState, "gold");
            long experience = readOptionalNonNegativeLong(characterState, "experience");
            playerProgress.put(character, new PlayerProgressState(gold, experience));
        }
        if (positions.size() != characters.size()) {
            throw new IllegalArgumentException("Match state contains an unknown character");
        }

        List<NeutralMonsterState> neutralMonsterStates = readNeutralMonsterStates(body.get("neutralMonsters"));
        JsonNode rift = body.get("goldenRift");
        PlayerPosition riftPosition = null;
        int riftProgressPercent = 0;
        if (rift != null) {
            if (!rift.isObject()) {
                throw new IllegalArgumentException("Expected an object with the golden rift state");
            }
            int row = readNonNegativeInt(rift.path("row"), "goldenRift.row");
            int column = readNonNegativeInt(rift.path("column"), "goldenRift.column");
            JsonNode progress = rift.path("progressPercent");
            if (!progress.isIntegralNumber() || !progress.canConvertToInt()) {
                throw new IllegalArgumentException("Expected an int for goldenRift.progressPercent");
            }
            riftPosition = new PlayerPosition(row, column);
            riftProgressPercent = progress.intValue();
        }
        JsonNode strideCooldown = body.get("tyrantStrideCooldownSeconds");
        int strideCooldownSeconds = strideCooldown == null ? 0 : readNonNegativeInt(strideCooldown, "tyrantStrideCooldownSeconds");
        JsonNode strideActive = body.get("tyrantStrideActive");
        if (strideActive != null && !strideActive.isBoolean()) {
            throw new IllegalArgumentException("Tyrant stride status must be boolean");
        }
        return new MatchState(positions, currentHp, remainingRespawnSeconds, neutralMonsterStates, playerProgress,
                remainingAbilityCooldownSeconds, riftPosition, riftProgressPercent, phase, remainingPhaseSeconds,
                safeZoneInset, result, readEffectPosition(body.get("iceSealTarget"), "iceSealTarget"),
                readAttacks(body, positions), mana, strideCooldownSeconds,
                strideActive != null && strideActive.booleanValue());
    }

    private void writeAttacks(ObjectNode body, List<AttackEvent> attacks) {
        if (attacks.isEmpty()) {
            return;
        }
        ArrayNode array = body.putArray("attacks");
        for (AttackEvent event : attacks) {
            ObjectNode attack = array.addObject();
            attack.put("number", event.getNumber());
            event.getAttacker().ifPresent(attacker -> attack.put("attacker", attacker.name()));
            writeEffectPosition(attack.putObject("origin"), event.getOrigin());
            writeEffectPosition(attack.putObject("target"), event.getTarget());
        }
    }

    private List<AttackEvent> readAttacks(JsonNode body, Map<UnitType, PlayerPosition> positions) {
        JsonNode array = body.get("attacks");
        if (array == null) {
            return readLegacyLyraShot(body.get("lyraShot"), positions);
        }
        if (!array.isArray()) {
            throw new IllegalArgumentException("Expected an array of attacks");
        }
        List<AttackEvent> attacks = new ArrayList<>();
        for (JsonNode attack : array) {
            int number = readNonNegativeInt(attack.path("number"), "attack.number");
            UnitType attacker = readAttackEventCharacter(attack.get("attacker"));
            PlayerPosition origin = readEffectPosition(attack.get("origin"), "attack.origin");
            PlayerPosition target = readEffectPosition(attack.get("target"), "attack.target");
            attacks.add(new AttackEvent(number, attacker, origin, target));
        }
        return attacks;
    }

    private UnitType readAttackEventCharacter(JsonNode attacker) {
        if (attacker == null) {
            return null;
        }
        if (!attacker.isTextual()) {
            throw new IllegalArgumentException("Expected a character name for the attacker");
        }
        return UnitType.valueOf(attacker.textValue());
    }

    private List<AttackEvent> readLegacyLyraShot(JsonNode shot, Map<UnitType, PlayerPosition> positions) {
        if (shot == null) {
            return List.of();
        }
        PlayerPosition target = readEffectPosition(shot, "lyraShot");
        PlayerPosition origin = readEffectPosition(shot.get("origin"), "lyraShot.origin");
        if (origin == null) {
            origin = positions.getOrDefault(UnitType.LYRA, target);
        }
        int number = readNonNegativeInt(shot.path("number"), "lyraShot.number");
        return List.of(new AttackEvent(number, UnitType.LYRA, origin, target));
    }

    private void writeEffectPosition(ObjectNode target, PlayerPosition position) {
        target.put("row", position.row());
        target.put("column", position.column());
    }

    private PlayerPosition readEffectPosition(JsonNode target, String field) {
        if (target == null) {
            return null;
        }
        double row = readNumber(target.path("row"), field + ".row");
        double column = readNumber(target.path("column"), field + ".column");
        return new PlayerPosition(row, column);
    }

    private void writeGoldenRiftState(ObjectNode body, MatchState state) {
        PlayerPosition position = state.getGoldenRiftPosition().orElse(null);
        if (position == null) {
            return;
        }

        ObjectNode rift = body.putObject("goldenRift");
        rift.put("row", (int) position.row());
        rift.put("column", (int) position.column());
        rift.put("progressPercent", state.getGoldenRiftProgressPercent());
    }

    private void writeNeutralMonsterStates(ObjectNode body, List<NeutralMonsterState> states) {
        if (states.isEmpty()) {
            return;
        }

        ArrayNode monsters = body.putArray("neutralMonsters");
        for (NeutralMonsterState state : states) {
            PlayerPosition position = state.position();
            ObjectNode monster = monsters.addObject();
            monster.put("row", position.row());
            monster.put("column", position.column());
            monster.put("hp", state.currentHp());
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

    private Message createCellRequest(MessageType type, int row, int column, MatchPhase phase) {
        if (row < 0 || column < 0) {
            throw new IllegalArgumentException("Cell coordinates must be non-negative");
        }

        ObjectNode body = createRequestBody(phase);
        body.put("row", row);
        body.put("column", column);
        return new Message(type, body.toString());
    }

    private PlayerPosition readCellTarget(Message message, MessageType type) {
        JsonNode body = readBody(message, type);
        int row = readNonNegativeInt(body.path("row"), "row");
        int column = readNonNegativeInt(body.path("column"), "column");
        return new PlayerPosition(row, column);
    }

    private JsonNode readAttackBody(Message message) {
        JsonNode body = readBody(message, MessageType.ATTACK_REQUEST);
        if (body.get("target") != null && body.get("monsterIndex") != null) {
            throw new IllegalArgumentException("An attack request must contain only one target");
        }
        return body;
    }

    private void checkUpgrade(String upgrade) {
        if (!HEALTH_UPGRADE.equals(upgrade) && !DAMAGE_UPGRADE.equals(upgrade)) {
            throw new IllegalArgumentException("Expected a health or damage upgrade");
        }
    }

    private int readNonNegativeInt(JsonNode node, String field) {

        if (!node.isIntegralNumber() || !node.canConvertToInt() || node.intValue() < 0) {
            throw new IllegalArgumentException("Expected a non-negative int for " + field);
        }

        return node.intValue();
    }

    private long readOptionalNonNegativeLong(JsonNode object, String field) {
        JsonNode node = object.get(field);
        if (node == null) {
            return 0;
        }
        if (!node.isIntegralNumber() || !node.canConvertToLong() || node.longValue() < 0) {
            throw new IllegalArgumentException("Expected a non-negative long for " + field);
        }

        return node.longValue();
    }

    private double readNumber(JsonNode node, String field) {

        if (!node.isNumber()) {
            throw new IllegalArgumentException("Expected a number for " + field);
        }

        return node.doubleValue();
    }

    private JsonNode readBody(Message message, MessageType expectedType) {

        if (message == null || message.type() != expectedType) {
            throw new IllegalArgumentException("Expected message type " + expectedType);
        }

        try {
            JsonNode body = mapper.readTree(message.json());
            if (body == null || !body.isObject()) {
                throw new IllegalArgumentException("Expected a JSON object");
            }
            return body;
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("Invalid match message JSON", exception);
        }
    }
}
