package ru.itis.network.lobby;

import ru.itis.game.Lobby;
import ru.itis.network.protocol.LobbyMessages;
import ru.itis.network.protocol.Message;

import java.util.Optional;

public final class LobbyJoinHandler {

    private final Lobby lobby;
    private final LobbyMessages messages;

    public LobbyJoinHandler(Lobby lobby, LobbyMessages messages) {

        if (lobby == null || messages == null) {
            throw new IllegalArgumentException("Lobby and lobby messages are required");
        }

        this.lobby = lobby;
        this.messages = messages;
    }

    public Message handleJoin(Message request) {

        if (request == null) {
            return messages.createJoinRejected("Некорректный запрос на вход");
        }

        String name;

        try {
            name = messages.readName(request);
        } catch (IllegalArgumentException exception) {
            return messages.createJoinRejected("Некорректный запрос на вход");
        }

        Optional<String> rejection = lobby.tryJoin(name);

        if (rejection.isPresent()) {
            return messages.createJoinRejected(rejection.get());
        }

        return messages.createLobbyState(lobby.getPlayers());
    }
}
