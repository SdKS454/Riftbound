package ru.itis.network.lobby;

import ru.itis.game.UnitType;
import ru.itis.network.TcpClient;
import ru.itis.network.protocol.LobbyMessages;
import ru.itis.network.protocol.Message;
import ru.itis.network.protocol.MessageCodec;
import ru.itis.network.protocol.MessageType;

import java.io.Closeable;
import java.io.IOException;
import java.util.List;

public final class LobbyClient implements Closeable {

    private final TcpClient client;
    private final LobbyMessages messages = new LobbyMessages();

    public LobbyClient(String host, int port, String name) throws IOException {

        Message request = messages.createJoinRequest(name);
        client = new TcpClient(host, port);

        try {
            MessageCodec.write(client.getSocket().getOutputStream(), request);
        } catch (IOException | IllegalArgumentException exception) {
            try (client) {
                throw exception;
            }
        }
    }

    public void sendCharacterSelection(UnitType character) throws IOException {
        sendLobbyMessage(messages.createCharacterSelection(character));
    }

    public void sendCancelCharacterSelection() throws IOException {
        sendLobbyMessage(messages.createCancelCharacterSelection());
    }

    public Message readLobbyMessage() throws IOException {

        Message response = MessageCodec.read(client.getSocket().getInputStream());
        MessageType type = response.getType();

        if (type == MessageType.JOIN_REJECTED) {
            try {
                throw new IOException(messages.readReason(response));
            } catch (IllegalArgumentException exception) {
                throw new IOException("Invalid lobby response", exception);
            }
        }

        if (type != MessageType.LOBBY_STATE && type != MessageType.CHARACTER_SELECTION_REJECTED
                && type != MessageType.MATCH_STARTED) {
            throw new IOException("Unexpected lobby message type " + type);
        }

        return response;
    }

    public List<String> readPlayers() throws IOException {

        Message response = readLobbyMessage();

        try {
            return messages.readPlayers(response);
        } catch (IllegalArgumentException exception) {
            throw new IOException("Invalid lobby response", exception);
        }
    }

    @Override
    public void close() throws IOException {
        client.close();
    }

    private synchronized void sendLobbyMessage(Message request) throws IOException {
        try {
            MessageCodec.write(client.getSocket().getOutputStream(), request);
        } catch (IOException exception) {
            try (client) {
                throw exception;
            }
        }
    }
}
