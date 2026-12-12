package ru.itis;

import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import java.awt.GridLayout;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import ru.itis.game.BasicAttack;
import ru.itis.game.GameMap;
import ru.itis.game.Match;
import ru.itis.game.PlayerPosition;
import ru.itis.game.UnitBalance;
import ru.itis.game.UnitType;
import ru.itis.ui.GamePanel;
import ru.itis.ui.LobbyController;

public class Main {

    private static final String GAME_TITLE = "Riftbound";
    private static final String DEFAULT_HOST_ADDRESS = "127.0.0.1";
    private static final String DEFAULT_LOBBY_PORT = "5000";
    private static final String INVALID_PORT_MESSAGE = "Введите порт от 1 до 65535";
    private static final int MAX_PLAYER_NAME_LENGTH = 32;
    private static final double DEMO_ATTACK_DAMAGE = 25.0;
    private static final double DEMO_ATTACK_RANGE = 1.0;
    private static final int DEMO_ATTACK_INTERVAL_MILLIS = 1_000;

    public static void main(String[] args) {

        SwingUtilities.invokeLater(() -> {
            JFrame frame = new JFrame(GAME_TITLE);
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.setSize(800, 600);
            frame.setLocationRelativeTo(null);
            frame.setContentPane(createMainMenu(frame));
            frame.setVisible(true);
        });

    }

    private static JPanel createMainMenu(JFrame frame) {

        JPanel menu = new JPanel();
        JLabel statusLabel = new JLabel();
        JButton localGameButton = new JButton("Локальная игра");

        localGameButton.addActionListener(event -> {
            if (localGameButton.isEnabled()) {
                localGameButton.setEnabled(false);
                showPanel(frame, createCharacterMenu(frame), "Riftbound — выбор персонажа");
            }
        });

        GameMap matchMap = createDemoMap();
        GameMap arenaMap = createFinalArenaMap();
        LobbyController lobby = new LobbyController(frame, matchMap, arenaMap,
                () -> createDemoMatch(matchMap, arenaMap), message -> {
                    localGameButton.setEnabled(true);
                    statusLabel.setText(message);
                    if (frame.getContentPane() != menu) {
                        showPanel(frame, menu, GAME_TITLE);
                    }
                });

        menu.add(createLobbyForm(lobby, localGameButton, statusLabel));

        return menu;
    }

    private static JPanel createLobbyForm(LobbyController lobby, JButton localGameButton, JLabel statusLabel) {

        JTextField nameField = new JTextField();
        JTextField addressField = new JTextField(DEFAULT_HOST_ADDRESS);
        JTextField portField = new JTextField(DEFAULT_LOBBY_PORT);

        JPanel form = new JPanel(new GridLayout(0, 1, 0, 6));
        form.add(new JLabel("Имя игрока"));
        form.add(nameField);
        form.add(new JLabel("Адрес хоста"));
        form.add(addressField);
        form.add(new JLabel("Порт"));
        form.add(portField);
        form.add(createMainMenuButtons(
                () -> hostLobby(lobby, nameField.getText(), portField.getText(), statusLabel, localGameButton),
                () -> joinLobby(lobby, nameField.getText(), addressField.getText(), portField.getText(),
                        statusLabel, localGameButton),
                localGameButton));

        form.add(statusLabel);

        return form;
    }

    private static JPanel createMainMenuButtons(Runnable hostAction, Runnable joinAction, JButton localGameButton) {

        JPanel buttons = new JPanel();

        JButton hostButton = new JButton("Создать лобби");
        hostButton.addActionListener(event -> hostAction.run());
        buttons.add(hostButton);

        JButton joinButton = new JButton("Присоединиться");
        joinButton.addActionListener(event -> joinAction.run());
        buttons.add(joinButton);

        buttons.add(localGameButton);

        return buttons;
    }

    private static void hostLobby(LobbyController lobby, String playerName, String portText, JLabel statusLabel,
                                  JButton localGameButton) {

        if (!localGameButton.isEnabled()) {
            return;
        }

        try {
            String name = readPlayerName(playerName);
            int port = readLobbyPort(portText);
            localGameButton.setEnabled(false);
            statusLabel.setText("Запуск лобби…");
            lobby.host(port, name);
        } catch (IllegalArgumentException exception) {
            statusLabel.setText(exception.getMessage());
        }
    }

    private static void joinLobby(LobbyController lobby, String playerName, String hostAddress, String portText,
                                  JLabel statusLabel, JButton localGameButton) {

        if (!localGameButton.isEnabled()) {
            return;
        }

        try {
            String name = readPlayerName(playerName);
            String address = hostAddress.strip();
            if (address.isEmpty()) {
                throw new IllegalArgumentException("Введите адрес хоста");
            }

            int port = readLobbyPort(portText);
            localGameButton.setEnabled(false);
            statusLabel.setText("Подключение к лобби…");
            lobby.join(address, port, name);
        } catch (IllegalArgumentException exception) {
            statusLabel.setText(exception.getMessage());
        }
    }

    private static String readPlayerName(String playerName) {

        String name = playerName.strip();

        if (name.isEmpty()) {
            throw new IllegalArgumentException("Введите имя игрока");
        }

        if (name.length() > MAX_PLAYER_NAME_LENGTH) {
            throw new IllegalArgumentException("Имя должно быть не длиннее " + MAX_PLAYER_NAME_LENGTH + " символов");
        }

        return name;
    }

    private static int readLobbyPort(String portText) {

        int port;

        try {
            port = Integer.parseInt(portText.strip());
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(INVALID_PORT_MESSAGE, exception);
        }

        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException(INVALID_PORT_MESSAGE);
        }
        return port;
    }

    private static JPanel createCharacterMenu(JFrame frame) {

        JPanel menu = new JPanel();
        UnitType[] characters = {UnitType.KAEL, UnitType.LYRA, UnitType.EIRA, UnitType.MORGAT};

        for (UnitType character : characters) {
            JButton button = new JButton(character.getDisplayName());
            button.addActionListener(event -> showPanel(frame, new GamePanel(createDemoMap(), character), GAME_TITLE));
            menu.add(button);
        }

        return menu;
    }

    private static void showPanel(JFrame frame, JPanel panel, String title) {
        frame.setTitle(title);
        frame.setContentPane(panel);
        frame.revalidate();
        frame.repaint();
    }

    private static Match createDemoMatch(GameMap map, GameMap arena) {
        Map<UnitType, PlayerPosition> startPositions = new HashMap<>();
        startPositions.put(UnitType.KAEL, new PlayerPosition(0, 0));
        startPositions.put(UnitType.LYRA, new PlayerPosition(0, 1));
        startPositions.put(UnitType.EIRA, new PlayerPosition(0, 2));
        startPositions.put(UnitType.MORGAT, new PlayerPosition(5, 7));

        Map<UnitType, PlayerPosition> arenaPositions = new HashMap<>();
        arenaPositions.put(UnitType.KAEL, new PlayerPosition(1, 1));
        arenaPositions.put(UnitType.LYRA, new PlayerPosition(1, 2));
        arenaPositions.put(UnitType.EIRA, new PlayerPosition(2, 1));
        arenaPositions.put(UnitType.MORGAT, new PlayerPosition(6, 6));

        List<PlayerPosition> campPositions = List.of(new PlayerPosition(5, 3), new PlayerPosition(2, 5));
        BasicAttack attack = new BasicAttack(DEMO_ATTACK_DAMAGE, DEMO_ATTACK_RANGE);
        return new Match(map, startPositions, new UnitBalance(), attack, DEMO_ATTACK_INTERVAL_MILLIS,
                arena, arenaPositions, campPositions);
    }

    private static GameMap createFinalArenaMap() {
        boolean open = true;
        boolean wall = false;
        boolean[][] cells = {
                {wall, wall, open, open, open, open, wall, wall},
                {wall, open, open, open, open, open, open, wall},
                {open, open, open, open, open, open, open, open},
                {open, open, open, open, open, open, open, open},
                {open, open, open, open, open, open, open, open},
                {open, open, open, open, open, open, open, open},
                {wall, open, open, open, open, open, open, wall},
                {wall, wall, open, open, open, open, wall, wall}
        };
        return new GameMap(cells);
    }

    private static GameMap createDemoMap() {
        boolean open = true;
        boolean wall = false;
        boolean[][] cells = {
                {open, open, open, open, open, open, open, open},
                {open, wall, wall, open, open, open, wall, open},
                {open, open, wall, open, open, open, wall, open},
                {open, open, open, open, wall, open, open, open},
                {open, wall, open, open, wall, wall, open, open},
                {open, open, open, open, open, open, open, open}
        };
        return new GameMap(cells);
    }
}
