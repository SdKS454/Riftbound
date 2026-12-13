package ru.itis.ui;

import ru.itis.game.UnitType;

import javax.swing.*;
import java.awt.*;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public final class LobbyPanel extends JPanel {

    private static final int PLAYER_SLOTS = 4;
    private static final Color SURFACE = new Color(31, 44, 49);
    private static final Color EDGE = new Color(77, 99, 102);

    private final JLabel rosterTitle = label("Игроки 0 / 4", Font.BOLD, 16, MatchArt.TEXT);
    private final JLabel selectionMessage = label(" ", Font.PLAIN, 13, MatchArt.GOLD);
    private final JPanel roster = new JPanel(new GridLayout(2, 2, 10, 10));
    private final JPanel actionButtons = new JPanel(new GridLayout(1, 0, 10, 0));
    private final Map<UnitType, JButton> characterButtons = new EnumMap<>(UnitType.class);
    private final JButton cancelSelectionButton = button("Отменить выбор", MatchArt.MUTED_TEXT);
    private JButton startButton;

    public LobbyPanel(Runnable leaveAction) {
        super(new BorderLayout(0, 14));
        if (leaveAction == null) {
            throw new IllegalArgumentException("Leave action is required");
        }

        setBackground(new Color(17, 26, 30));
        setBorder(BorderFactory.createEmptyBorder(18, 22, 18, 22));
        roster.setOpaque(false);
        add(createRosterPanel(), BorderLayout.CENTER);

        JButton leaveButton = button("Выйти из лобби", MatchArt.MUTED_TEXT);
        leaveButton.addActionListener(event -> leaveAction.run());
        actionButtons.setOpaque(false);
        actionButtons.add(leaveButton);
        add(actionButtons, BorderLayout.SOUTH);
        setPlayers(List.of());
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
        selectionPanel.add(cancelSelectionButton, BorderLayout.EAST);
        add(selectionPanel, BorderLayout.NORTH);
    }

    public LobbyPanel(Runnable leaveAction, Consumer<UnitType> selectCharacterAction, Runnable cancelSelectionAction,
                      Runnable startMatchAction) {
        this(leaveAction, selectCharacterAction, cancelSelectionAction);
        if (startMatchAction == null) {
            throw new IllegalArgumentException("Start match action is required");
        }

        startButton = button("Начать матч", MatchArt.GOLD);
        startButton.setEnabled(false);
        startButton.addActionListener(event -> startMatchAction.run());
        actionButtons.add(startButton, 0);
    }

    private static JButton button(String text, Color accent) {
        JButton button = new JButton(text);
        button.setBackground(SURFACE);
        button.setForeground(accent);
        button.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(accent.darker()),
                BorderFactory.createEmptyBorder(8, 12, 8, 12)));
        return button;
    }

    private static JLabel label(String text, int style, int size, Color color) {
        JLabel label = new JLabel(text);
        label.setForeground(color);
        label.setFont(label.getFont().deriveFont(style, (float) size));
        return label;
    }

    public void setPlayers(List<String> players) {
        setPlayers(players, Map.of());
    }

    public void setPlayers(List<String> players, Map<String, UnitType> selectedCharacters) {
        if (players == null || players.size() > PLAYER_SLOTS || selectedCharacters == null) {
            throw new IllegalArgumentException("Up to four players and their selections are required");
        }

        renderRoster(players, selectedCharacters);
        for (Map.Entry<UnitType, JButton> entry : characterButtons.entrySet()) {
            boolean available = !selectedCharacters.containsValue(entry.getKey());
            entry.getValue().setEnabled(!players.isEmpty() && available);
            entry.getValue().setToolTipText(available ? null : "Персонаж занят");
        }

        if (startButton != null) {
            startButton.setEnabled(players.size() == PLAYER_SLOTS && selectedCharacters.size() == PLAYER_SLOTS);
        }
        if (players.isEmpty()) {
            setCancelSelectionEnabled(false);
        }
    }

    public void setCancelSelectionEnabled(boolean enabled) {
        cancelSelectionButton.setEnabled(enabled);
    }

    public void setSelectionMessage(String message) {
        selectionMessage.setText(message == null ? " " : " " + singleLine(message));
    }

    private JPanel createRosterPanel() {
        JPanel panel = new JPanel(new BorderLayout(0, 8));
        panel.setOpaque(false);
        panel.add(rosterTitle, BorderLayout.NORTH);
        panel.add(roster, BorderLayout.CENTER);
        return panel;
    }

    private JPanel createSelectionPanel(Consumer<UnitType> selectCharacterAction) {
        if (selectCharacterAction == null) {
            throw new IllegalArgumentException("Character selection action is required");
        }

        JPanel panel = new JPanel(new BorderLayout(10, 8));
        panel.setOpaque(false);
        JPanel choices = new JPanel(new GridLayout(2, 2, 10, 7));
        choices.setOpaque(false);
        for (UnitType character : UnitType.values()) {
            JButton choice = button(character.getDisplayName(), MatchArt.characterColor(character));
            choice.setIcon(MatchArt.createPortraitIcon(character, 34));
            choice.setHorizontalAlignment(SwingConstants.LEADING);
            choice.setEnabled(false);
            choice.addActionListener(event -> selectCharacterAction.accept(character));
            characterButtons.put(character, choice);
            choices.add(choice);
        }
        panel.add(choices, BorderLayout.CENTER);
        panel.add(selectionMessage, BorderLayout.SOUTH);
        return panel;
    }

    private void renderRoster(List<String> players, Map<String, UnitType> characters) {
        roster.removeAll();
        int ready = 0;
        for (String player : players) {
            if (player == null) {
                throw new IllegalArgumentException("Player name is required");
            }
            UnitType character = characters.get(player);
            roster.add(createPlayerCard(singleLine(player), character));
            if (character != null) {
                ready++;
            }
        }
        for (int index = players.size(); index < PLAYER_SLOTS; index++) {
            roster.add(createPlayerCard(null, null));
        }
        rosterTitle.setText("Игроки " + players.size() + " / " + PLAYER_SLOTS + "   ·   Выбрали героя " + ready);
        roster.revalidate();
        roster.repaint();
    }

    private JPanel createPlayerCard(String player, UnitType character) {
        JPanel card = new JPanel(new GridLayout(2, 1, 0, 2));
        card.setBackground(SURFACE);
        Color accent = character == null ? EDGE : MatchArt.characterColor(character);
        card.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(accent),
                BorderFactory.createEmptyBorder(8, 12, 8, 12)));
        JLabel name = label(player == null ? "Свободное место" : " " + player, Font.BOLD, 15, MatchArt.TEXT);
        card.add(name);

        String status = player == null ? "Ожидаем игрока" : "Выбирает персонажа";
        JLabel detail = label(character == null ? status : character.getDisplayName(), Font.PLAIN, 13,
                character == null ? MatchArt.MUTED_TEXT : accent);
        if (character != null) {
            detail.setIcon(MatchArt.createPortraitIcon(character, 24));
        }
        card.add(detail);
        return card;
    }

    private String singleLine(String text) {
        return text.replace('\r', ' ').replace('\n', ' ').replace('\t', ' ');
    }
}
