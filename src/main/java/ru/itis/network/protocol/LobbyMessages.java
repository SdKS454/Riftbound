package ru.itis.network.protocol;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.List;

public final class LobbyMessages {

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

        return new Message(MessageType.LOBBY_STATE, body.toString());
    }

    public Message createJoinRejected(String reason) {

        if (reason == null) {
            throw new IllegalArgumentException("Reason is required");
        }

        ObjectNode body = mapper.createObjectNode();
        body.put("reason", reason);

        return new Message(MessageType.JOIN_REJECTED, body.toString());
    }

    public String readName(Message message) {
        return readText(readBody(message, MessageType.JOIN_REQUEST).path("name"), "name");
    }

    public List<String> readPlayers(Message message) {

        JsonNode names = readBody(message, MessageType.LOBBY_STATE).path("players");

        if (!names.isArray()) {
            throw new IllegalArgumentException("players must be an array");
        }

        List<String> players = new ArrayList<>();
        for (JsonNode name : names) {
            players.add(readText(name, "players"));
        }

        return players;
    }

    public String readReason(Message message) {
        return readText(readBody(message, MessageType.JOIN_REJECTED).path("reason"), "reason");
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
