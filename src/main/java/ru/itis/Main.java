package ru.itis;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;

import ru.itis.game.GameMap;
import ru.itis.ui.GamePanel;

public class Main {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            JFrame frame = new JFrame("Riftbound");
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.setSize(800, 600);
            frame.setLocationRelativeTo(null);
            frame.getContentPane().add(new GamePanel(createDemoMap()));
            frame.setVisible(true);
        });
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
