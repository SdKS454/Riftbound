package ru.itis.network.lobby;

import ru.itis.game.MatchPhase;
import ru.itis.game.UnitType;
import ru.itis.network.TcpClient;
import ru.itis.network.protocol.*;

import java.io.Closeable;
import java.io.IOException;
import java.util.List;

public final class LobbyClient implements Closeable {

    private final TcpClient client;
    private final LobbyMessages messages = new LobbyMessages();
    private final MatchMessages matchMessages = new MatchMessages();

    public LobbyClient(String host, int port, String name) throws IOException {
        this(host, port, name, 0);
    }

    public LobbyClient(String host, int port, String name, int joinTimeoutMillis) throws IOException {

        Message request = messages.createJoinRequest(name);

        client = new TcpClient(host, port, joinTimeoutMillis);

        try {
            client.getSocket().setSoTimeout(joinTimeoutMillis);
            MessageCodec.write(client.getSocket().getOutputStream(), request);
        } catch (IOException | IllegalArgumentException exception) {
            try (client) {
                throw exception;
            }
        }
    }

    public void sendCharacterSelection(UnitType character) throws IOException {
        sendMessage(messages.createCharacterSelection(character));
    }

    public void sendCancelCharacterSelection() throws IOException {
        sendMessage(messages.createCancelCharacterSelection());
    }

    public void sendMoveRequest(int row, int column, MatchPhase phase) throws IOException {
        sendMessage(matchMessages.createMoveRequest(row, column, phase));
    }

    public void sendAttackRequest(UnitType target, MatchPhase phase) throws IOException {
        sendMessage(matchMessages.createAttackRequest(target, phase));
    }

    public void sendNeutralMonsterAttackRequest(int monsterIndex, MatchPhase phase) throws IOException {
        sendMessage(matchMessages.createNeutralMonsterAttackRequest(monsterIndex, phase));
    }

    public void sendCircularStrikeRequest(MatchPhase phase) throws IOException {
        sendMessage(matchMessages.createCircularStrikeRequest(phase));
    }

    public void sendCrushingBlowRequest(MatchPhase phase) throws IOException {
        sendMessage(matchMessages.createCrushingBlowRequest(phase));
    }

    public void sendTyrantStrideRequest(MatchPhase phase) throws IOException {
        sendMessage(matchMessages.createTyrantStrideRequest(phase));
    }

    public void sendIceSealRequest(Integer monsterIndex, MatchPhase phase) throws IOException {
        sendMessage(matchMessages.createIceSealRequest(monsterIndex, phase));
    }

    public void sendShadowStepRequest(int row, int column, MatchPhase phase) throws IOException {
        sendMessage(matchMessages.createShadowStepRequest(row, column, phase));
    }

    public void sendBuyUpgradeRequest(String upgrade, MatchPhase phase) throws IOException {
        sendMessage(matchMessages.createBuyUpgradeRequest(upgrade, phase));
    }

    public Message readInitialLobbyState() throws IOException {
        Message response = readLobbyMessage();
        if (response.type() != MessageType.LOBBY_STATE) {
            throw new IOException("Сервер не подтвердил вход в лобби.");
        }

        client.getSocket().setSoTimeout(0);
        return response;
    }

    public Message readLobbyMessage() throws IOException {

        Message response = MessageCodec.read(client.getSocket().getInputStream());
        MessageType type = response.type();

        if (type == MessageType.JOIN_REJECTED) {
            try {
                throw new IOException(messages.readReason(response));
            } catch (IllegalArgumentException exception) {
                throw new IOException("Invalid lobby response", exception);
            }
        }

        if (type != MessageType.LOBBY_STATE && type != MessageType.CHARACTER_SELECTION_REJECTED
                && type != MessageType.MATCH_STARTED && type != MessageType.MATCH_STATE) {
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

    private synchronized void sendMessage(Message request) throws IOException {
        try {
            MessageCodec.write(client.getSocket().getOutputStream(), request);
        } catch (IOException exception) {
            try (client) {
                throw exception;
            }
        }
    }
}
