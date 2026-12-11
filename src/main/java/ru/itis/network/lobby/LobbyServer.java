package ru.itis.network.lobby;

import ru.itis.game.Lobby;
import ru.itis.game.UnitType;
import ru.itis.network.TcpServer;
import ru.itis.network.protocol.LobbyMessages;
import ru.itis.network.protocol.Message;
import ru.itis.network.protocol.MessageCodec;
import ru.itis.network.protocol.MessageType;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.net.Socket;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class LobbyServer implements Closeable {

    private static final Logger LOGGER = Logger.getLogger(LobbyServer.class.getName());

    private final TcpServer server;
    private final Lobby lobby;
    private final String hostName;
    private final LobbyMessages messages = new LobbyMessages();
    private final LobbyJoinHandler joinHandler;
    private final ExecutorService lobbyExecutor = Executors.newSingleThreadExecutor();
    private final Thread acceptThread;
    private final Set<Socket> connections = new HashSet<>();
    private final Map<Socket, String> guests = new HashMap<>();
    private volatile List<String> playersSnapshot;
    private volatile Message lobbyStateSnapshot;
    private volatile Message matchStartedSnapshot;
    private volatile boolean closed;

    public LobbyServer(int port, String hostName) throws IOException {
        lobby = new Lobby(hostName);
        this.hostName = hostName;
        joinHandler = new LobbyJoinHandler(lobby, messages);
        playersSnapshot = lobby.getPlayers();
        lobbyStateSnapshot = messages.createLobbyState(playersSnapshot, lobby.getSelectedCharacters());
        server = new TcpServer(port);
        acceptThread = new Thread(this::acceptConnections, "lobby-accept");
    }

    public synchronized void start() {

        if (closed) {
            throw new IllegalStateException("Lobby server is closed");
        }

        acceptThread.start();
    }

    public int getPort() {
        return server.getPort();
    }

    public List<String> getPlayers() {
        return new ArrayList<>(playersSnapshot);
    }

    public Message getLobbyState() {
        return lobbyStateSnapshot;
    }

    public Optional<Message> getMatchStarted() {
        return Optional.ofNullable(matchStartedSnapshot);
    }

    public void selectHostCharacter(UnitType character, Consumer<String> onRejection) {

        if (onRejection == null) {
            throw new IllegalArgumentException("Rejection action is required");
        }

        enqueue(() -> {
            Optional<String> rejection = selectCharacter(hostName, character);
            if (rejection.isPresent()) {
                onRejection.accept(rejection.get());
            }
        });
    }

    public void cancelHostCharacterSelection() {
        enqueue(() -> cancelCharacterSelection(hostName));
    }

    public void startMatch(Consumer<String> onRejection) {
        if (onRejection == null) {
            throw new IllegalArgumentException("Rejection action is required");
        }

        enqueue(() -> tryStartMatch(onRejection));
    }

    @Override
    public synchronized void close() {

        if (closed) {
            return;
        }

        closed = true;
        closeSocket(server);

        for (Socket connection : connections) {
            closeSocket(connection);
        }

        connections.clear();

        for (Runnable pendingTask : lobbyExecutor.shutdownNow()) {
            if (pendingTask instanceof Future<?>) {
                ((Future<?>) pendingTask).cancel(false);
            }
        }
    }

    private void acceptConnections() {
        try {
            while (!closed) {
                startReading(server.acceptConnection());
            }
        } catch (IOException exception) {
            if (!closed) {
                LOGGER.log(Level.WARNING, "Could not accept a lobby connection", exception);
            }
        } finally {
            close();
        }
    }

    private synchronized void startReading(Socket connection) {

        if (closed) {
            closeSocket(connection);
            return;
        }

        connections.add(connection);
        new Thread(() -> readConnection(connection), "lobby-guest").start();
    }

    private void readConnection(Socket connection) {
        try (connection) {
            InputStream input = connection.getInputStream();
            Message request = MessageCodec.read(input);
            runGuestAction(() -> join(connection, request));
            readGuestMessages(connection, input);
        } catch (IOException | CancellationException exception) {
            if (!closed) {
                LOGGER.log(Level.FINE, "Lobby connection ended", exception);
            }
        } catch (ExecutionException exception) {
            LOGGER.log(Level.WARNING, "Could not handle a lobby message", exception.getCause());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        } finally {
            connectionEnded(connection);
        }
    }

    private void readGuestMessages(Socket connection, InputStream input)
            throws IOException, ExecutionException, InterruptedException {
        while (!closed && !connection.isClosed()) {
            Message message = MessageCodec.read(input);
            runGuestAction(() -> handleGuestMessage(connection, message));
        }
    }

    private void runGuestAction(Runnable action) throws ExecutionException, InterruptedException {

        Future<?> task;

        synchronized (this) {
            if (closed) {
                return;
            }
            task = lobbyExecutor.submit(action);
        }

        task.get();
    }

    private synchronized void enqueue(Runnable action) {
        if (!closed) {
            lobbyExecutor.execute(action);
        }
    }

    private synchronized void connectionEnded(Socket connection) {
        connections.remove(connection);
        enqueue(() -> leave(connection));
    }

    private void join(Socket connection, Message request) {
        if (connection.isClosed()) {
            return;
        }

        Message response = joinHandler.handleJoin(request);
        if (response.getType() == MessageType.JOIN_REJECTED) {
            send(connection, response);
            closeSocket(connection);
            return;
        }

        guests.put(connection, messages.readName(request));
        publishState();
    }

    private void handleGuestMessage(Socket connection, Message message) {

        String player = guests.get(connection);

        if (player == null || connection.isClosed()) {
            return;
        }

        MessageType type = message.getType();
        if (type == MessageType.SELECT_CHARACTER) {
            handleGuestSelection(connection, player, message);
        } else if (type == MessageType.CANCEL_CHARACTER_SELECTION) {
            handleGuestCancellation(connection, player, message);
        } else {
            closeSocket(connection);
        }
    }

    private void handleGuestSelection(Socket connection, String player, Message message) {
        UnitType character;

        try {
            character = messages.readSelectedCharacter(message);
        } catch (IllegalArgumentException exception) {
            send(connection, messages.createCharacterSelectionRejected("Неверный выбор персонажа"));
            return;
        }
        Optional<String> rejection = selectCharacter(player, character);
        if (rejection.isPresent()) {
            send(connection, messages.createCharacterSelectionRejected(rejection.get()));
        }
    }

    private void handleGuestCancellation(Socket connection, String player, Message message) {
        try {
            messages.validateCancelCharacterSelection(message);
        } catch (IllegalArgumentException exception) {
            send(connection, messages.createCharacterSelectionRejected("Неверный запрос на отмену выбора"));
            return;
        }

        cancelCharacterSelection(player);
    }

    private void cancelCharacterSelection(String player) {
        if (lobby.cancelCharacterSelection(player)) {
            publishState();
        }
    }

    private Optional<String> selectCharacter(String player, UnitType character) {

        Optional<String> rejection = lobby.trySelectCharacter(player, character);

        if (rejection.isEmpty()) {
            publishState();
        }

        return rejection;
    }

    private void leave(Socket connection) {
        String player = guests.remove(connection);
        if (player != null && lobby.removePlayer(player)) {
            publishState();
        }
    }

    private void tryStartMatch(Consumer<String> onRejection) {
        if (!lobby.canStartMatch()) {
            String reason = matchStartedSnapshot == null
                    ? "Для старта четыре игрока должны выбрать персонажей"
                    : "Матч уже начался";
            onRejection.accept(reason);
            return;
        }

        Message state = messages.createMatchStarted(lobby.getPlayers(), lobby.getSelectedCharacters());
        synchronized (this) {
            if (closed || !lobby.tryStartMatch()) {
                return;
            }
            matchStartedSnapshot = state;
        }
        broadcast(state);
    }

    private void publishState() {

        List<String> players = lobby.getPlayers();
        Message state = messages.createLobbyState(players, lobby.getSelectedCharacters());

        synchronized (this) {
            if (closed) {
                return;
            }
            playersSnapshot = players;
            lobbyStateSnapshot = state;
        }

        broadcast(state);
    }

    private void broadcast(Message state) {
        for (Socket guest : guests.keySet()) {
            send(guest, state);
        }
    }

    private void send(Socket connection, Message message) {
        try {
            MessageCodec.write(connection.getOutputStream(), message);
        } catch (IOException exception) {
            LOGGER.log(Level.FINE, "Could not send a lobby message", exception);
            closeSocket(connection);
        }
    }

    private void closeSocket(Closeable socket) {
        try {
            socket.close();
        } catch (IOException exception) {
            LOGGER.log(Level.FINE, "Could not close a lobby socket", exception);
        }
    }
}
