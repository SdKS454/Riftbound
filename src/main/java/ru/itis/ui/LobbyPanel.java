package ru.itis.ui;

import ru.itis.game.UnitType;

import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public final class LobbyPanel extends JPanel {

    private final JTextArea playerList = new JTextArea();
    private final JTextArea selectionMessage = new JTextArea(1, 0);
    private final List<JButton> characterButtons = new ArrayList<>();
    private final JButton cancelSelectionButton = new JButton("Отменить выбор");
    private final JPanel actionButtons = new JPanel(new GridLayout(1, 0));

    public LobbyPanel(Runnable leaveAction) {

        super(new BorderLayout());

        if (leaveAction == null) {
            throw new IllegalArgumentException("Leave action is required");
        }

        playerList.setEditable(false);
        add(playerList, BorderLayout.CENTER);

        JButton leaveButton = new JButton("Выйти из лобби");
        leaveButton.addActionListener(event -> leaveAction.run());
        actionButtons.add(leaveButton);
        add(actionButtons, BorderLayout.SOUTH);
    }

    public LobbyPanel(Runnable leaveAction, Consumer<UnitType> selectCharacterAction) {

        this(leaveAction);

        add(createSelectionPanel(selectCharacterAction), BorderLayout.NORTH);

    }

    public LobbyPanel(Runnable leaveAction, Consumer<UnitType> selectCharacterAction, Runnable cancelSelectionAction) {

        this(leaveAction);

        if (cancelSelectionAction == null) {
            throw new IllegalArgumentException("Cancel selection action is required");
        }

        JPanel selectionPanel = createSelectionPanel(selectCharacterAction);

        cancelSelectionButton.setEnabled(false);
        cancelSelectionButton.addActionListener(event -> cancelSelectionAction.run());

        selectionPanel.add(cancelSelectionButton, BorderLayout.SOUTH);
        add(selectionPanel, BorderLayout.NORTH);

    }

    public LobbyPanel(Runnable leaveAction, Consumer<UnitType> selectCharacterAction, Runnable cancelSelectionAction,
                      Runnable startMatchAction) {

        this(leaveAction, selectCharacterAction, cancelSelectionAction);

        if (startMatchAction == null) {
            throw new IllegalArgumentException("Start match action is required");
        }

        JButton startButton = new JButton("Начать матч");
        startButton.addActionListener(event -> startMatchAction.run());
        actionButtons.add(startButton, 0);

    }

    public void setPlayers(List<String> players) {
        setPlayers(players, new HashMap<>());
    }

    public void setPlayers(List<String> players, Map<String, UnitType> selectedCharacters) {

        if (players == null) {
            throw new IllegalArgumentException("Players are required");
        }

        if (selectedCharacters == null) {
            throw new IllegalArgumentException("Character selections are required");
        }

        StringBuilder names = new StringBuilder();

        for (String player : players) {
            names.append(formatPlayer(player, selectedCharacters)).append('\n');
        }

        playerList.setText(names.toString());

        boolean canSelect = !players.isEmpty();

        for (JButton button : characterButtons) {
            button.setEnabled(canSelect);
        }

        if (!canSelect) {
            setCancelSelectionEnabled(false);
        }

    }

    public void setCancelSelectionEnabled(boolean enabled) {
        cancelSelectionButton.setEnabled(enabled);
    }

    public void setSelectionMessage(String message) {
        selectionMessage.setText(message == null ? "" : singleLine(message));
    }

    private JPanel createSelectionPanel(Consumer<UnitType> selectCharacterAction) {

        if (selectCharacterAction == null) {
            throw new IllegalArgumentException("Character selection action is required");
        }

        selectionMessage.setEditable(false);
        JPanel selectionPanel = new JPanel(new BorderLayout());
        selectionPanel.add(createCharacterButtons(selectCharacterAction), BorderLayout.NORTH);
        selectionPanel.add(selectionMessage, BorderLayout.CENTER);

        return selectionPanel;

    }

    private JPanel createCharacterButtons(Consumer<UnitType> selectCharacterAction) {

        JPanel choices = new JPanel(new GridLayout(2, 2));

        for (UnitType character : UnitType.values()) {
            JButton button = new JButton(character.getDisplayName());
            button.setEnabled(false);
            button.addActionListener(event -> selectCharacterAction.accept(character));
            characterButtons.add(button);
            choices.add(button);
        }

        return choices;

    }

    private String formatPlayer(String player, Map<String, UnitType> selectedCharacters) {

        if (player == null) {
            throw new IllegalArgumentException("Player name is required");
        }

        String displayName = singleLine(player);

        UnitType character = selectedCharacters.get(player);

        if (character == null) {
            return displayName;
        }

       return displayName + " — " + character.getDisplayName();

    }

    private String singleLine(String text) {
        return text.replace('\r', ' ').replace('\n', ' ').replace('\t', ' ');
    }
}
