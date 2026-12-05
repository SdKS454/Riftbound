package ru.itis;

import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

import ru.itis.game.GameMap;
import ru.itis.game.UnitType;
import ru.itis.ui.GamePanel;

public class Main {
    public static void main(String[] args) {

        SwingUtilities.invokeLater(() -> {
            JFrame frame = new JFrame("Riftbound — выбор героя");
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.setSize(800, 600);
            frame.setLocationRelativeTo(null);
            frame.setContentPane(createHeroMenu(frame));
            frame.setVisible(true);
        });

    }

    private static JPanel createHeroMenu(JFrame frame) {

        JPanel menu = new JPanel();
        UnitType[] heroes = {UnitType.KAEL, UnitType.LYRA, UnitType.EIRA};

        for (UnitType hero : heroes) {
            JButton button = new JButton(hero.getDisplayName());
            button.addActionListener(event -> {
                frame.setContentPane(new GamePanel(createDemoMap(), hero));
                frame.setTitle("Riftbound");
                frame.revalidate();
                frame.repaint();
            });
            menu.add(button);
        }

        return menu;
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
