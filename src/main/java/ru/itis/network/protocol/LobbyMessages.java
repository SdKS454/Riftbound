package ru.itis.network.protocol;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import ru.itis.game.UnitType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

public final class LobbyMessages {

    private static final int MATCH_PLAYER_COUNT = 4;

    // .enable включает проверку, которая смотрит, что после первого Json значения остались только пробелы
    // то есть можно было бы вручную все обработать, но мы все сократили до одной команды, благо такой механизм уже есть
    // настройка нужна потому что в протоколе у нас один Messsage содержит одно json значение
    private final ObjectMapper mapper = new ObjectMapper()
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);

    public Message createJoinRequest(String name) {

        if (name == null) {
            throw new IllegalArgumentException("Name is required");
        }

        ObjectNode body = mapper.createObjectNode();
        body.put("name", name);

        return new Message(MessageType.JOIN_REQUEST, body.toString());
    }

    public Message createLobbyState(List<String> players) {
        ObjectNode body = createLobbyStateBody(players);
        return new Message(MessageType.LOBBY_STATE, body.toString());
    }

    public Message createLobbyState(List<String> players, Map<String, UnitType> selectedCharacters) {
        return createStateMessage(MessageType.LOBBY_STATE, players, selectedCharacters);
    }

    public Message createMatchStarted(List<String> players, Map<String, UnitType> selectedCharacters) {
        validateMatchAssignments(players, selectedCharacters);
        return createStateMessage(MessageType.MATCH_STARTED, players, selectedCharacters);
    }

    public Message createJoinRejected(String reason) {
        return createRejection(MessageType.JOIN_REJECTED, reason);
    }

    public Message createCharacterSelection(UnitType character) {

        if (character == null) {
            throw new IllegalArgumentException("Character is required");
        }

        ObjectNode body = mapper.createObjectNode();
        body.put("character", character.name());

        return new Message(MessageType.SELECT_CHARACTER, body.toString());
    }

    public Message createCharacterSelectionRejected(String reason) {
        return createRejection(MessageType.CHARACTER_SELECTION_REJECTED, reason);
    }

    public Message createCancelCharacterSelection() {
        return new Message(MessageType.CANCEL_CHARACTER_SELECTION, "{}");
    }

    public String readName(Message message) {
        return readText(readBody(message, MessageType.JOIN_REQUEST).path("name"), "name");
    }

    public List<String> readPlayers(Message message) {
        return readPlayerNames(readBody(message, MessageType.LOBBY_STATE));
    }

    public String readReason(Message message) {
        return readText(readBody(message, MessageType.JOIN_REJECTED).path("reason"), "reason");
    }

    public UnitType readSelectedCharacter(Message message) {
        return readCharacter(readBody(message, MessageType.SELECT_CHARACTER).path("character"), "character");
    }

    public String readCharacterSelectionRejection(Message message) {
        JsonNode body = readBody(message, MessageType.CHARACTER_SELECTION_REJECTED);
        return readText(body.path("reason"), "reason");
    }

    public void validateCancelCharacterSelection(Message message) {
        if (message == null) {
            throw new IllegalArgumentException("Message is required");
        }

        JsonNode body = readBody(message, MessageType.CANCEL_CHARACTER_SELECTION);
        if (body == null || !body.isObject() || body.size() != 0) {
            throw new IllegalArgumentException("Character selection cancellation must contain an empty object");
        }
    }

    public Map<String, UnitType> readSelectedCharacters(Message message) {
        JsonNode body = readBody(message, MessageType.LOBBY_STATE);
        return readCharacterSelections(body, readPlayerNames(body));
    }

    public Map<String, UnitType> readMatchCharacters(Message message) {
        JsonNode body = readBody(message, MessageType.MATCH_STARTED);
        List<String> players = readPlayerNames(body);
        Map<String, UnitType> selectedCharacters = readCharacterSelections(body, players);
        validateMatchAssignments(players, selectedCharacters);
        return selectedCharacters;
    }

    private Message createStateMessage(MessageType type, List<String> players,
                                       Map<String, UnitType> selectedCharacters) {
        if (selectedCharacters == null) {
            throw new IllegalArgumentException("Character selections are required");
        }

        ObjectNode body = createLobbyStateBody(players);
        ObjectNode characters = body.putObject("characters");

        for (Map.Entry<String, UnitType> selection : selectedCharacters.entrySet()) {
            String player = selection.getKey();
            UnitType character = selection.getValue();
            if (player == null || character == null || !players.contains(player)) {
                throw new IllegalArgumentException("Invalid character selection");
            }
            characters.put(player, character.name());
        }

        return new Message(type, body.toString());
    }

    private Map<String, UnitType> readCharacterSelections(JsonNode body, List<String> players) {
        JsonNode characters = body.get("characters");
        Map<String, UnitType> selections = new HashMap<>();

        if (characters == null) {
            return selections;
        }

        if (!characters.isObject()) {
            throw new IllegalArgumentException("characters must be an object");
        }

        for (String player : players) {
            JsonNode character = characters.get(player);
            if (character != null) {
                selections.put(player, readCharacter(character, "characters"));
            }
        }

        if (selections.size() != characters.size()) {
            throw new IllegalArgumentException("Character selection refers to an unknown player");
        }

        return selections;
    }

    private void validateMatchAssignments(List<String> players, Map<String, UnitType> selectedCharacters) {
        if (players == null || selectedCharacters == null
                || players.size() != MATCH_PLAYER_COUNT || selectedCharacters.size() != MATCH_PLAYER_COUNT) {
            throw new IllegalArgumentException("Match must have four players with selected characters");
        }

        for (String player : players) {
            if (player == null || player.trim().isEmpty() || selectedCharacters.get(player) == null) {
                throw new IllegalArgumentException("Each match player must have a selected character");
            }
        }

        if (new HashSet<>(selectedCharacters.values()).size() != MATCH_PLAYER_COUNT) {
            throw new IllegalArgumentException("Match characters must be distinct");
        }
    }

    private ObjectNode createLobbyStateBody(List<String> players) {

        if (players == null) {
            throw new IllegalArgumentException("Players are required");
        }

        ObjectNode body = mapper.createObjectNode();
        ArrayNode names = body.putArray("players");

        for (String player : players) {

            if (player == null) {
                throw new IllegalArgumentException("Player name is required");
            }

            names.add(player);
        }

        return body;
    }

    private Message createRejection(MessageType type, String reason) {

        if (reason == null) {
            throw new IllegalArgumentException("Reason is required");
        }

        ObjectNode body = mapper.createObjectNode();
        body.put("reason", reason);

        return new Message(type, body.toString());
    }

    private List<String> readPlayerNames(JsonNode body) {

        JsonNode names = body.path("players");

        if (!names.isArray()) {
            throw new IllegalArgumentException("players must be an array");
        }

        List<String> players = new ArrayList<>();

        for (JsonNode name : names) {
            players.add(readText(name, "players"));
        }

        return players;
    }

    private UnitType readCharacter(JsonNode node, String field) {
        String code = readText(node, field);
        for (UnitType character : UnitType.values()) {
            if (character.name().equals(code)) {
                return character;
            }
        }
        throw new IllegalArgumentException("Unknown character " + code);
    }

    private JsonNode readBody(Message message, MessageType expectedType) {

        if (message.getType() != expectedType) {
            throw new IllegalArgumentException("Expected message type " + expectedType);
        }

        try {
            return mapper.readTree(message.getJson());
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("Invalid message JSON", exception);
        }
    }

    private String readText(JsonNode node, String field) {

        if (!node.isTextual()) {
            throw new IllegalArgumentException(field + " must contain text");
        }

        return node.textValue();
    }
}
