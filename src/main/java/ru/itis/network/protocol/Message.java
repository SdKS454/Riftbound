package ru.itis.network.protocol;

public final class Message {

    private final MessageType type;
    private final String json;

    public Message(MessageType type, String json) {

        if (type == null) {
            throw new IllegalArgumentException("Message type is required");
        }

        if (json == null || json.trim().isEmpty()) {
            throw new IllegalArgumentException("Message data is required");
        }

        this.type = type;
        this.json = json;
    }

    public MessageType getType() {
        return type;
    }

    public String getJson() {
        return json;
    }
}
