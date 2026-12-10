package ru.itis.network.lobby;

import ru.itis.game.Lobby;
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
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class LobbyServer implements Closeable {

    private static final Logger LOGGER = Logger.getLogger(LobbyServer.class.getName());

    private final TcpServer server;
    private final Lobby lobby;
    private final LobbyMessages messages = new LobbyMessages();
    private final LobbyJoinHandler joinHandler;
    private final ExecutorService lobbyExecutor = Executors.newSingleThreadExecutor();
    private final Thread acceptThread;
    private final Set<Socket> connections = new HashSet<>();
    private final Map<Socket, String> guests = new HashMap<>();
    private volatile List<String> playersSnapshot;
    private volatile boolean closed;

    public LobbyServer(int port, String hostName) throws IOException {
        lobby = new Lobby(hostName);
        joinHandler = new LobbyJoinHandler(lobby, messages);
        playersSnapshot = lobby.getPlayers();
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
        lobbyExecutor.shutdownNow();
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
            enqueue(() -> join(connection, request));

            if (input.read() != -1) {
                throw new IOException("Unexpected data after the lobby join request");
            }
        } catch (IOException exception) {
            if (!closed) {
                LOGGER.log(Level.FINE, "Lobby connection ended", exception);
            }
        } finally {
            connectionEnded(connection);
        }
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
        publishState(response);
    }

    private void leave(Socket connection) {
        String player = guests.remove(connection);
        if (player != null && lobby.removePlayer(player)) {
            publishState(messages.createLobbyState(lobby.getPlayers()));
        }
    }

    private void publishState(Message state) {
        playersSnapshot = lobby.getPlayers();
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
