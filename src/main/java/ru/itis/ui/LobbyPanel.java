package ru.itis.ui;

import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import java.awt.BorderLayout;
import java.util.List;

public final class LobbyPanel extends JPanel {

    private final JTextArea playerList = new JTextArea();

    public LobbyPanel(Runnable leaveAction) {

        super(new BorderLayout());

        if (leaveAction == null) {
            throw new IllegalArgumentException("Leave action is required");
        }

        playerList.setEditable(false);
        add(playerList, BorderLayout.CENTER);

        JButton leaveButton = new JButton("Выйти из лобби");
        leaveButton.addActionListener(event -> leaveAction.run());
        add(leaveButton, BorderLayout.SOUTH);
    }

    public void setPlayers(List<String> players) {

        if (players == null) {
            throw new IllegalArgumentException("Players are required");
        }

        StringBuilder names = new StringBuilder();
        for (String player : players) {
            if (player == null) {
                throw new IllegalArgumentException("Player name is required");
            }

            String displayName = player.replace('\r', ' ').replace('\n', ' ');
            names.append(displayName).append('\n');
        }

        playerList.setText(names.toString());
    }
}
