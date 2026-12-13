package ru.itis.network.protocol;

public record Message(MessageType type, String json) {

    public Message {

        if (type == null) {
            throw new IllegalArgumentException("Message type is required");
        }

        if (json == null || json.trim().isEmpty()) {
            throw new IllegalArgumentException("Message data is required");
        }

    }
}
