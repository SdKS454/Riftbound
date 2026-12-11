package ru.itis;

import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import java.awt.GridLayout;

import ru.itis.game.GameMap;
import ru.itis.game.UnitType;
import ru.itis.ui.GamePanel;
import ru.itis.ui.LobbyController;

public class Main {

    private static final String GAME_TITLE = "Riftbound";
    private static final String DEFAULT_HOST_ADDRESS = "127.0.0.1";
    private static final String DEFAULT_LOBBY_PORT = "5000";
    private static final String INVALID_PORT_MESSAGE = "Введите порт от 1 до 65535";
    private static final int MAX_PLAYER_NAME_LENGTH = 32;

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
        JButton localGameButton = new JButton("Локальная игра");

        localGameButton.addActionListener(event -> {
            if (localGameButton.isEnabled()) {
                localGameButton.setEnabled(false);
                showPanel(frame, createCharacterMenu(frame), "Riftbound — выбор персонажа");
            }
        });

        LobbyController lobby = new LobbyController(frame, () -> {
            localGameButton.setEnabled(true);
            showPanel(frame, menu, GAME_TITLE);
        });

        menu.add(createLobbyForm(lobby, localGameButton));

        return menu;
    }

    private static JPanel createLobbyForm(LobbyController lobby, JButton localGameButton) {

        JTextField nameField = new JTextField();
        JTextField addressField = new JTextField(DEFAULT_HOST_ADDRESS);
        JTextField portField = new JTextField(DEFAULT_LOBBY_PORT);
        JLabel errorLabel = new JLabel();

        JPanel form = new JPanel(new GridLayout(0, 1, 0, 6));
        form.add(new JLabel("Имя игрока"));
        form.add(nameField);
        form.add(new JLabel("Адрес хоста"));
        form.add(addressField);
        form.add(new JLabel("Порт"));
        form.add(portField);
        form.add(createMainMenuButtons(
                () -> hostLobby(lobby, nameField.getText(), portField.getText(), errorLabel, localGameButton),
                () -> joinLobby(lobby, nameField.getText(), addressField.getText(), portField.getText(),
                        errorLabel, localGameButton),
                localGameButton));

        form.add(errorLabel);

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

    private static void hostLobby(LobbyController lobby, String playerName, String portText, JLabel errorLabel,
                                  JButton localGameButton) {

        if (!localGameButton.isEnabled()) {
            return;
        }

        try {
            String name = readPlayerName(playerName);
            int port = readLobbyPort(portText);
            localGameButton.setEnabled(false);
            lobby.host(port, name);
            errorLabel.setText("");
        } catch (IllegalArgumentException exception) {
            errorLabel.setText(exception.getMessage());
        }
    }

    private static void joinLobby(LobbyController lobby, String playerName, String hostAddress, String portText,
                                  JLabel errorLabel, JButton localGameButton) {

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
            lobby.join(address, port, name);
            errorLabel.setText("");
        } catch (IllegalArgumentException exception) {
            errorLabel.setText(exception.getMessage());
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
