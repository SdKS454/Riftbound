package ru.itis.ui;

import ru.itis.game.*;
import ru.itis.network.lobby.LobbyClient;
import ru.itis.network.lobby.LobbyServer;
import ru.itis.network.protocol.LobbyMessages;
import ru.itis.network.protocol.MatchMessages;
import ru.itis.network.protocol.Message;
import ru.itis.network.protocol.MessageType;

import javax.swing.*;
import java.awt.*;
import java.io.Closeable;
import java.io.EOFException;
import java.io.IOException;
import java.net.SocketTimeoutException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class LobbyController {

    private static final Logger LOGGER = Logger.getLogger(LobbyController.class.getName());
    private static final int JOIN_TIMEOUT_MILLIS = 5_000;
    private static final int PLAYER_LIST_REFRESH_MILLIS = 250;
    private static final int MATCH_REFRESH_MILLIS = 33;
    private static final String HOST_LOBBY_TITLE = "Riftbound — лобби на порту ";

    private final JFrame frame;
    private final GameMap matchMap;
    private final GameMap arenaMap;
    private final Supplier<Match> createMatch;
    private final GameAudio audio;
    private final Consumer<String> showMainMenu;
    private final LobbyMessages messages = new LobbyMessages();
    private final MatchMessages matchMessages = new MatchMessages();
    private LobbyPanel activePanel;
    private MatchPanel activeMatchPanel;
    private Closeable connection;
    private Timer hostRefreshTimer;
    private ExecutorService requestSender;
    private Message displayedLobbyState;
    private Message displayedHostMatchState;
    private String playerName;
    private UnitType lastRequestedCharacter;
    private long hostSelectionNumber;
    private boolean leavingLobby;
    private boolean startingMatch;

    public LobbyController(JFrame frame, GameMap matchMap, GameMap arenaMap, Supplier<Match> createMatch,
                           GameAudio audio, Consumer<String> showMainMenu) {

        if (frame == null || matchMap == null || arenaMap == null || createMatch == null
                || audio == null || showMainMenu == null) {
            throw new IllegalArgumentException("Frame, maps, match supplier, audio and main menu action are required");
        }

        this.frame = frame;
        this.matchMap = matchMap;
        this.arenaMap = arenaMap;
        this.createMatch = createMatch;
        this.audio = audio;
        this.showMainMenu = showMainMenu;
    }

    public void host(int port, String name) {

        SwingUtilities.invokeLater(() -> {

            if (activePanel == null) {
                LobbyPanel panel = prepareLobby(name, true);
                new Thread(() -> startHost(panel, port, name), "lobby-host").start();
            }

        });
    }

    public void join(String address, int port, String name) {

        SwingUtilities.invokeLater(() -> {

            if (activePanel == null) {
                LobbyPanel panel = prepareLobby(name, false);
                new Thread(() -> readGuestLobby(panel, address, port, name), "lobby-client").start();
            }

        });
    }

    private LobbyPanel prepareLobby(String name, boolean host) {

        Runnable cancelSelectionAction = () -> requestCharacterSelection(null);
        activePanel = host
                ? new LobbyPanel(this::leaveLobby, this::requestCharacterSelection, cancelSelectionAction,
                this::requestMatchStart)
                : new LobbyPanel(this::leaveLobby, this::requestCharacterSelection, cancelSelectionAction);
        displayedLobbyState = null;
        playerName = name == null ? "" : name.trim();
        lastRequestedCharacter = null;
        startingMatch = false;

        return activePanel;
    }

    private void showLobbyPanel(LobbyPanel panel, String title) {
        frame.setTitle(title);
        frame.setContentPane(panel);
        frame.revalidate();
        frame.repaint();
    }

    private void startHost(LobbyPanel panel, int port, String name) {
        try {
            LobbyServer server = new LobbyServer(port, name);
            server.start();
            SwingUtilities.invokeLater(() -> startHostUpdates(panel, server));
        } catch (IOException exception) {
            showConnectionError(panel, "Не удалось открыть порт " + port + ". " + exception.getMessage());
        } catch (IllegalArgumentException exception) {
            showConnectionError(panel, exception);
        }
    }

    private void startHostUpdates(LobbyPanel panel, LobbyServer server) {

        if (!saveConnection(panel, server)) {
            return;
        }

        showLobbyPanel(panel, HOST_LOBBY_TITLE + server.getPort());
        hostRefreshTimer = new Timer(PLAYER_LIST_REFRESH_MILLIS, event -> refreshHostView(panel, server));
        hostRefreshTimer.start();
        refreshHostView(panel, server);
    }

    private void refreshHostView(LobbyPanel panel, LobbyServer server) {
        if (panel != activePanel || leavingLobby || connection != server) {
            return;
        }
        if (server.isClosed()) {
            handleConnectionError(panel, "Сервер остановлен");
            return;
        }

        try {
            if (activeMatchPanel == null) {
                showHostLobbyState(panel, server);
            }
            if (activeMatchPanel != null) {
                showHostMatchState(panel, server);
            }
        } catch (IllegalArgumentException exception) {
            handleConnectionError(panel, exception.getMessage());
        }
    }

    private void showHostLobbyState(LobbyPanel panel, LobbyServer server) {
        Optional<Message> matchStarted = server.getMatchStarted();
        if (matchStarted.isPresent()) {
            showMatchStarted(panel, messages.readMatchCharacters(matchStarted.get()));
            return;
        }

        Message state = server.getLobbyState();
        if (state != displayedLobbyState) {
            showLobbyState(panel, state, messages.readPlayers(state), messages.readSelectedCharacters(state));
        }
    }

    private void showHostMatchState(LobbyPanel panel, LobbyServer server) {
        Optional<Message> snapshot = server.getMatchState();
        if (snapshot.isPresent() && snapshot.get() != displayedHostMatchState) {
            Message message = snapshot.get();
            showMatchState(panel, matchMessages.readMatchState(message));
            displayedHostMatchState = message;
        }
    }

    private void readGuestLobby(LobbyPanel panel, String address, int port, String name) {

        try (LobbyClient client = new LobbyClient(address, port, name, JOIN_TIMEOUT_MILLIS)) {
            Message initialState = client.readInitialLobbyState();
            List<String> players = messages.readPlayers(initialState);
            Map<String, UnitType> characters = messages.readSelectedCharacters(initialState);
            SwingUtilities.invokeLater(() -> {
                if (saveConnection(panel, client)) {
                    showLobbyState(panel, initialState, players, characters);
                    showLobbyPanel(panel, "Riftbound — лобби");
                }
            });

            while (true) {
                processGuestMessage(panel, client.readLobbyMessage());
            }
        } catch (SocketTimeoutException exception) {
            showConnectionError(panel, "Хост не ответил вовремя. Проверь адрес и порт.");
        } catch (IOException | IllegalArgumentException exception) {
            showConnectionError(panel, exception);
        }
    }

    private void processGuestMessage(LobbyPanel panel, Message message) {
        MessageType type = message.type();
        if (type == MessageType.CHARACTER_SELECTION_REJECTED) {
            String reason = messages.readCharacterSelectionRejection(message);
            SwingUtilities.invokeLater(() -> showSelectionMessage(panel, reason));
            return;
        }
        if (type == MessageType.MATCH_STARTED) {
            Map<String, UnitType> characters = messages.readMatchCharacters(message);
            SwingUtilities.invokeLater(() -> showMatchStarted(panel, characters));
            return;
        }
        if (type == MessageType.MATCH_STATE) {
            MatchState state = matchMessages.readMatchState(message);
            SwingUtilities.invokeLater(() -> showMatchState(panel, state));
            return;
        }

        List<String> players = messages.readPlayers(message);
        Map<String, UnitType> characters = messages.readSelectedCharacters(message);
        SwingUtilities.invokeLater(() -> showLobbyState(panel, message, players, characters));
    }

    private boolean saveConnection(LobbyPanel panel, Closeable openedConnection) {

        if (panel != activePanel || leavingLobby) {
            new Thread(() -> closeConnection(openedConnection), "lobby-disconnect").start();
            return false;
        }

        connection = openedConnection;
        requestSender = Executors.newSingleThreadExecutor();

        return true;
    }

    private void showLobbyState(LobbyPanel panel, Message state, List<String> players,
                                Map<String, UnitType> characters) {
        if (panel != activePanel || leavingLobby || connection == null || activeMatchPanel != null) {
            return;
        }

        UnitType selectedCharacter = characters.get(playerName);
        if (displayedLobbyState == null || !state.json().equals(displayedLobbyState.json())) {
            panel.setPlayers(players, characters);
            panel.setCancelSelectionEnabled(selectedCharacter != null);
        }
        displayedLobbyState = state;

        if (selectedCharacter == lastRequestedCharacter) {
            panel.setSelectionMessage(null);
        }
    }

    private void showMatchStarted(LobbyPanel panel, Map<String, UnitType> characters) {
        if (panel != activePanel || leavingLobby || connection == null || activeMatchPanel != null) {
            return;
        }

        UnitType character = characters.get(playerName);
        if (character == null) {
            handleConnectionError(panel, "Сервер не назначил персонажа");
            return;
        }

        startingMatch = false;
        activeMatchPanel = new MatchPanel(matchMap, arenaMap, character,
                target -> requestMove(panel, target), target -> requestAttack(panel, target),
                index -> requestNeutralMonsterAttack(panel, index),
                () -> requestAbility(panel, character));
        if (character == UnitType.EIRA) {
            activeMatchPanel.bindIceSeal(() -> requestIceSeal(panel, null), index -> requestIceSeal(panel, index));
        } else if (character == UnitType.LYRA) {
            activeMatchPanel.bindShadowStep(target -> requestShadowStep(panel, target));
        } else if (character == UnitType.MORGAT) {
            activeMatchPanel.bindTyrantStride(() -> requestTyrantStride(panel));
        }
        activeMatchPanel.addUpgradeButtons(
                () -> requestBuyUpgrade(panel, MatchMessages.HEALTH_UPGRADE),
                () -> requestBuyUpgrade(panel, MatchMessages.DAMAGE_UPGRADE));
        JButton leaveButton = new JButton("Выйти из матча");
        leaveButton.addActionListener(event -> leaveLobby());

        JPanel matchView = new JPanel(new BorderLayout());
        matchView.add(activeMatchPanel, BorderLayout.CENTER);
        matchView.add(leaveButton, BorderLayout.SOUTH);
        audio.startMatch(character);
        frame.setTitle("Riftbound — матч — " + character.getDisplayName());
        frame.setContentPane(matchView);
        frame.revalidate();
        frame.repaint();

        if (hostRefreshTimer != null) {
            hostRefreshTimer.setDelay(MATCH_REFRESH_MILLIS);
        }
    }

    private void showMatchState(LobbyPanel panel, MatchState state) {
        if (panel != activePanel || leavingLobby || connection == null || activeMatchPanel == null) {
            return;
        }

        try {
            activeMatchPanel.setMatchState(state);
            audio.updateMatch(state);
        } catch (IllegalArgumentException exception) {
            handleConnectionError(panel, exception.getMessage());
        }
    }

    private void requestMove(LobbyPanel panel, PlayerPosition target) {
        MatchPhase phase = findRequestPhase(panel).orElse(null);
        if (phase == null) {
            return;
        }

        int row = (int) target.row();
        int column = (int) target.column();
        if (connection instanceof LobbyServer server) {
            requestSender.execute(() -> server.submitHostMatchRequest(
                    matchMessages.createMoveRequest(row, column, phase)));
        } else if (connection instanceof LobbyClient client) {
            requestSender.execute(() -> sendGuestMove(panel, client, row, column, phase));
        }
    }

    private void requestAttack(LobbyPanel panel, UnitType target) {
        MatchPhase phase = findRequestPhase(panel).orElse(null);
        if (phase == null) {
            return;
        }

        if (connection instanceof LobbyServer server) {
            requestSender.execute(() -> server.submitHostMatchRequest(
                    matchMessages.createAttackRequest(target, phase)));
        } else if (connection instanceof LobbyClient client) {
            requestSender.execute(() -> sendGuestAttack(panel, client, target, phase));
        }
    }

    private void requestNeutralMonsterAttack(LobbyPanel panel, int monsterIndex) {
        MatchPhase phase = findRequestPhase(panel).orElse(null);
        if (phase != MatchPhase.DEVELOPMENT) {
            return;
        }

        if (connection instanceof LobbyServer server) {
            requestSender.execute(() -> server.submitHostMatchRequest(
                    matchMessages.createNeutralMonsterAttackRequest(monsterIndex, phase)));
        } else if (connection instanceof LobbyClient client) {
            requestSender.execute(() -> sendGuestNeutralMonsterAttack(panel, client, monsterIndex, phase));
        }
    }

    private Optional<MatchPhase> findRequestPhase(LobbyPanel panel) {
        if (panel != activePanel || activeMatchPanel == null || leavingLobby || connection == null) {
            return Optional.empty();
        }
        return activeMatchPanel.getDrawnPhase();
    }

    private void sendGuestMove(LobbyPanel panel, LobbyClient client, int row, int column, MatchPhase phase) {
        try {
            client.sendMoveRequest(row, column, phase);
        } catch (IOException exception) {
            showConnectionError(panel, exception);
        }
    }

    private void sendGuestAttack(LobbyPanel panel, LobbyClient client, UnitType target, MatchPhase phase) {
        try {
            client.sendAttackRequest(target, phase);
        } catch (IOException exception) {
            showConnectionError(panel, exception);
        }
    }

    private void sendGuestNeutralMonsterAttack(LobbyPanel panel, LobbyClient client, int monsterIndex,
                                               MatchPhase phase) {
        try {
            client.sendNeutralMonsterAttackRequest(monsterIndex, phase);
        } catch (IOException exception) {
            showConnectionError(panel, exception);
        }
    }

    private void requestAbility(LobbyPanel panel, UnitType character) {
        MatchPhase phase = findRequestPhase(panel).orElse(null);
        if (phase == null || (character != UnitType.KAEL && character != UnitType.MORGAT)) {
            return;
        }

        boolean crushingBlow = character == UnitType.MORGAT;
        if (connection instanceof LobbyServer server) {
            requestSender.execute(() -> server.submitHostMatchRequest(
                    crushingBlow ? matchMessages.createCrushingBlowRequest(phase)
                            : matchMessages.createCircularStrikeRequest(phase)));
        } else if (connection instanceof LobbyClient client) {
            requestSender.execute(() -> sendGuestAbility(panel, client, phase, crushingBlow));
        }
    }

    private void sendGuestAbility(LobbyPanel panel, LobbyClient client, MatchPhase phase, boolean crushingBlow) {
        try {
            if (crushingBlow) {
                client.sendCrushingBlowRequest(phase);
            } else {
                client.sendCircularStrikeRequest(phase);
            }
        } catch (IOException exception) {
            showConnectionError(panel, exception);
        }
    }

    private void requestIceSeal(LobbyPanel panel, Integer monsterIndex) {
        MatchPhase phase = findRequestPhase(panel).orElse(null);
        if (phase == null || (monsterIndex != null && phase != MatchPhase.DEVELOPMENT)) {
            return;
        }

        if (connection instanceof LobbyServer server) {
            requestSender.execute(() -> server.submitHostMatchRequest(
                    matchMessages.createIceSealRequest(monsterIndex, phase)));
        } else if (connection instanceof LobbyClient client) {
            requestSender.execute(() -> sendGuestIceSeal(panel, client, monsterIndex, phase));
        }
    }

    private void sendGuestIceSeal(LobbyPanel panel, LobbyClient client, Integer monsterIndex, MatchPhase phase) {
        try {
            client.sendIceSealRequest(monsterIndex, phase);
        } catch (IOException exception) {
            showConnectionError(panel, exception);
        }
    }

    private void requestShadowStep(LobbyPanel panel, PlayerPosition target) {
        MatchPhase phase = findRequestPhase(panel).orElse(null);
        if (phase == null) {
            return;
        }

        int row = (int) target.row();
        int column = (int) target.column();
        if (connection instanceof LobbyServer server) {
            requestSender.execute(() -> server.submitHostMatchRequest(
                    matchMessages.createShadowStepRequest(row, column, phase)));
        } else if (connection instanceof LobbyClient client) {
            requestSender.execute(() -> sendGuestShadowStep(panel, client, row, column, phase));
        }
    }

    private void sendGuestShadowStep(LobbyPanel panel, LobbyClient client, int row, int column, MatchPhase phase) {
        try {
            client.sendShadowStepRequest(row, column, phase);
        } catch (IOException exception) {
            showConnectionError(panel, exception);
        }
    }

    private void requestTyrantStride(LobbyPanel panel) {
        MatchPhase phase = findRequestPhase(panel).orElse(null);
        if (phase == null) {
            return;
        }

        if (connection instanceof LobbyServer server) {
            requestSender.execute(() -> server.submitHostMatchRequest(matchMessages.createTyrantStrideRequest(phase)));
        } else if (connection instanceof LobbyClient client) {
            requestSender.execute(() -> sendGuestTyrantStride(panel, client, phase));
        }
    }

    private void sendGuestTyrantStride(LobbyPanel panel, LobbyClient client, MatchPhase phase) {
        try {
            client.sendTyrantStrideRequest(phase);
        } catch (IOException exception) {
            showConnectionError(panel, exception);
        }
    }

    private void requestBuyUpgrade(LobbyPanel panel, String upgrade) {
        MatchPhase phase = findRequestPhase(panel).orElse(null);
        if (phase != MatchPhase.DEVELOPMENT) {
            return;
        }

        if (connection instanceof LobbyServer server) {
            requestSender.execute(() -> server.submitHostMatchRequest(
                    matchMessages.createBuyUpgradeRequest(upgrade, phase)));
        } else if (connection instanceof LobbyClient client) {
            requestSender.execute(() -> sendGuestBuyUpgrade(panel, client, upgrade, phase));
        }
    }

    private void sendGuestBuyUpgrade(LobbyPanel panel, LobbyClient client, String upgrade, MatchPhase phase) {
        try {
            client.sendBuyUpgradeRequest(upgrade, phase);
        } catch (IOException exception) {
            showConnectionError(panel, exception);
        }
    }

    private void requestMatchStart() {
        LobbyPanel panel = activePanel;
        if (panel == null || leavingLobby || startingMatch || activeMatchPanel != null
                || !(connection instanceof LobbyServer server)) {
            return;
        }

        startingMatch = true;
        new Thread(() -> startHostMatch(panel, server), "match-start").start();
    }

    private void startHostMatch(LobbyPanel panel, LobbyServer server) {
        try {
            server.startMatch(createMatch.get(), reason -> showMatchStartError(panel, server, reason));
        } catch (IllegalArgumentException | IllegalStateException exception) {
            showMatchStartError(panel, server, exception.getMessage());
        }
    }

    private void showMatchStartError(LobbyPanel panel, LobbyServer server, String reason) {
        SwingUtilities.invokeLater(() -> {
            if (panel == activePanel && !leavingLobby && connection == server && activeMatchPanel == null) {
                startingMatch = false;
                panel.setSelectionMessage(reason);
            }
        });
    }

    private void requestCharacterSelection(UnitType character) {
        LobbyPanel panel = activePanel;
        if (panel == null || leavingLobby || startingMatch || connection == null || activeMatchPanel != null) {
            return;
        }

        lastRequestedCharacter = character;
        panel.setSelectionMessage(null);
        if (connection instanceof LobbyServer server) {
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
        } else if (connection instanceof LobbyClient client) {
            requestSender.execute(() -> sendGuestCharacterRequest(panel, client, character));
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
        if (panel == activePanel && !leavingLobby && connection != null
                && activeMatchPanel == null && lastRequestedCharacter != null) {
            panel.setSelectionMessage(message);
        }
    }

    private void showConnectionError(LobbyPanel panel, Exception exception) {
        String message = exception instanceof EOFException ? "Соединение с хостом закрыто." : exception.getMessage();
        showConnectionError(panel, message);
    }

    private void showConnectionError(LobbyPanel panel, String message) {
        SwingUtilities.invokeLater(() -> handleConnectionError(panel, message));
    }

    private void handleConnectionError(LobbyPanel panel, String message) {
        if (panel != activePanel || leavingLobby) {
            return;
        }

        String reason = message == null || message.isBlank() ? "Ошибка соединения." : message;
        leaveLobby(activeMatchPanel == null ? reason : "Матч завершён. " + reason);
    }

    private void leaveLobby() {
        audio.playClick();
        leaveLobby(null);
    }

    private void leaveLobby(String message) {
        if (activePanel == null || leavingLobby) {
            return;
        }

        leavingLobby = true;
        stopRequestSender();
        stopHostUpdates();

        if (connection != null) {
            closeInBackground(activePanel, connection, message);
        } else {
            finishLeaving(activePanel, message);
        }
    }

    private void stopHostUpdates() {
        if (hostRefreshTimer != null) {
            hostRefreshTimer.stop();
            hostRefreshTimer = null;
        }
    }

    private void stopRequestSender() {
        if (requestSender != null) {
            requestSender.shutdownNow();
            requestSender = null;
        }
    }

    private void closeInBackground(LobbyPanel panel, Closeable closingConnection, String message) {
        new Thread(() -> {
            closeConnection(closingConnection);
            SwingUtilities.invokeLater(() -> finishLeaving(panel, message));
        }, "lobby-disconnect").start();
    }

    private void finishLeaving(LobbyPanel panel, String message) {
        if (panel != activePanel || !leavingLobby) {
            return;
        }

        activePanel = null;
        activeMatchPanel = null;
        displayedLobbyState = null;
        displayedHostMatchState = null;
        connection = null;
        startingMatch = false;
        leavingLobby = false;
        audio.showMenu();
        showMainMenu.accept(message);
    }

    private void closeConnection(Closeable closingConnection) {
        try {
            closingConnection.close();
        } catch (IOException exception) {
            LOGGER.log(Level.WARNING, "Could not close the lobby connection", exception);
        }
    }
}
