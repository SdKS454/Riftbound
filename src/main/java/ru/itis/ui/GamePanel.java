package ru.itis.ui;

import javax.swing.JPanel;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

import ru.itis.game.GameMap;

public class GamePanel extends JPanel {
    private static final int HALF_CELL_WIDTH = 32;
    private static final int HALF_CELL_HEIGHT = 16;
    private static final Color WALKABLE_COLOR = new Color(81, 122, 102);
    private static final Color WALL_COLOR = new Color(155, 112, 88);
    private static final Color SELECTED_COLOR = new Color(226, 195, 101);

    private final GameMap map;
    private int selectedRow = -1;
    private int selectedColumn = -1;

    public GamePanel(GameMap map) {
        if (map == null) {
            throw new IllegalArgumentException("The map is required");
        }
        this.map = map;
        setBackground(new Color(28, 32, 36));
        addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent event) {
                if (event.getButton() == MouseEvent.BUTTON1) {
                    selectCellAt(event.getX(), event.getY());
                }
            }
        });
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);

        int originX = getOriginX();
        int originY = getOriginY();

        Graphics2D canvas = (Graphics2D) graphics.create();
        try {
            for (int row = 0; row < map.getRowCount(); row++) {
                for (int column = 0; column < map.getColumnCount(); column++) {
                    int x = originX + (column - row) * HALF_CELL_WIDTH;
                    int y = originY + (column + row) * HALF_CELL_HEIGHT;
                    Color color = map.isWalkable(row, column) ? WALKABLE_COLOR : WALL_COLOR;
                    if (row == selectedRow && column == selectedColumn) {
                        color = SELECTED_COLOR;
                    }
                    drawCell(canvas, x, y, color);
                }
            }
        } finally {
            canvas.dispose();
        }
    }

    private int getOriginX() {
        int widthDifference = (map.getRowCount() - map.getColumnCount()) * HALF_CELL_WIDTH;
        return (getWidth() + widthDifference) / 2;
    }

    private int getOriginY() {
        int mapHeight = (map.getRowCount() + map.getColumnCount()) * HALF_CELL_HEIGHT;
        return (getHeight() - mapHeight) / 2 + HALF_CELL_HEIGHT;
    }

    private void selectCellAt(int x, int y) {
        double horizontalOffset = (x - getOriginX()) / (double) HALF_CELL_WIDTH;
        double verticalOffset = (y - getOriginY()) / (double) HALF_CELL_HEIGHT;
        int row = (int) Math.round((verticalOffset - horizontalOffset) / 2);
        int column = (int) Math.round((verticalOffset + horizontalOffset) / 2);

        if (map.isWalkable(row, column)) {
            selectedRow = row;
            selectedColumn = column;
            repaint();
        }
    }

    private void drawCell(Graphics2D canvas, int x, int y, Color color) {
        int[] xPoints = {x, x + HALF_CELL_WIDTH, x, x - HALF_CELL_WIDTH};
        int[] yPoints = {y - HALF_CELL_HEIGHT, y, y + HALF_CELL_HEIGHT, y};

        canvas.setColor(color);
        canvas.fillPolygon(xPoints, yPoints, xPoints.length);
        canvas.setColor(getBackground());
        canvas.drawPolygon(xPoints, yPoints, xPoints.length);
    }
}
