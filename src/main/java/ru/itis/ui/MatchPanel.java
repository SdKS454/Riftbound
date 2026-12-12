package ru.itis.ui;

import ru.itis.game.GameMap;
import ru.itis.game.MatchPhase;
import ru.itis.game.MatchResult;
import ru.itis.game.MatchState;
import ru.itis.game.NeutralMonsterState;
import ru.itis.game.PlayerPosition;
import ru.itis.game.UnitType;

import javax.swing.AbstractAction;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

public final class MatchPanel extends JPanel {

    private static final int PADDING = 12;
    private static final int HEALTH_LINE_HEIGHT = 18;
    private static final int MAX_HALF_CELL_HEIGHT = 16;
    private static final int CHARACTER_DIAMETER = 18;
    private static final String CIRCULAR_STRIKE_ACTION = "circularStrike";
    private static final Color WALKABLE_COLOR = new Color(81, 122, 102);
    private static final Color WALL_COLOR = new Color(155, 112, 88);
    private static final Color DANGER_ZONE_COLOR = new Color(204, 48, 65, 135);
    private static final Color RESULT_BACKGROUND = new Color(66, 49, 31);
    private static final Color RESULT_TEXT_COLOR = new Color(255, 226, 172);
    private static final Color KAEL_COLOR = new Color(120, 190, 255);
    private static final Color LYRA_COLOR = new Color(212, 154, 252);
    private static final Color EIRA_COLOR = new Color(130, 228, 223);
    private static final Color MORGAT_COLOR = new Color(225, 91, 99);
    private static final Color NEUTRAL_MONSTER_COLOR = new Color(233, 177, 71);

    private final GameMap developmentMap;
    private final GameMap arenaMap;
    private GameMap map;
    private MatchState state;
    private MatchPhase drawnPhase;
    private Map<Point, List<UnitType>> drawnCharacterGroups;
    private Map<Integer, Point> drawnNeutralMonsterPositions;
    private int drawnMarkerSize;

    public MatchPanel(GameMap developmentMap, GameMap arenaMap, UnitType playerCharacter,
                      Consumer<PlayerPosition> moveAction, Consumer<UnitType> attackAction,
                      Consumer<Integer> neutralMonsterAttackAction, Runnable circularStrikeAction) {
        if (developmentMap == null || arenaMap == null) {
            throw new IllegalArgumentException("Both match maps are required");
        }
        if (playerCharacter == null || moveAction == null || attackAction == null
                || neutralMonsterAttackAction == null || circularStrikeAction == null) {
            throw new IllegalArgumentException("Character and match actions are required");
        }

        this.developmentMap = developmentMap;
        this.arenaMap = arenaMap;
        map = developmentMap;
        setBackground(new Color(28, 32, 36));
        addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent event) {
                handleMousePress(event, playerCharacter, moveAction, attackAction, neutralMonsterAttackAction);
            }
        });

        if (playerCharacter == UnitType.KAEL) {
            bindCircularStrike(circularStrikeAction);
        }
    }

    public void setMatchState(MatchState state) {
        if (state == null) {
            throw new IllegalArgumentException("Match state is required");
        }

        GameMap nextMap = state.getPhase() == MatchPhase.DEVELOPMENT ? developmentMap : arenaMap;
        int smallerSide = Math.min(nextMap.getRowCount(), nextMap.getColumnCount());
        if (state.getSafeZoneInset() > (smallerSide + 1) / 2) {
            throw new IllegalArgumentException("Zone is outside the arena bounds");
        }
        for (UnitType character : UnitType.values()) {
            if (!state.hasCharacter(character)) {
                continue;
            }
            if (isOutsideMap(state.getPosition(character), nextMap)) {
                throw new IllegalArgumentException("Position is outside the map for " + character);
            }
        }
        for (NeutralMonsterState monster : state.getNeutralMonsterStates()) {
            if (isOutsideMap(monster.getPosition(), nextMap)) {
                throw new IllegalArgumentException("Neutral monster position is outside the map");
            }
        }

        this.state = state;
        map = nextMap;
        repaint();
    }

    private boolean isOutsideMap(PlayerPosition position, GameMap map) {
        return position.getRow() > map.getRowCount() - 1 || position.getColumn() > map.getColumnCount() - 1;
    }

    Optional<MatchPhase> getDrawnPhase() {
        if (state == null || state.getResult() != MatchResult.IN_PROGRESS || state.getPhase() != drawnPhase) {
            return Optional.empty();
        }
        return Optional.of(drawnPhase);
    }

    private void bindCircularStrike(Runnable circularStrikeAction) {
        getInputMap(WHEN_IN_FOCUSED_WINDOW).put(
                KeyStroke.getKeyStroke(KeyEvent.VK_W, 0, true),
                CIRCULAR_STRIKE_ACTION
        );

        getActionMap().put(CIRCULAR_STRIKE_ACTION, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                if (getDrawnPhase().isPresent() && isLivingCharacter(UnitType.KAEL)) {
                    circularStrikeAction.run();
                }
            }
        });
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        Graphics2D canvas = (Graphics2D) graphics.create();

        try {
            drawPhase(canvas);
            drawHealth(canvas);
            drawBattlefield(canvas);
        } finally {
            canvas.dispose();
        }
    }

    private void drawPhase(Graphics2D canvas) {
        int y = PADDING + HEALTH_LINE_HEIGHT;
        canvas.setColor(Color.WHITE);
        if (state == null) {
            canvas.drawString("Ожидание состояния матча", PADDING, y);
            return;
        }
        if (state.getResult() != MatchResult.IN_PROGRESS) {
            drawResult(canvas, state.getResult(), y);
            return;
        }

        String label;
        if (state.getPhase() == MatchPhase.DEVELOPMENT) {
            label = "Развитие — " + state.getRemainingPhaseSeconds() + " с";
        } else if (state.getPhase() == MatchPhase.FINAL_PREPARATION) {
            label = "Подготовка на арене — " + state.getRemainingPhaseSeconds() + " с";
        } else {
            label = "Финальный бой";
        }
        canvas.drawString(label, PADDING, y);
    }

    private void drawResult(Graphics2D canvas, MatchResult result, int y) {
        canvas.setColor(RESULT_BACKGROUND);
        canvas.fillRect(0, 0, getWidth(), y + PADDING / 2);
        canvas.setColor(RESULT_TEXT_COLOR);

        String label = "Ничья";
        if (result == MatchResult.HEROES_WIN) {
            label = "Победа героев";
        } else if (result == MatchResult.MORGAT_WINS) {
            label = "Победа Моргата";
        }
        canvas.drawString(label, PADDING, y);
    }

    private void drawHealth(Graphics2D canvas) {
        if (state == null) {
            return;
        }

        int y = PADDING + 2 * HEALTH_LINE_HEIGHT;
        for (UnitType character : UnitType.values()) {
            if (!state.hasCharacter(character)) {
                continue;
            }
            canvas.setColor(getCharacterColor(character));
            int respawnSeconds = state.getRemainingRespawnSeconds(character);
            long hp = (long) Math.ceil(state.getCurrentHp(character));
            String health = respawnSeconds > 0 ? "Возрождение через " + respawnSeconds + " с" : "HP " + hp;
            canvas.drawString(character.getDisplayName() + " — " + health, PADDING, y);
            y += HEALTH_LINE_HEIGHT;
        }
    }

    private void drawBattlefield(Graphics2D canvas) {
        drawnPhase = null;
        drawnCharacterGroups = null;
        drawnNeutralMonsterPositions = null;
        int halfCellHeight = getHalfCellHeight();
        if (halfCellHeight <= 0) {
            return;
        }

        int originX = getOriginX(halfCellHeight);
        int originY = getOriginY(halfCellHeight);
        drawMap(canvas, originX, originY, halfCellHeight);
        if (state != null) {
            int markerSize = getCharacterDiameter(halfCellHeight);
            drawNeutralMonsters(canvas, originX, originY, halfCellHeight, markerSize);
            drawCharacters(canvas, originX, originY, halfCellHeight, markerSize);
            drawnMarkerSize = markerSize;
            drawnPhase = state.getPhase();
        }
    }

    private void drawMap(Graphics2D canvas, int originX, int originY, int halfCellHeight) {
        int safeZoneInset = state == null ? 0 : state.getSafeZoneInset();
        for (int row = 0; row < map.getRowCount(); row++) {
            for (int column = 0; column < map.getColumnCount(); column++) {
                int x = toScreenX(row, column, originX, halfCellHeight);
                int y = toScreenY(row, column, originY, halfCellHeight);
                Color color = map.isWalkable(row, column) ? WALKABLE_COLOR : WALL_COLOR;
                boolean dangerous = row < safeZoneInset || row >= map.getRowCount() - safeZoneInset
                        || column < safeZoneInset || column >= map.getColumnCount() - safeZoneInset;
                drawCell(canvas, x, y, halfCellHeight, color, dangerous);
            }
        }
    }

    private void drawCell(Graphics2D canvas, int x, int y, int halfCellHeight, Color color, boolean dangerous) {
        int halfCellWidth = 2 * halfCellHeight;
        int[] xPoints = {x, x + halfCellWidth, x, x - halfCellWidth};
        int[] yPoints = {y - halfCellHeight, y, y + halfCellHeight, y};

        canvas.setColor(color);
        canvas.fillPolygon(xPoints, yPoints, xPoints.length);
        if (dangerous) {
            canvas.setColor(DANGER_ZONE_COLOR);
            canvas.fillPolygon(xPoints, yPoints, xPoints.length);
        }
        canvas.setColor(getBackground());
        canvas.drawPolygon(xPoints, yPoints, xPoints.length);
    }

    private void drawNeutralMonsters(Graphics2D canvas, int originX, int originY, int halfCellHeight, int size) {
        drawnNeutralMonsterPositions = new HashMap<>();
        List<NeutralMonsterState> monsters = state.getNeutralMonsterStates();
        for (int index = 0; index < monsters.size(); index++) {
            NeutralMonsterState monster = monsters.get(index);
            double hp = monster.getCurrentHp();
            if (hp <= 0) {
                continue;
            }

            PlayerPosition position = monster.getPosition();
            int left = toScreenX(position.getRow(), position.getColumn(), originX, halfCellHeight) - size / 2;
            int top = toScreenY(position.getRow(), position.getColumn(), originY, halfCellHeight) - size / 2;
            canvas.setColor(NEUTRAL_MONSTER_COLOR);
            canvas.fillRect(left, top, size, size);
            drawnNeutralMonsterPositions.put(index, new Point(left, top));

            String label = "HP " + (long) Math.ceil(hp);
            canvas.setColor(Color.WHITE);
            canvas.drawString(label, left, top - 3);
        }
    }

    private void drawCharacters(Graphics2D canvas, int originX, int originY, int halfCellHeight, int diameter) {
        Map<Point, List<UnitType>> groups = groupCharacters(originX, originY, halfCellHeight);
        for (Map.Entry<Point, List<UnitType>> group : groups.entrySet()) {
            if (group.getValue().size() == 1) {
                drawCharacterGroup(canvas, group.getKey(), group.getValue(), diameter);
            }
        }
        for (Map.Entry<Point, List<UnitType>> group : groups.entrySet()) {
            if (group.getValue().size() > 1) {
                drawCharacterGroup(canvas, group.getKey(), group.getValue(), diameter);
            }
        }
        drawnCharacterGroups = groups;
    }

    private Map<Point, List<UnitType>> groupCharacters(int originX, int originY, int halfCellHeight) {
        Map<Point, List<UnitType>> groups = new HashMap<>();
        for (UnitType character : UnitType.values()) {
            if (!isLivingCharacter(character)) {
                continue;
            }

            PlayerPosition position = state.getPosition(character);
            int x = toScreenX(position.getRow(), position.getColumn(), originX, halfCellHeight);
            int y = toScreenY(position.getRow(), position.getColumn(), originY, halfCellHeight);
            Point center = new Point(x, y);
            List<UnitType> characters = groups.get(center);
            if (characters == null) {
                characters = new ArrayList<>();
                groups.put(center, characters);
            }
            characters.add(character);
        }
        return groups;
    }

    private void drawCharacterGroup(Graphics2D canvas, Point center, List<UnitType> characters, int diameter) {
        int markerDiameter = getMarkerDiameter(diameter, characters.size());
        int x = getFirstMarkerX(center.x, markerDiameter, characters.size());
        int y = center.y - markerDiameter / 2;

        for (UnitType character : characters) {
            canvas.setColor(getCharacterColor(character));
            if (markerDiameter == 1) {
                canvas.fillRect(x, y, 1, 1);
            } else {
                canvas.fillOval(x, y, markerDiameter, markerDiameter);
            }
            x += markerDiameter + 1;
        }
    }

    private void handleMousePress(MouseEvent event, UnitType playerCharacter, Consumer<PlayerPosition> moveAction,
                                  Consumer<UnitType> attackAction, Consumer<Integer> neutralMonsterAttackAction) {
        int halfCellHeight = getHalfCellHeight();
        if (getDrawnPhase().isEmpty() || !isLivingCharacter(playerCharacter) || halfCellHeight <= 0) {
            return;
        }

        if (event.getButton() == MouseEvent.BUTTON1) {
            findMoveTarget(event.getPoint(), halfCellHeight).ifPresent(moveAction);
        } else if (event.getButton() == MouseEvent.BUTTON3) {
            handleAttackPress(event.getPoint(), playerCharacter, attackAction, neutralMonsterAttackAction);
        }
    }

    private void handleAttackPress(Point click, UnitType playerCharacter, Consumer<UnitType> attackAction,
                                   Consumer<Integer> neutralMonsterAttackAction) {
        Optional<UnitType> character = findAttackTarget(click).filter(target -> target != playerCharacter);
        if (character.isPresent()) {
            character.filter(target -> isLivingCharacter(target)).ifPresent(attackAction);
        } else {
            findNeutralMonsterAttackTarget(click).ifPresent(neutralMonsterAttackAction);
        }
    }

    private boolean isLivingCharacter(UnitType character) {
        return state != null && state.hasCharacter(character) && state.getCurrentHp(character) > 0;
    }

    private Optional<PlayerPosition> findMoveTarget(Point click, int halfCellHeight) {
        double horizontalOffset = (click.x - getOriginX(halfCellHeight)) / (2.0 * halfCellHeight);
        double verticalOffset = (click.y - getOriginY(halfCellHeight)) / (double) halfCellHeight;
        int row = (int) Math.round((verticalOffset - horizontalOffset) / 2);
        int column = (int) Math.round((verticalOffset + horizontalOffset) / 2);

        if (!map.isWalkable(row, column)) {
            return Optional.empty();
        }
        return Optional.of(new PlayerPosition(row, column));
    }

    private Optional<UnitType> findAttackTarget(Point click) {
        if (drawnCharacterGroups == null) {
            return Optional.empty();
        }
        Optional<UnitType> target = Optional.empty();
        boolean foundGroup = false;

        for (Map.Entry<Point, List<UnitType>> group : drawnCharacterGroups.entrySet()) {
            boolean multipleCharacters = group.getValue().size() > 1;
            if (foundGroup && !multipleCharacters) {
                continue;
            }
            Optional<UnitType> clickedCharacter = findMarkerAt(click, group.getKey(), group.getValue(),
                    drawnMarkerSize);
            if (clickedCharacter.isPresent()) {
                target = clickedCharacter;
                foundGroup = multipleCharacters;
            }
        }
        return target;
    }

    private Optional<Integer> findNeutralMonsterAttackTarget(Point click) {
        if (drawnNeutralMonsterPositions == null || state == null) {
            return Optional.empty();
        }

        List<NeutralMonsterState> monsters = state.getNeutralMonsterStates();
        for (int index = monsters.size() - 1; index >= 0; index--) {
            Point topLeft = drawnNeutralMonsterPositions.get(index);
            if (topLeft != null && isInsideNeutralMonsterMarker(click, topLeft)) {
                return monsters.get(index).getCurrentHp() > 0 ? Optional.of(index) : Optional.empty();
            }
        }
        return Optional.empty();
    }

    private boolean isInsideNeutralMonsterMarker(Point click, Point topLeft) {
        return click.x >= topLeft.x && click.x < topLeft.x + drawnMarkerSize
                && click.y >= topLeft.y && click.y < topLeft.y + drawnMarkerSize;
    }

    private Optional<UnitType> findMarkerAt(Point click, Point center, List<UnitType> characters, int diameter) {
        int markerDiameter = getMarkerDiameter(diameter, characters.size());
        int x = getFirstMarkerX(center.x, markerDiameter, characters.size());
        int y = center.y - markerDiameter / 2;

        for (UnitType character : characters) {
            if (isInsideMarker(click, x, y, markerDiameter)) {
                return Optional.of(character);
            }
            x += markerDiameter + 1;
        }
        return Optional.empty();
    }

    private boolean isInsideMarker(Point click, int x, int y, int diameter) {
        double radius = diameter / 2.0;
        double dx = click.x + 0.5 - x - radius;
        double dy = click.y + 0.5 - y - radius;
        return dx * dx + dy * dy <= radius * radius;
    }

    private int getHalfCellHeight() {
        int cellSpan = map.getRowCount() + map.getColumnCount();
        return Math.min(MAX_HALF_CELL_HEIGHT,
                Math.min((getWidth() - 2 * PADDING) / (2 * cellSpan), getAvailableMapHeight() / cellSpan));
    }

    private int getOriginX(int halfCellHeight) {
        return getWidth() / 2 + (map.getRowCount() - map.getColumnCount()) * halfCellHeight;
    }

    private int getOriginY(int halfCellHeight) {
        int mapHeight = (map.getRowCount() + map.getColumnCount()) * halfCellHeight;
        return getMapTop() + (getAvailableMapHeight() - mapHeight) / 2 + halfCellHeight;
    }

    private int getAvailableMapHeight() {
        return getHeight() - getMapTop() - PADDING;
    }

    private int getMapTop() {
        return 2 * PADDING + (UnitType.values().length + 1) * HEALTH_LINE_HEIGHT;
    }

    private int getCharacterDiameter(int halfCellHeight) {
        return Math.min(CHARACTER_DIAMETER, 2 * halfCellHeight);
    }

    private int getMarkerDiameter(int diameter, int characterCount) {
        return Math.max(1, (diameter - (characterCount - 1)) / characterCount);
    }

    private int getFirstMarkerX(int centerX, int markerDiameter, int characterCount) {
        int groupWidth = markerDiameter * characterCount + characterCount - 1;
        return centerX - groupWidth / 2;
    }

    private int toScreenX(double row, double column, int originX, int halfCellHeight) {
        return (int) Math.round(originX + (column - row) * 2 * halfCellHeight);
    }

    private int toScreenY(double row, double column, int originY, int halfCellHeight) {
        return (int) Math.round(originY + (column + row) * halfCellHeight);
    }

    private Color getCharacterColor(UnitType character) {
        if (character == UnitType.KAEL) {
            return KAEL_COLOR;
        }
        if (character == UnitType.LYRA) {
            return LYRA_COLOR;
        }
        if (character == UnitType.EIRA) {
            return EIRA_COLOR;
        }
        return MORGAT_COLOR;
    }
}
