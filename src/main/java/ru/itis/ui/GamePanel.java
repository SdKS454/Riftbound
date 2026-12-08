package ru.itis.ui;

import javax.swing.AbstractAction;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.Timer;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;

import ru.itis.game.BasicAttack;
import ru.itis.game.GameMap;
import ru.itis.game.Health;
import ru.itis.game.HeroProgress;
import ru.itis.game.NeutralMonster;
import ru.itis.game.PathFinder;
import ru.itis.game.PlayerMovement;
import ru.itis.game.PlayerPosition;
import ru.itis.game.Unit;
import ru.itis.game.UnitBalance;
import ru.itis.game.UnitType;
import ru.itis.game.ability.CircularStrike;
import ru.itis.game.ability.CrushingBlow;
import ru.itis.game.ability.IceSeal;
import ru.itis.game.ability.ShadowStep;


public class GamePanel extends JPanel {

    private static final int HALF_CELL_WIDTH = 32;
    private static final int HALF_CELL_HEIGHT = 16;
    private static final int PLAYER_DIAMETER = 18;
    private static final int OPPONENT_DIAMETER = 24;
    private static final int NORMAL_MONSTER_DIAMETER = 22;
    private static final int HP_LABEL_SPACING = 18;
    private static final int HERO_PROGRESS_LABEL_X = 16;
    private static final int HERO_PROGRESS_LABEL_Y = 24;
    private static final int MOVEMENT_DELAY_MS = 16;
    private static final double MOVEMENT_STEP = 0.05;
    private static final int PLAYER_START_ROW = 0;
    private static final int PLAYER_START_COLUMN = 0;
    private static final int OPPONENT_ROW = 0;
    private static final int OPPONENT_COLUMN = 2;
    private static final int NORMAL_MONSTER_ROW = 5;
    private static final int NORMAL_MONSTER_COLUMN = 3;
    private static final int RESPAWN_DELAY_MS = 5_000;
    private static final double DEMO_ATTACK_DAMAGE = 25;
    private static final double DEMO_ATTACK_RANGE = 1;
    private static final String CIRCULAR_STRIKE_ACTION = "circularStrike";
    private static final String SHADOW_STEP_ACTION = "shadowStep";
    private static final String ICE_SEAL_ACTION = "iceSeal";
    private static final String CRUSHING_BLOW_ACTION = "crushingBlow";
    private static final Color WALKABLE_COLOR = new Color(81, 122, 102);
    private static final Color WALL_COLOR = new Color(155, 112, 88);
    private static final Color SELECTED_COLOR = new Color(226, 195, 101);
    private static final Color PLAYER_COLOR = new Color(120, 190, 255);
    private static final Color OPPONENT_COLOR = new Color(225, 91, 99);
    private static final Color NORMAL_MONSTER_COLOR = new Color(233, 177, 71);

    private final GameMap map;
    private final PathFinder pathFinder;
    private final PlayerMovement playerMovement;
    private final PlayerMovement opponentMovement;
    private final PlayerMovement normalMonsterMovement;
    private final Unit player;
    private final Unit opponent;
    private final Unit normalMonsterUnit;
    private final HeroProgress heroProgress;
    private final int normalMonsterExperienceReward;
    private final Timer movementTimer;
    private final Timer playerRespawnTimer;
    private final Timer opponentRespawnTimer;
    private final Timer normalMonsterRespawnTimer;
    private final Timer normalMonsterTimer;
    private int selectedRow = -1;
    private int selectedColumn = -1;

    public GamePanel(GameMap map) {
        this(map, UnitType.KAEL);
    }

    public GamePanel(GameMap map, UnitType playerType) {

        if (map == null) {
            throw new IllegalArgumentException("The map is required");
        }

        this.map = map;
        this.pathFinder = new PathFinder(map);
        this.playerMovement = createMovementAt(PLAYER_START_ROW, PLAYER_START_COLUMN);
        this.opponentMovement = createMovementAt(OPPONENT_ROW, OPPONENT_COLUMN);
        this.normalMonsterMovement = createMovementAt(NORMAL_MONSTER_ROW, NORMAL_MONSTER_COLUMN);

        UnitBalance balance = new UnitBalance();

        double playerMaxHp = balance.getMaxHp(playerType);
        UnitType opponentType = playerType == UnitType.MORGAT ? UnitType.KAEL : UnitType.MORGAT;
        double opponentMaxHp = balance.getMaxHp(opponentType);

        BasicAttack demoAttack = new BasicAttack(DEMO_ATTACK_DAMAGE, DEMO_ATTACK_RANGE);

        this.player = playerMovement == null ? null : new Unit(playerMovement, new Health(playerMaxHp), demoAttack);
        this.opponent = opponentMovement == null ? null : new Unit(opponentMovement, new Health(opponentMaxHp), demoAttack);
        this.normalMonsterUnit = createNormalMonsterUnit(balance);
        this.heroProgress = player != null && playerType != UnitType.MORGAT
                ? new HeroProgress(balance.getHeroExperiencePerLevel())
                : null;
        this.normalMonsterExperienceReward = balance.getNormalMonsterExperienceReward();

        // Таймер, который каждые 16 мс будет вызывать движение игрока, то есть movePlayer()
        this.movementTimer = new Timer(MOVEMENT_DELAY_MS, event -> movePlayer());

        this.playerRespawnTimer = createRespawnTimer(player, PLAYER_START_ROW, PLAYER_START_COLUMN);
        this.opponentRespawnTimer = createRespawnTimer(opponent, OPPONENT_ROW, OPPONENT_COLUMN);
        this.normalMonsterRespawnTimer = createRespawnTimer(normalMonsterUnit, NORMAL_MONSTER_ROW, NORMAL_MONSTER_COLUMN);
        this.normalMonsterTimer = createNormalMonsterTimer(balance);

        setBackground(new Color(28, 32, 36));

        addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent event) {
                int button = event.getButton();
                if (button == MouseEvent.BUTTON1 || button == MouseEvent.BUTTON3) {
                    handleCellClick(event.getX(), event.getY(), button);
                }
            }
        });

        if (playerType == UnitType.KAEL) {
            CircularStrike circularStrike = new CircularStrike(
                    balance.getKaelCircularStrikeDamage(),
                    balance.getKaelCircularStrikeRadius()
            );
            bindCircularStrike(circularStrike);
        } else if (playerType == UnitType.LYRA) {
            ShadowStep shadowStep = new ShadowStep(map, balance.getLyraShadowStepMaxDistance());
            bindAbilityKey(KeyEvent.VK_W, SHADOW_STEP_ACTION, () -> useShadowStep(shadowStep));
        } else if (playerType == UnitType.EIRA) {
            bindIceSeal(balance);
        } else if (playerType == UnitType.MORGAT) {
            bindCrushingBlow(balance);
        }
    }

    private PlayerMovement createMovementAt(int row, int column) {

        if (!map.isWalkable(row, column)) {
            return null;
        }

        return new PlayerMovement(new PlayerPosition(row, column));
    }

    private Unit createNormalMonsterUnit(UnitBalance balance) {

        if (normalMonsterMovement == null) {
            return null;
        }

        Health health = new Health(balance.getNormalMonsterMaxHp());
        BasicAttack attack = new BasicAttack(balance.getNormalMonsterAttackDamage(), balance.getNormalMonsterAttackRange());

        return new Unit(normalMonsterMovement, health, attack);
    }

    private Timer createRespawnTimer(Unit unit, int row, int column) {

        Timer timer = new Timer(RESPAWN_DELAY_MS, event -> {
            unit.respawnAt(new PlayerPosition(row, column));
            repaint();
        });

        timer.setRepeats(false);
        return timer;
    }

    private Timer createNormalMonsterTimer(UnitBalance balance) {

        if (normalMonsterUnit == null || player == null) {
            return null;
        }

        NeutralMonster monster = new NeutralMonster(
                normalMonsterUnit,
                pathFinder,
                balance.getNormalMonsterDetectionRange(),
                balance.getNormalMonsterMaxDistanceFromCamp()
        );

        List<Unit> targets = new ArrayList<>();
        targets.add(player);

        double stepDistance = MOVEMENT_STEP * balance.getNormalMonsterMovementSpeedMultiplier();
        int attackCooldownMillis = balance.getNormalMonsterAttackCooldownMillis();
        return new Timer(MOVEMENT_DELAY_MS, event -> {
            PlayerPosition previousPosition = normalMonsterUnit.getPosition();
            boolean hit = monster.updateMovementAndAttack(targets, stepDistance, attackCooldownMillis);
            if (hit && !player.isAlive()) {
                schedulePlayerRespawn();
            }
            if (hit || normalMonsterUnit.getPosition() != previousPosition) {
                repaint();
            }
        });
    }

    private void schedulePlayerRespawn() {
        movementTimer.stop();
        selectedRow = -1;
        selectedColumn = -1;
        playerRespawnTimer.start();
    }

    @Override
    public void addNotify() {
        super.addNotify();
        if (normalMonsterTimer != null) {
            normalMonsterTimer.start();
        }
    }

    @Override
    public void removeNotify() {
        if (normalMonsterTimer != null) {
            normalMonsterTimer.stop();
        }
        super.removeNotify();
    }

    @Override
    protected void paintComponent(Graphics graphics) {

        super.paintComponent(graphics);

        // Вот эти 2 переменные - это мы вычисляем центр первой клетки, чтобы потом карту примерно по центру построить, чтобы по красоте было
        int originX = getOriginX();
        int originY = getOriginY();

        Graphics2D canvas = (Graphics2D) graphics.create();

        try {
            for (int row = 0; row < map.getRowCount(); row++) {
                for (int column = 0; column < map.getColumnCount(); column++) {
                    int x = toScreenX(row, column, originX);
                    int y = toScreenY(row, column, originY);
                    Color color = map.isWalkable(row, column) ? WALKABLE_COLOR : WALL_COLOR;
                    if (row == selectedRow && column == selectedColumn) {
                        color = SELECTED_COLOR;
                    }
                    drawCell(canvas, x, y, color);
                }
            }

            drawUnit(canvas, opponent, opponentMovement, originX, originY, OPPONENT_COLOR, OPPONENT_DIAMETER);
            drawUnit(canvas, normalMonsterUnit, normalMonsterMovement, originX, originY,
                    NORMAL_MONSTER_COLOR, NORMAL_MONSTER_DIAMETER);
            drawUnit(canvas, player, playerMovement, originX, originY, PLAYER_COLOR, PLAYER_DIAMETER);
            drawHeroProgress(canvas);

        } finally {
            canvas.dispose();
        }
    }

    private void drawHeroProgress(Graphics2D canvas) {

        if (heroProgress == null) {
            return;
        }

        String label = "Уровень " + heroProgress.getLevel() + " | XP " + heroProgress.getExperience();
        canvas.setColor(Color.WHITE);
        canvas.drawString(label, HERO_PROGRESS_LABEL_X, HERO_PROGRESS_LABEL_Y);
    }

    private int getOriginX() {

        // Допустим карта 6 на 8(6 строк, 8 столбцов), в ""widthDifference"" получим отриц число и умножим на ширину одной клетки, итого будет -32,
        // после берем ширину нашего компонента прибавляем разницу в пикселях ширины строк и столбцов, и делим на 2, чтобы найти центр,
        // надо учитывать разницу, потому что иначе у нас не совсем по центру будет, а так мы учитваем, что ,например, у нас стоблцов больше
        // карта из-за этого более протянутая вправо, из-за этого нам надо левее центр первой клетки поставить, чтобы она визуально была по центру
        // Ну а делим на 2, потому что надо, чтобы по центру было

        int widthDifference = (map.getRowCount() - map.getColumnCount()) * HALF_CELL_WIDTH;

        return (getWidth() + widthDifference) / 2;
    }

    private int getOriginY() {

        // тут все проще, каждый столбец и строка тянут нашу карту вниз, то есть при добавлении столбца, там ромбики все будут спускаться вниз
        // там у них у все по +16 будет по y, потому что мы таким образом их ставим, чтобы у них 1 ребро общее было, поэтому там всегда увеличение будет по y
        // ну и со строкой та же логика, поэтому мы складываем строки и столбцы, чтобы получить сколько раз по 16 мы спустились вниз, после этого из общей высоты
        // вычитаем высоту карты, делим на 2, чтобы найти центр первой клетки и + 16, потому что нам нужен центр по y первого ромба, а не y его верхушки
        // + 16, потому что у компонента начало координат в левом верхнем углу, соответственно при движении вниз y увеличивается

        int mapHeight = (map.getRowCount() + map.getColumnCount()) * HALF_CELL_HEIGHT;

        return (getHeight() - mapHeight) / 2 + HALF_CELL_HEIGHT;
    }

    private int toScreenX(double row, double column, int originX) {

        // Так как добавление строки уменьшает x на 32, потому что ну мы там по сути вниз влево будем ромбики ставить при новых строках, поэтому x уменьшаться будет
        // а столбец будет добавлять ромбики вправо вниз, поэтому + 32, и мы вычитам из столбцов строки, получаем на сколько мы сместились по x относительно центра первой клетки

        return (int) Math.round(originX + (column - row) * HALF_CELL_WIDTH);
    }

    private int toScreenY(double row, double column, int originY) {

        //Тут та же логика, только у нас и столбец, и строка добавляют ромбики вниз, поэтому тут все складывается

        return (int) Math.round(originY + (column + row) * HALF_CELL_HEIGHT);
    }

    private PlayerPosition getCellAt(int x, int y) {

        // Тут смотрим насколько по x и y мы ушли от центра первой клетки при клике на какую-то, переводим пиксели в индексы нашей карты( карта - двумерный массив)
        // Делим с double, чтобы сохранить дробную часть, если мы кликнули не в центр клетки

        double horizontalOffset = (x - getOriginX()) / (double) HALF_CELL_WIDTH;
        double verticalOffset = (y - getOriginY()) / (double) HALF_CELL_HEIGHT;

        // Когда ищем строку вычитаем строки и столбцы, потому что опять же, добавление строки уводит ромбы на -32, а столбцы на +32
        // Делим на 2, потому что мы считаем наше движение и по вертикали и по горизонтали, а нам нужно только по горизонтали
        // Со столбцом то же самое, ну там + потому что y всегда увеличиваются при добавлении строки/столбца

        int row = (int) Math.round((verticalOffset - horizontalOffset) / 2);
        int column = (int) Math.round((verticalOffset + horizontalOffset) / 2);

        return new PlayerPosition(row, column);
    }

    private void handleCellClick(int x, int y, int button) {

        if (!hasLivingPlayer()) {
            return;
        }

        PlayerPosition cell = getCellAt(x, y);
        int row = (int) cell.getRow();
        int column = (int) cell.getColumn();

        if (button == MouseEvent.BUTTON3) {
            attackUnitAt(row, column);
        } else {
            selectMovementTarget(row, column);
        }
    }

    private boolean hasLivingPlayer() {
        return player != null && player.isAlive();
    }

    private void attackUnitAt(int row, int column) {

        Unit target = findLivingTargetAt(row, column);
        if (target != null && player.tryAttack(target)) {
            handleDefeatedTarget(target);
            repaint();
        }
    }

    private Unit findLivingTargetAt(int row, int column) {
        if (isLivingUnitAt(normalMonsterUnit, row, column)) {
            return normalMonsterUnit;
        }

        return isLivingUnitAt(opponent, row, column) ? opponent : null;
    }

    private boolean isLivingUnitAt(Unit unit, int row, int column) {

        if (unit == null || !unit.isAlive()) {
            return false;
        }

        PlayerPosition position = unit.getPosition();
        return row == Math.round(position.getRow()) && column == Math.round(position.getColumn());
    }

    private List<Unit> collectLivingTargets() {
        List<Unit> targets = new ArrayList<>();
        if (opponent != null && opponent.isAlive()) {
            targets.add(opponent);
        }
        if (normalMonsterUnit != null && normalMonsterUnit.isAlive()) {
            targets.add(normalMonsterUnit);
        }
        return targets;
    }

    private void handleAreaHits(List<Unit> targets) {
        for (Unit target : targets) {
            handleDefeatedTarget(target);
        }
        repaint();
    }

    private void handleDefeatedTarget(Unit target) {
        if (target.isAlive()) {
            return;
        }

        if (target == normalMonsterUnit) {
            if (heroProgress != null) {
                heroProgress.addExperience(normalMonsterExperienceReward);
            }
            normalMonsterRespawnTimer.start();
        } else if (target == opponent) {
            opponentRespawnTimer.start();
        }
    }

    private void bindCircularStrike(CircularStrike circularStrike) {
        bindAbilityKey(KeyEvent.VK_W, CIRCULAR_STRIKE_ACTION, () -> useCircularStrike(circularStrike));
    }

    private void bindIceSeal(UnitBalance balance) {

        int durationMillis = balance.getEiraIceSealDurationMillis();

        IceSeal iceSeal = new IceSeal(
                balance.getEiraIceSealRange(),
                balance.getEiraIceSealSpeedMultiplier(),
                durationMillis
        );

        Timer slowIndicatorTimer = createSlowIndicatorTimer(durationMillis);

        bindAbilityKey(KeyEvent.VK_W, ICE_SEAL_ACTION, () -> useIceSeal(iceSeal, slowIndicatorTimer));
    }

    private void bindCrushingBlow(UnitBalance balance) {

        int durationMillis = balance.getMorgatCrushingBlowDurationMillis();

        CrushingBlow crushingBlow = new CrushingBlow(
                balance.getMorgatCrushingBlowDamage(),
                balance.getMorgatCrushingBlowRadius(),
                balance.getMorgatCrushingBlowSpeedMultiplier(),
                durationMillis
        );

        Timer slowIndicatorTimer = createSlowIndicatorTimer(durationMillis);

        bindAbilityKey(KeyEvent.VK_Q, CRUSHING_BLOW_ACTION, () -> useCrushingBlow(crushingBlow, slowIndicatorTimer));
    }

    private Timer createSlowIndicatorTimer(int durationMillis) {
        Timer timer = new Timer(durationMillis, event -> repaint());
        timer.setRepeats(false);
        return timer;
    }

    private void bindAbilityKey(int keyCode, String actionName, Runnable action) {

        getInputMap(WHEN_IN_FOCUSED_WINDOW).put(
                KeyStroke.getKeyStroke(keyCode, 0, true),
                actionName
        );

        getActionMap().put(actionName, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                if (hasLivingPlayer()) {
                    action.run();
                }
            }
        });
    }

    private void useCircularStrike(CircularStrike circularStrike) {
        List<Unit> targets = collectLivingTargets();
        if (circularStrike.use(player, targets) > 0) {
            handleAreaHits(targets);
        }
    }

    private void useIceSeal(IceSeal iceSeal, Timer slowIndicatorTimer) {
        Point cursor = getMousePosition();

        if (cursor == null) {
            return;
        }

        PlayerPosition cell = getCellAt(cursor.x, cursor.y);
        Unit target = findLivingTargetAt((int) cell.getRow(), (int) cell.getColumn());
        if (target != null && iceSeal.use(player, target)) {
            slowIndicatorTimer.restart();
            repaint();
        }
    }

    private void useCrushingBlow(CrushingBlow crushingBlow, Timer slowIndicatorTimer) {
        List<Unit> targets = collectLivingTargets();

        if (crushingBlow.use(player, targets) > 0) {
            slowIndicatorTimer.restart();
            handleAreaHits(targets);
        }
    }

    private void useShadowStep(ShadowStep shadowStep) {

        if (playerMovement == null || movementTimer.isRunning()) {
            return;
        }

        Point cursor = getMousePosition();

        if (cursor == null) {
            return;
        }

        PlayerPosition start = playerMovement.getPosition();
        PlayerPosition target = getCellAt(cursor.x, cursor.y);

        int startRow = (int) start.getRow();
        int startColumn = (int) start.getColumn();
        int targetRow = (int) target.getRow();
        int targetColumn = (int) target.getColumn();

        if (shadowStep.canDash(startRow, startColumn, targetRow, targetColumn)) {
            int distance = Math.abs(targetRow - startRow) + Math.abs(targetColumn - startColumn);
            dashTo(target, distance);
        }
    }

    private void dashTo(PlayerPosition target, int distance) {

        List<PlayerPosition> path = new ArrayList<>();
        path.add(target);

        playerMovement.setPath(path);
        playerMovement.move(distance);
        selectedRow = (int) target.getRow();
        selectedColumn = (int) target.getColumn();

        repaint();
    }

    private void selectMovementTarget(int row, int column) {

        if (!map.isWalkable(row, column) || (row == selectedRow && column == selectedColumn)) {
            return;
        }

        if (playerMovement == null || !setMovementTarget(row, column)) {
            return;
        }

        selectedRow = row;
        selectedColumn = column;

        repaint();
    }

    private boolean setMovementTarget(int row, int column) {

        PlayerPosition position = playerMovement.getPosition();

        // Округление надо для корректных индексов нашей мапы, допустим, сейчас мы в (2, 3.7), тогда ближайший центр в (2, 4), оттуда и считаем новый путь
        List<PlayerPosition> path = pathFinder.findPath(position, row, column);

        if (path.isEmpty() && (position.getRow() != row || position.getColumn() != column)) {
            return false;
        }

        playerMovement.setPath(path);

        if (path.isEmpty()) {
            movementTimer.stop();
        } else {
            movementTimer.start();
        }

        return true;
    }

    private void movePlayer() {

        if (!hasLivingPlayer()) {
            movementTimer.stop();
            repaint();
            return;
        }

        playerMovement.move(MOVEMENT_STEP * playerMovement.getSpeedMultiplier());

        PlayerPosition position = playerMovement.getPosition();

        if (position.getRow() == selectedRow && position.getColumn() == selectedColumn) {
            movementTimer.stop();
        }

        repaint();
    }

    private void drawCell(Graphics2D canvas, int x, int y, Color color) {

        //Считаем коорды ромба, его центр, верхняя и нижняя точки, правая и левая точки

        int[] xPoints = {x, x + HALF_CELL_WIDTH, x, x - HALF_CELL_WIDTH};
        int[] yPoints = {y - HALF_CELL_HEIGHT, y, y + HALF_CELL_HEIGHT, y};

        canvas.setColor(color);
        canvas.fillPolygon(xPoints, yPoints, xPoints.length);
        canvas.setColor(getBackground());
        canvas.drawPolygon(xPoints, yPoints, xPoints.length);
    }

    private void drawUnit(Graphics2D canvas, Unit unit, PlayerMovement unitMovement, int originX, int originY,
                          Color color, int diameter) {

        if (unit == null || !unit.isAlive()) {
            return;
        }

        PlayerPosition position = unit.getPosition();

        double row = position.getRow();
        double column = position.getColumn();

        int x = toScreenX(row, column, originX);
        int y = toScreenY(row, column, originY);
        int radius = diameter / 2;

        canvas.setColor(color);
        canvas.fillOval(x - radius, y - radius, diameter, diameter);

        int hpLabelY = unit == player ? getPlayerHpLabelY(y, originY) : y;
        if (unit == normalMonsterUnit) {
            hpLabelY += HP_LABEL_SPACING;
        }

        double speedMultiplier = unitMovement.getSpeedMultiplier();

        String label = "HP " + unit.getCurrentHp();

        if (speedMultiplier < 1.0) {
            label += " | Скорость " + Math.round(speedMultiplier * 100) + "%";

        }
        canvas.setColor(Color.WHITE);
        canvas.drawString(label, x + diameter, hpLabelY);
    }


    // Рисуем hp бар героя выше hp bar'a противника, чтобы оба бары были видны
    private int getPlayerHpLabelY(int playerY, int originY) {

        int labelY = Math.max(HP_LABEL_SPACING, playerY - HP_LABEL_SPACING);

        if (opponent == null || !opponent.isAlive()) {
            return labelY;
        }

        PlayerPosition opponentPosition = opponent.getPosition();
        int opponentY = toScreenY(opponentPosition.getRow(), opponentPosition.getColumn(), originY);

        if (Math.abs(labelY - opponentY) >= HP_LABEL_SPACING) {
            return labelY;
        }

        int aboveOpponentY = opponentY - HP_LABEL_SPACING;
        return aboveOpponentY >= HP_LABEL_SPACING ? aboveOpponentY : opponentY + HP_LABEL_SPACING;
    }
}
