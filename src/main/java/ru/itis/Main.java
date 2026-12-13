package ru.itis;

import ru.itis.game.*;
import ru.itis.ui.GameAudio;
import ru.itis.ui.LobbyController;

import javax.swing.*;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class Main {

    private static final String GAME_TITLE = "Riftbound";
    private static final String DEFAULT_HOST_ADDRESS = "127.0.0.1";
    private static final String DEFAULT_LOBBY_PORT = "5000";
    private static final String INVALID_PORT_MESSAGE = "Введите порт от 1 до 65535";
    private static final int MAX_PLAYER_NAME_LENGTH = 32;
    private static final double DEMO_ATTACK_DAMAGE = 25.0;
    private static final double MELEE_ATTACK_RANGE = Math.sqrt(2.0);
    private static final int DEMO_ATTACK_INTERVAL_MILLIS = 1_000;
    private static final Color MENU_BACKGROUND = new Color(17, 26, 30);
    private static final Color MENU_CARD = new Color(32, 46, 49);
    private static final Color MENU_TEXT = new Color(238, 235, 220);
    private static final Color MENU_GOLD = new Color(234, 187, 98);

    public static void main(String[] args) {

        SwingUtilities.invokeLater(() -> {
            GameAudio audio = new GameAudio();
            JFrame frame = new JFrame(GAME_TITLE);
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.addWindowListener(new WindowAdapter() {
                @Override
                public void windowClosing(WindowEvent event) {
                    audio.close();
                }
            });
            frame.setSize(800, 600);
            frame.setLocationRelativeTo(null);
            frame.setContentPane(createMainMenu(frame, audio));
            frame.setVisible(true);
            audio.showMenu();
        });

    }

    private static JPanel createMainMenu(JFrame frame, GameAudio audio) {

        JPanel menu = new JPanel(new GridBagLayout());
        menu.setBackground(MENU_BACKGROUND);
        JLabel statusLabel = createMenuLabel("");
        JButton hostButton = new JButton("Создать лобби");
        JButton joinButton = new JButton("Присоединиться");

        GameMap matchMap = createDevelopmentMap();
        GameMap arenaMap = createFinalArenaMap();
        LobbyController lobby = new LobbyController(frame, matchMap, arenaMap,
                () -> createDemoMatch(matchMap, arenaMap), audio, message -> {
            hostButton.setEnabled(true);
            joinButton.setEnabled(true);
            statusLabel.setText(message);
            if (frame.getContentPane() != menu) {
                showPanel(frame, menu, GAME_TITLE);
            }
        });

        menu.add(createMenuCard(createLobbyForm(lobby, hostButton, joinButton, statusLabel, audio), audio));

        return menu;
    }

    private static JPanel createMenuCard(JPanel lobbyForm, GameAudio audio) {
        JPanel card = new JPanel(new BorderLayout(0, 14));
        card.setBackground(MENU_CARD);
        card.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(91, 109, 105)),
                BorderFactory.createEmptyBorder(22, 24, 22, 24)));
        JLabel title = createMenuLabel("Riftbound");
        title.setFont(new Font(Font.SERIF, Font.BOLD, 34));
        title.setForeground(MENU_GOLD);
        card.add(title, BorderLayout.NORTH);
        card.add(lobbyForm, BorderLayout.CENTER);
        card.add(createAudioControls(audio), BorderLayout.SOUTH);
        return card;
    }

    private static JPanel createLobbyForm(LobbyController lobby, JButton hostButton, JButton joinButton,
                                          JLabel statusLabel, GameAudio audio) {

        JTextField nameField = new JTextField();
        JTextField addressField = new JTextField(DEFAULT_HOST_ADDRESS);
        JTextField portField = new JTextField(DEFAULT_LOBBY_PORT);

        JPanel form = new JPanel(new GridLayout(0, 1, 0, 6));
        form.setOpaque(false);
        form.add(createMenuLabel("Имя игрока"));
        form.add(nameField);
        form.add(createMenuLabel("Адрес хоста"));
        form.add(addressField);
        form.add(createMenuLabel("Порт"));
        form.add(portField);
        Runnable lockButtons = () -> {
            hostButton.setEnabled(false);
            joinButton.setEnabled(false);
        };
        hostButton.addActionListener(event -> {
            audio.playClick();
            hostLobby(lobby, nameField.getText(), portField.getText(), statusLabel, lockButtons);
        });
        joinButton.addActionListener(event -> {
            audio.playClick();
            joinLobby(lobby, nameField.getText(), addressField.getText(), portField.getText(), statusLabel, lockButtons);
        });
        JPanel buttons = new JPanel();
        buttons.setOpaque(false);
        buttons.add(hostButton);
        buttons.add(joinButton);
        form.add(buttons);
        form.add(statusLabel);

        return form;
    }

    private static JPanel createAudioControls(GameAudio audio) {
        JPanel controls = new JPanel(new GridLayout(2, 2, 6, 4));
        controls.setOpaque(false);
        JSlider music = new JSlider(0, 100, GameAudio.DEFAULT_MUSIC_VOLUME);
        music.setOpaque(false);
        music.addChangeListener(event -> audio.setMusicVolume(music.getValue()));
        JSlider effects = new JSlider(0, 100, GameAudio.DEFAULT_EFFECTS_VOLUME);
        effects.setOpaque(false);
        effects.addChangeListener(event -> audio.setEffectsVolume(effects.getValue()));
        JLabel musicLabel = createMenuLabel("Громкость музыки");
        musicLabel.setLabelFor(music);
        JLabel effectsLabel = createMenuLabel("Громкость эффектов");
        effectsLabel.setLabelFor(effects);
        controls.add(musicLabel);
        controls.add(music);
        controls.add(effectsLabel);
        controls.add(effects);
        return controls;
    }

    private static JLabel createMenuLabel(String text) {
        JLabel label = new JLabel(text);
        label.setForeground(MENU_TEXT);
        return label;
    }

    private static void hostLobby(LobbyController lobby, String playerName, String portText, JLabel statusLabel,
                                  Runnable lockButtons) {
        try {
            String name = readPlayerName(playerName);
            int port = readLobbyPort(portText);
            lockButtons.run();
            statusLabel.setText("Запуск лобби…");
            lobby.host(port, name);
        } catch (IllegalArgumentException exception) {
            statusLabel.setText(exception.getMessage());
        }
    }

    private static void joinLobby(LobbyController lobby, String playerName, String hostAddress, String portText,
                                  JLabel statusLabel, Runnable lockButtons) {
        try {
            String name = readPlayerName(playerName);
            String address = hostAddress.strip();
            if (address.isEmpty()) {
                throw new IllegalArgumentException("Введите адрес хоста");
            }

            int port = readLobbyPort(portText);
            lockButtons.run();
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

    private static void showPanel(JFrame frame, JPanel panel, String title) {
        frame.setTitle(title);
        frame.setContentPane(panel);
        frame.revalidate();
        frame.repaint();
    }

    private static Match createDemoMatch(GameMap map, GameMap arena) {
        Map<UnitType, PlayerPosition> startPositions = new HashMap<>();
        startPositions.put(UnitType.KAEL, new PlayerPosition(0, 0));
        startPositions.put(UnitType.LYRA, new PlayerPosition(1, 0));
        startPositions.put(UnitType.EIRA, new PlayerPosition(2, 0));
        startPositions.put(UnitType.MORGAT, new PlayerPosition(8, 12));

        Map<UnitType, PlayerPosition> arenaPositions = new HashMap<>();
        arenaPositions.put(UnitType.KAEL, new PlayerPosition(1, 1));
        arenaPositions.put(UnitType.LYRA, new PlayerPosition(1, 2));
        arenaPositions.put(UnitType.EIRA, new PlayerPosition(2, 1));
        arenaPositions.put(UnitType.MORGAT, new PlayerPosition(6, 6));

        List<PlayerPosition> campPositions = List.of(new PlayerPosition(3, 3), new PlayerPosition(7, 3),
                new PlayerPosition(3, 9), new PlayerPosition(7, 9));
        PlayerPosition goldenRiftPosition = new PlayerPosition(5, 6);
        BasicAttack attack = new BasicAttack(DEMO_ATTACK_DAMAGE, MELEE_ATTACK_RANGE);
        return new Match(map, startPositions, new UnitBalance(), attack, DEMO_ATTACK_INTERVAL_MILLIS,
                arena, arenaPositions, campPositions, goldenRiftPosition);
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

    private static GameMap createDevelopmentMap() {
        boolean open = true;
        boolean wall = false;
        boolean[][] half = {
                {open, open, open, wall, open, open},
                {open, wall, open, wall, open, wall},
                {open, open, open, open, open, open},
                {open, wall, open, open, wall, open},
                {open, open, open, open, open, open},
                {open, wall, wall, open, wall, open},
                {open, open, open, open, open, open},
                {open, wall, open, open, wall, open},
                {open, open, open, open, open, wall},
                {open, open, wall, open, open, open}
        };
        int halfWidth = half[0].length;
        boolean[][] cells = new boolean[half.length][2 * halfWidth + 1];
        for (int row = 0; row < half.length; row++) {
            cells[row][halfWidth] = open;
            for (int column = 0; column < halfWidth; column++) {
                cells[row][column] = half[row][column];
                cells[row][2 * halfWidth - column] = half[row][column];
            }
        }
        return new GameMap(cells);
    }
}
