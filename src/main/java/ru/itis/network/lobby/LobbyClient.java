package ru.itis.network.lobby;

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

    public List<String> readPlayers() throws IOException {

        Message response = MessageCodec.read(client.getSocket().getInputStream());

        try {
            if (response.getType() == MessageType.JOIN_REJECTED) {
                throw new IOException(messages.readReason(response));
            }

            return messages.readPlayers(response);
        } catch (IllegalArgumentException exception) {
            throw new IOException("Invalid lobby response", exception);
        }
    }

    @Override
    public void close() throws IOException {
        client.close();
    }
}
