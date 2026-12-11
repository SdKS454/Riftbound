package ru.itis.ui;

import ru.itis.game.UnitType;
import ru.itis.network.lobby.LobbyClient;
import ru.itis.network.lobby.LobbyServer;
import ru.itis.network.protocol.LobbyMessages;
import ru.itis.network.protocol.Message;
import ru.itis.network.protocol.MessageType;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.io.Closeable;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class LobbyController {

    private static final Logger LOGGER = Logger.getLogger(LobbyController.class.getName());
    private static final int PLAYER_LIST_REFRESH_MILLIS = 250;

    private final JFrame frame;
    private final Runnable showMainMenu;
    private final LobbyMessages messages = new LobbyMessages();
    private LobbyPanel activePanel;
    private Closeable connection;
    private Timer hostPlayerListTimer;
    private ExecutorService guestSender;
    private Message displayedLobbyState;
    private String playerName;
    private UnitType lastRequestedCharacter;
    private long hostSelectionNumber;
    private boolean openingConnection;
    private boolean leavingLobby;

    public LobbyController(JFrame frame, Runnable showMainMenu) {

        if (frame == null || showMainMenu == null) {
            throw new IllegalArgumentException("Frame and main menu action are required");
        }

        this.frame = frame;
        this.showMainMenu = showMainMenu;
    }

    public void host(int port, String name) {

        SwingUtilities.invokeLater(() -> {

            if (activePanel == null) {
                LobbyPanel panel = openLobby(name);
                new Thread(() -> startHost(panel, port, name), "lobby-host").start();
            }

        });
    }

    public void join(String address, int port, String name) {

        SwingUtilities.invokeLater(() -> {

            if (activePanel == null) {
                LobbyPanel panel = openLobby(name);
                new Thread(() -> readGuestLobby(panel, address, port, name), "lobby-client").start();
            }

        });
    }

    private LobbyPanel openLobby(String name) {

        activePanel = new LobbyPanel(this::leaveLobby, this::requestCharacterSelection,
                () -> requestCharacterSelection(null));
        displayedLobbyState = null;
        playerName = name == null ? "" : name.trim();
        lastRequestedCharacter = null;
        openingConnection = true;

        frame.setTitle("Riftbound — лобби");
        frame.setContentPane(activePanel);
        frame.revalidate();
        frame.repaint();

        return activePanel;
    }

    private void startHost(LobbyPanel panel, int port, String name) {
        try {
            LobbyServer server = new LobbyServer(port, name);
            server.start();
            SwingUtilities.invokeLater(() -> startHostPlayerList(panel, server));
        } catch (IOException | IllegalArgumentException exception) {
            showConnectionError(panel, exception);
        }
    }

    private void startHostPlayerList(LobbyPanel panel, LobbyServer server) {

        if (!saveConnection(panel, server)) {
            return;
        }

        frame.setTitle("Riftbound — лобби на порту " + server.getPort());
        showHostLobbyState(panel, server);
        hostPlayerListTimer = new Timer(PLAYER_LIST_REFRESH_MILLIS,
                event -> showHostLobbyState(panel, server));
        hostPlayerListTimer.start();
    }

    private void showHostLobbyState(LobbyPanel panel, LobbyServer server) {
        Message state = server.getLobbyState();
        if (state != displayedLobbyState) {
            showLobbyState(panel, state, messages.readPlayers(state), messages.readSelectedCharacters(state));
        }
    }

    private void readGuestLobby(LobbyPanel panel, String address, int port, String name) {

        try (LobbyClient client = new LobbyClient(address, port, name)) {
            SwingUtilities.invokeLater(() -> saveConnection(panel, client));

            while (true) {
                processGuestMessage(panel, client.readLobbyMessage());
            }
        } catch (IOException | IllegalArgumentException exception) {
            showConnectionError(panel, exception);
        }
    }

    private void processGuestMessage(LobbyPanel panel, Message message) {
        if (message.getType() == MessageType.CHARACTER_SELECTION_REJECTED) {
            String reason = messages.readCharacterSelectionRejection(message);
            SwingUtilities.invokeLater(() -> showSelectionMessage(panel, reason));
            return;
        }

        List<String> players = messages.readPlayers(message);
        Map<String, UnitType> characters = messages.readSelectedCharacters(message);
        SwingUtilities.invokeLater(() -> showLobbyState(panel, message, players, characters));
    }

    private boolean saveConnection(LobbyPanel panel, Closeable openedConnection) {

        if (panel != activePanel) {
            closeInBackground(panel, openedConnection);
            return false;
        }

        openingConnection = false;
        connection = openedConnection;

        if (leavingLobby) {
            closeInBackground(panel, openedConnection);
            return false;
        }
        if (openedConnection instanceof LobbyClient) {
            guestSender = Executors.newSingleThreadExecutor();
        }

        return true;
    }

    private void showLobbyState(LobbyPanel panel, Message state, List<String> players,
                                Map<String, UnitType> characters) {
        if (panel != activePanel || leavingLobby || connection == null) {
            return;
        }

        UnitType selectedCharacter = characters.get(playerName);
        if (displayedLobbyState == null || !state.getJson().equals(displayedLobbyState.getJson())) {
            panel.setPlayers(players, characters);
            panel.setCancelSelectionEnabled(selectedCharacter != null);
        }
        displayedLobbyState = state;

        if (selectedCharacter == lastRequestedCharacter) {
            panel.setSelectionMessage(null);
        }
    }

    private void requestCharacterSelection(UnitType character) {
        LobbyPanel panel = activePanel;
        if (panel == null || leavingLobby || connection == null) {
            return;
        }

        lastRequestedCharacter = character;
        panel.setSelectionMessage(null);
        if (connection instanceof LobbyServer) {
            LobbyServer server = (LobbyServer) connection;
            long selectionNumber = ++hostSelectionNumber;
            if (character == null) {
                server.cancelHostCharacterSelection();
            } else {
                server.selectHostCharacter(character, reason -> SwingUtilities.invokeLater(() -> {
                    if (selectionNumber == hostSelectionNumber) {
                        showSelectionMessage(panel, reason);
                    }
                }));
            }
        } else if (connection instanceof LobbyClient) {
            LobbyClient client = (LobbyClient) connection;
            guestSender.execute(() -> sendGuestCharacterRequest(panel, client, character));
        }
    }

    private void sendGuestCharacterRequest(LobbyPanel panel, LobbyClient client, UnitType character) {
        try {
            if (character == null) {
                client.sendCancelCharacterSelection();
            } else {
                client.sendCharacterSelection(character);
            }
        } catch (IOException exception) {
            showConnectionError(panel, exception);
        }
    }

    private void showSelectionMessage(LobbyPanel panel, String message) {
        if (panel == activePanel && !leavingLobby && connection != null && lastRequestedCharacter != null) {
            panel.setSelectionMessage(message);
        }
    }

    private void showConnectionError(LobbyPanel panel, Exception exception) {
        SwingUtilities.invokeLater(() -> handleConnectionError(panel, exception.getMessage()));
    }

    private void handleConnectionError(LobbyPanel panel, String message) {
        if (panel != activePanel) {
            return;
        }

        if (leavingLobby) {
            if (openingConnection) {
                finishLeaving(panel);
            }
            return;
        }
        if (!openingConnection && connection == null) {
            return;
        }

        openingConnection = false;
        connection = null;
        stopGuestSender();
        panel.setPlayers(List.of());
        panel.setSelectionMessage(null);
        frame.setTitle("Riftbound — ошибка лобби — " + message);
    }

    private void leaveLobby() {
        if (activePanel == null || leavingLobby) {
            return;
        }

        leavingLobby = true;
        frame.setTitle("Riftbound — выход из лобби");
        stopGuestSender();

        if (hostPlayerListTimer != null) {
            hostPlayerListTimer.stop();
            hostPlayerListTimer = null;
        }

        if (connection != null) {
            closeInBackground(activePanel, connection);
        } else if (!openingConnection) {
            finishLeaving(activePanel);
        }
    }

    private void stopGuestSender() {
        if (guestSender != null) {
            guestSender.shutdownNow();
            guestSender = null;
        }
    }

    private void closeInBackground(LobbyPanel panel, Closeable closingConnection) {
        new Thread(() -> {
            closeConnection(closingConnection);
            SwingUtilities.invokeLater(() -> finishLeaving(panel));
        }, "lobby-disconnect").start();
    }

    private void finishLeaving(LobbyPanel panel) {
        if (panel != activePanel || !leavingLobby) {
            return;
        }

        activePanel = null;
        connection = null;
        openingConnection = false;
        leavingLobby = false;
        showMainMenu.run();
    }

    private void closeConnection(Closeable closingConnection) {
        try {
            closingConnection.close();
        } catch (IOException exception) {
            LOGGER.log(Level.WARNING, "Could not close the lobby connection", exception);
        }
    }
}
