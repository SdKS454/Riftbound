package ru.itis.game;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;


public class PathFinder {

    private static final int[][] NEIGHBOR_OFFSETS = {
            {-1, 0}, {1, 0}, {0, -1}, {0, 1}
    };

    private final GameMap map;

    public PathFinder(GameMap map) {

        if (map == null) {
            throw new IllegalArgumentException("The map is required");
        }

        this.map = map;
    }

    public List<PlayerPosition> findPath(PlayerPosition position, int targetRow, int targetColumn) {

        if (position == null) {
            throw new IllegalArgumentException("The starting position is required");
        }

        long roundedRow = Math.round(position.getRow());
        long roundedColumn = Math.round(position.getColumn());
        if (roundedRow < 0 || roundedRow >= map.getRowCount()
                || roundedColumn < 0 || roundedColumn >= map.getColumnCount()) {
            return new ArrayList<>();
        }

        int startRow = (int) roundedRow;
        int startColumn = (int) roundedColumn;
        if (!map.isWalkable(startRow, startColumn)) {
            return new ArrayList<>();
        }

        List<PlayerPosition> path = findPath(startRow, startColumn, targetRow, targetColumn);

        if (path.isEmpty() && (startRow != targetRow || startColumn != targetColumn)) {
            return path;
        }

        if (position.getRow() != startRow || position.getColumn() != startColumn) {
            path.add(0, new PlayerPosition(startRow, startColumn));
        }

        return path;
    }

    public List<PlayerPosition> findPath(int startRow, int startColumn, int targetRow, int targetColumn) {

        if (!map.isWalkable(startRow, startColumn) || !map.isWalkable(targetRow, targetColumn)) {
            return new ArrayList<>();
        }

        PlayerPosition start = new PlayerPosition(startRow, startColumn);
        // Для понимания запись previous[2][1] = (2, 0) будет означать, что в клетку (2, 1) мы пришли из (2, 0)
        PlayerPosition[][] previous = new PlayerPosition[map.getRowCount()][map.getColumnCount()];
        previous[startRow][startColumn] = start;

        Deque<PlayerPosition> queue = new ArrayDeque<>();
        queue.addLast(start);

        while (!queue.isEmpty()) {

            PlayerPosition current = queue.removeFirst();

            if (current.getRow() == targetRow && current.getColumn() == targetColumn) {
                return buildPath(previous, start, current);
            }

            addUnvisitedNeighbors(current, previous, queue);

        }

        return new ArrayList<>();
    }

    // Добавляем соседние клетки, в которые можем пойти
    private void addUnvisitedNeighbors(PlayerPosition current, PlayerPosition[][] previous,
                                       Deque<PlayerPosition> queue) {

        int row = (int) current.getRow();
        int column = (int) current.getColumn();

        for (int[] offset : NEIGHBOR_OFFSETS) {

            int nextRow = row + offset[0];
            int nextColumn = column + offset[1];

            if (map.isWalkable(nextRow, nextColumn) && previous[nextRow][nextColumn] == null) {
                previous[nextRow][nextColumn] = current;
                queue.addLast(new PlayerPosition(nextRow, nextColumn));
            }

        }
    }

    // Тут собираем путь до клетки, в которую кликнули, в обратном порядке через previous, то есть сначала кладем последнюю клетку
    // в которую мы должны прийти, потом по нашему previous смотрим, откуда мы пришли в эту клетку и так собираем путь до конца,
    // пока не дойдем до начальной клетки, откуда начали
    private List<PlayerPosition> buildPath(PlayerPosition[][] previous, PlayerPosition start,
                                           PlayerPosition target) {

        Deque<PlayerPosition> path = new ArrayDeque<>();

        PlayerPosition current = target;

        while (current != start) {
            path.addFirst(current);
            current = previous[(int) current.getRow()][(int) current.getColumn()];
        }

        return new ArrayList<>(path);
    }
}
