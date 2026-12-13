package ru.itis.ui;

import ru.itis.game.*;

import javax.swing.*;
import javax.swing.Timer;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.*;
import java.util.List;
import java.util.function.Consumer;

public final class MatchPanel extends JPanel {

    private static final int PADDING = 12;
    private static final int PHASE_HEIGHT = 36;
    private static final int STATUS_HEIGHT = 30;
    private static final int ABILITY_HEIGHT = 62;
    private static final int MAX_HALF_CELL_HEIGHT = 23;
    private static final int CHARACTER_DIAMETER = 38;
    private static final int MARKER_GAP = 3;
    private static final long HIT_FLASH_NANOS = 180_000_000L;
    private static final long ABILITY_ANIMATION_NANOS = 700_000_000L;
    private static final long ATTACK_ANIMATION_NANOS = 320_000_000L;
    private static final long MOTION_ANIMATION_NANOS = 32_000_000L;
    private static final long MOVE_MARKER_NANOS = 10_000_000_000L;
    private static final long ATTACK_MARKER_NANOS = 900_000_000L;
    private static final String ABILITY_ACTION = "ability";
    private static final Color CARD_EDGE = new Color(85, 101, 105);
    private final GameMap developmentMap;
    private final GameMap arenaMap;
    private final UnitType playerCharacter;
    private final String abilityLabel;
    private final Map<UnitType, Long> hitUntilNanos = new EnumMap<>(UnitType.class);
    private final Map<UnitType, Animation> abilityAnimations = new EnumMap<>(UnitType.class);
    private final List<AttackAnimation> attackAnimations = new ArrayList<>();
    private final Map<UnitType, Animation> characterMotions = new EnumMap<>(UnitType.class);
    private final Map<Integer, Animation> monsterMotions = new HashMap<>();
    private final JPanel shop = new JPanel(new BorderLayout(0, 5));
    private final JButton shopButton = new JButton("Магазин");
    private final JPanel upgradeButtons = new JPanel(new GridLayout(1, 2, PADDING, 0));    private final Timer animationTimer = new Timer(16, event -> advanceAnimations());
    private final JButton healthUpgradeButton = new JButton(
            "+" + Match.HEALTH_UPGRADE_BONUS + " HP — " + Match.UPGRADE_PRICE + " золота");
    private final JButton damageUpgradeButton = new JButton(
            "+" + Match.DAMAGE_UPGRADE_BONUS + " к урону — " + Match.UPGRADE_PRICE + " золота");
    private GameMap map;
    private MatchState state;
    private MatchPhase drawnPhase;
    private Map<Point, List<UnitType>> drawnCharacterGroups;
    private Map<Integer, Point> drawnNeutralMonsterPositions;
    private int drawnMarkerSize;
    private int drawnHalfCellHeight;
    private int drawnOriginX;
    private int drawnOriginY;
    private PlayerPosition moveMarker;
    private long moveMarkerUntilNanos;
    private UnitType attackMarkerCharacter;
    private Integer attackMarkerMonster;
    private long attackMarkerUntilNanos;
    public MatchPanel(GameMap developmentMap, GameMap arenaMap, UnitType playerCharacter,
                      Consumer<PlayerPosition> moveAction, Consumer<UnitType> attackAction,
                      Consumer<Integer> neutralMonsterAttackAction, Runnable abilityAction) {
        super(new BorderLayout());
        if (developmentMap == null || arenaMap == null) {
            throw new IllegalArgumentException("Both match maps are required");
        }
        if (playerCharacter == null || moveAction == null || attackAction == null
                || neutralMonsterAttackAction == null || abilityAction == null) {
            throw new IllegalArgumentException("Character and match actions are required");
        }

        this.developmentMap = developmentMap;
        this.arenaMap = arenaMap;
        this.playerCharacter = playerCharacter;
        map = developmentMap;
        setBackground(new Color(28, 32, 36));
        addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent event) {
                handleMousePress(event, playerCharacter, moveAction, attackAction, neutralMonsterAttackAction);
            }
        });

        if (playerCharacter == UnitType.KAEL) {
            abilityLabel = "Круговой удар";
            bindAbilityKey(KeyEvent.VK_W, abilityAction);
        } else if (playerCharacter == UnitType.MORGAT) {
            abilityLabel = "Сокрушение";
            bindAbilityKey(KeyEvent.VK_Q, abilityAction);
        } else if (playerCharacter == UnitType.EIRA) {
            abilityLabel = "Ледяная печать";
        } else if (playerCharacter == UnitType.LYRA) {
            abilityLabel = "Теневой шаг";
        } else {
            abilityLabel = null;
        }
    }

    void bindIceSeal(Runnable morgatAction, Consumer<Integer> monsterAction) {
        if (playerCharacter != UnitType.EIRA || morgatAction == null || monsterAction == null) {
            throw new IllegalArgumentException("Ice seal actions are required for Eira");
        }
        bindAbilityKey(KeyEvent.VK_W, () -> useIceSealUnderCursor(morgatAction, monsterAction));
    }

    void bindShadowStep(Consumer<PlayerPosition> shadowStepAction) {
        if (playerCharacter != UnitType.LYRA || shadowStepAction == null) {
            throw new IllegalArgumentException("Shadow step action is required for Lyra");
        }
        bindAbilityKey(KeyEvent.VK_W, () -> useShadowStepUnderCursor(shadowStepAction));
    }

    void bindTyrantStride(Runnable strideAction) {
        if (playerCharacter != UnitType.MORGAT || strideAction == null) {
            throw new IllegalArgumentException("Tyrant stride action is required for Morgat");
        }
        bindAbilityKey(KeyEvent.VK_E, strideAction);
    }

    void addUpgradeButtons(Runnable healthUpgradeAction, Runnable damageUpgradeAction) {
        if (healthUpgradeAction == null || damageUpgradeAction == null) {
            throw new IllegalArgumentException("Both upgrade actions are required");
        }

        healthUpgradeButton.addActionListener(event -> healthUpgradeAction.run());
        damageUpgradeButton.addActionListener(event -> damageUpgradeAction.run());
        styleShopButton(healthUpgradeButton, new Color(124, 226, 156));
        styleShopButton(damageUpgradeButton, new Color(250, 149, 109));
        styleShopButton(shopButton, MatchArt.GOLD);
        shopButton.addActionListener(event -> toggleShop());
        upgradeButtons.setOpaque(false);
        upgradeButtons.add(healthUpgradeButton);
        upgradeButtons.add(damageUpgradeButton);
        upgradeButtons.setVisible(false);
        shop.setOpaque(false);
        shop.setBorder(BorderFactory.createEmptyBorder(0, PADDING, 4, PADDING));
        shop.add(shopButton, BorderLayout.NORTH);
        shop.add(upgradeButtons, BorderLayout.CENTER);
        add(shop, BorderLayout.SOUTH);
        updateUpgradeButtons();
    }

    private void styleShopButton(JButton button, Color accent) {
        button.setBackground(new Color(29, 42, 48));
        button.setForeground(accent);
        button.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(accent.darker()),
                BorderFactory.createEmptyBorder(6, 12, 6, 12)));
    }

    private void toggleShop() {
        boolean open = !upgradeButtons.isVisible();
        upgradeButtons.setVisible(open);
        shopButton.setText(open ? "Закрыть магазин" : "Магазин");
        revalidate();
        repaint();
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
            if (isOutsideMap(monster.position(), nextMap)) {
                throw new IllegalArgumentException("Neutral monster position is outside the map");
            }
        }
        PlayerPosition riftPosition = state.getGoldenRiftPosition().orElse(null);
        if (riftPosition != null && !nextMap.isWalkable((int) riftPosition.row(), (int) riftPosition.column())) {
            throw new IllegalArgumentException("Golden rift must be on a walkable cell");
        }

        validateEffectPosition(state.getIceSealTargetPosition(), nextMap);
        for (AttackEvent event : state.getRecentAttacks()) {
            if (isOutsideMap(event.getOrigin(), nextMap) || isOutsideMap(event.getTarget(), nextMap)) {
                throw new IllegalArgumentException("Attack event is outside the map");
            }
        }
        rememberCombatEffects(state);
        rememberMovement(state);
        this.state = state;
        map = nextMap;
        updateUpgradeButtons();
        if (hasAnimations(System.nanoTime())) {
            animationTimer.start();
        }
        repaint();
    }

    private void validateEffectPosition(Optional<PlayerPosition> position, GameMap map) {
        if (position.isPresent() && isOutsideMap(position.get(), map)) {
            throw new IllegalArgumentException("Effect position is outside the map");
        }
    }

    private void rememberCombatEffects(MatchState nextState) {
        if (state == null || state.getPhase() != nextState.getPhase()) {
            hitUntilNanos.clear();
            abilityAnimations.clear();
            attackAnimations.clear();
            moveMarker = null;
            attackMarkerCharacter = null;
            attackMarkerMonster = null;
            animationTimer.stop();
            if (state != null) {
                rememberRecentAttacks(nextState, System.nanoTime());
            }
            return;
        }

        long now = System.nanoTime();
        for (UnitType character : UnitType.values()) {
            if (!state.hasCharacter(character) || !nextState.hasCharacter(character)) {
                continue;
            }
            if (state.getCurrentHp(character) - nextState.getCurrentHp(character) >= 3) {
                hitUntilNanos.put(character, now + HIT_FLASH_NANOS);
            }
            if (nextState.getRemainingAbilityCooldownSeconds(character) > state.getRemainingAbilityCooldownSeconds(character)) {
                rememberAbility(character, nextState, now);
            }
        }
        rememberRecentAttacks(nextState, now);
    }

    private void rememberRecentAttacks(MatchState nextState, long now) {
        int lastAttackNumber = state.getLastAttackNumber();
        for (AttackEvent event : nextState.getRecentAttacks()) {
            if (event.getNumber() > lastAttackNumber) {
                attackAnimations.add(new AttackAnimation(event, now));
            }
        }
    }

    private void rememberAbility(UnitType character, MatchState nextState, long now) {
        PlayerPosition from = nextState.getPosition(character);
        PlayerPosition to = from;
        if (character == UnitType.LYRA) {
            from = state.getPosition(character);
        } else if (character == UnitType.EIRA) {
            to = nextState.getIceSealTargetPosition().orElse(from);
        }
        abilityAnimations.put(character, new Animation(from, to, now));
    }

    private void rememberMovement(MatchState nextState) {
        if (state == null || state.getPhase() != nextState.getPhase()) {
            characterMotions.clear();
            monsterMotions.clear();
        }
        long now = System.nanoTime();
        for (UnitType character : UnitType.values()) {
            if (!nextState.hasCharacter(character) || nextState.getCurrentHp(character) <= 0) {
                characterMotions.remove(character);
            } else {
                PlayerPosition target = nextState.getPosition(character);
                Animation previous = isInstantMovement(character, nextState) ? null : characterMotions.get(character);
                characterMotions.put(character, updateMotion(previous, target, now));
            }
        }
        rememberMonsterMovement(nextState.getNeutralMonsterStates(), now);
        if (moveMarker != null && (!nextState.hasCharacter(playerCharacter) || nextState.getCurrentHp(playerCharacter) <= 0
                || distance(nextState.getPosition(playerCharacter), moveMarker) <= 0.10)) {
            moveMarker = null;
        }
    }

    private boolean isInstantMovement(UnitType character, MatchState nextState) {
        if (state == null || !state.hasCharacter(character) || state.getPhase() != nextState.getPhase()) {
            return true;
        }
        return state.getCurrentHp(character) <= 0
                || (character == UnitType.LYRA && nextState.getRemainingAbilityCooldownSeconds(character)
                > state.getRemainingAbilityCooldownSeconds(character));
    }

    private void rememberMonsterMovement(List<NeutralMonsterState> monsters, long now) {
        monsterMotions.keySet().removeIf(index -> index >= monsters.size());
        for (int index = 0; index < monsters.size(); index++) {
            NeutralMonsterState monster = monsters.get(index);
            if (monster.currentHp() <= 0) {
                monsterMotions.remove(index);
            } else {
                monsterMotions.put(index, updateMotion(monsterMotions.get(index), monster.position(), now));
            }
        }
    }

    private Animation updateMotion(Animation previous, PlayerPosition target, long now) {
        if (previous != null && distance(previous.to, target) == 0) {
            return previous;
        }
        PlayerPosition from = motionPosition(previous, target, now);
        if (distance(from, target) > 0.75) {
            from = target;
        }
        return new Animation(from, target, now);
    }

    private PlayerPosition motionPosition(Animation motion, PlayerPosition fallback, long now) {
        if (motion == null) {
            return fallback;
        }
        double progress = (now - motion.startedAtNanos) / (double) MOTION_ANIMATION_NANOS;
        if (progress >= 1) {
            return motion.to;
        }
        double row = motion.from.row() + (motion.to.row() - motion.from.row()) * progress;
        double column = motion.from.column() + (motion.to.column() - motion.from.column()) * progress;
        return new PlayerPosition(row, column);
    }

    private double distance(PlayerPosition first, PlayerPosition second) {
        return Math.hypot(first.row() - second.row(), first.column() - second.column());
    }

    private void advanceAnimations() {
        long now = System.nanoTime();
        hitUntilNanos.values().removeIf(until -> now - until >= 0);
        abilityAnimations.values().removeIf(animation -> now - animation.startedAtNanos >= ABILITY_ANIMATION_NANOS);
        attackAnimations.removeIf(animation -> now - animation.startedAtNanos >= ATTACK_ANIMATION_NANOS);
        if (moveMarker != null && now - moveMarkerUntilNanos >= 0) {
            moveMarker = null;
        }
        if (now - attackMarkerUntilNanos >= 0) {
            attackMarkerCharacter = null;
            attackMarkerMonster = null;
        }
        repaint();
        if (!hasAnimations(now)) {
            animationTimer.stop();
        }
    }

    private boolean hasAnimations(long now) {
        return !hitUntilNanos.isEmpty() || !abilityAnimations.isEmpty() || !attackAnimations.isEmpty()
                || moveMarker != null || attackMarkerCharacter != null || attackMarkerMonster != null
                || hasMovementAnimation(characterMotions.values(), now) || hasMovementAnimation(monsterMotions.values(), now);
    }

    private boolean hasMovementAnimation(Iterable<Animation> motions, long now) {
        for (Animation motion : motions) {
            if (motion.from != motion.to && now - motion.startedAtNanos < MOTION_ANIMATION_NANOS) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void removeNotify() {
        animationTimer.stop();
        super.removeNotify();
    }

    private void updateUpgradeButtons() {
        boolean developing = state != null && state.getPhase() == MatchPhase.DEVELOPMENT;
        shop.setVisible(developing);
        if (!developing && upgradeButtons.isVisible()) {
            toggleShop();
        }
        boolean canBuy = developing && isLivingCharacter(playerCharacter)
                && state.getPlayerProgress(playerCharacter).gold() >= Match.UPGRADE_PRICE;
        healthUpgradeButton.setEnabled(canBuy);
        damageUpgradeButton.setEnabled(canBuy);
    }

    private boolean isOutsideMap(PlayerPosition position, GameMap map) {
        return position.row() > map.getRowCount() - 1 || position.column() > map.getColumnCount() - 1;
    }

    Optional<MatchPhase> getDrawnPhase() {
        if (state == null || state.getResult() != MatchResult.IN_PROGRESS || state.getPhase() != drawnPhase) {
            return Optional.empty();
        }
        return Optional.of(drawnPhase);
    }

    private void bindAbilityKey(int keyCode, Runnable abilityAction) {
        String actionName = ABILITY_ACTION + keyCode;
        getInputMap(WHEN_IN_FOCUSED_WINDOW).put(
                KeyStroke.getKeyStroke(keyCode, 0, true),
                actionName
        );

        getActionMap().put(actionName, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                if (getDrawnPhase().isPresent() && drawnPhase != MatchPhase.FINAL_PREPARATION
                        && isLivingCharacter(playerCharacter) && state.getMana(playerCharacter) >= Match.ABILITY_MANA_COST) {
                    abilityAction.run();
                }
            }
        });
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        Graphics2D canvas = (Graphics2D) graphics.create();

        try {
            canvas.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            canvas.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            MatchArt.drawBackdrop(canvas, getWidth(), getHeight(), map == developmentMap);
            drawBattlefield(canvas);
            drawPhase(canvas);
            drawCharacterStatuses(canvas);
            drawAbilityStatus(canvas);
        } finally {
            canvas.dispose();
        }
    }

    private void drawPhase(Graphics2D canvas) {
        int width = getWidth() - 2 * PADDING;
        if (width <= 0) {
            return;
        }
        MatchArt.drawCard(canvas, PADDING, PADDING, width, PHASE_HEIGHT, CARD_EDGE);
        int y = PADDING + 23;
        canvas.setFont(getFont().deriveFont(Font.BOLD, 14f));
        canvas.setColor(MatchArt.TEXT);
        if (state == null) {
            canvas.drawString("Ожидание состояния матча", PADDING + 12, y);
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
        if (state.getGoldenRiftPosition().isPresent()) {
            label += " | " + getGoldenRiftLabel(state.getGoldenRiftProgressPercent());
        }
        canvas.drawString(label, PADDING + 12, y);
    }

    private String getGoldenRiftLabel(int progressPercent) {
        if (progressPercent == 0) {
            return "Золотой разлом открыт";
        }
        String side = progressPercent > 0 ? "герои" : "Моргат";
        return "Разлом — " + side + " — " + Math.abs(progressPercent) + "%";
    }

    private void drawResult(Graphics2D canvas, MatchResult result, int y) {
        canvas.setColor(MatchArt.GOLD);
        String label = "Ничья";
        if (result == MatchResult.HEROES_WIN) {
            label = "Победа героев";
        } else if (result == MatchResult.MORGAT_WINS) {
            label = "Победа Моргата";
        }
        canvas.drawString(label, PADDING + 12, y);
    }

    private void drawCharacterStatuses(Graphics2D canvas) {
        if (state == null) {
            return;
        }

        int columns = getStatusColumns();
        int width = (getWidth() - (columns + 1) * PADDING) / columns;
        if (width <= 0) {
            return;
        }
        int index = 0;
        canvas.setFont(getFont().deriveFont(Font.PLAIN, 12f));
        for (UnitType character : UnitType.values()) {
            if (!state.hasCharacter(character) || character == playerCharacter) {
                continue;
            }
            int x = PADDING + index % columns * (width + PADDING);
            int y = 2 * PADDING + PHASE_HEIGHT + index / columns * (STATUS_HEIGHT + 3);
            drawCharacterCard(canvas, character, x, y, width);
            index++;
        }
    }

    private void drawCharacterCard(Graphics2D canvas, UnitType character, int x, int y, int width) {
        MatchArt.drawCard(canvas, x, y, width, STATUS_HEIGHT, CARD_EDGE);
        MatchArt.drawPortrait(canvas, character, x + 5, y + 3, 24, character == playerCharacter);
        int respawnSeconds = state.getRemainingRespawnSeconds(character);
        long hp = (long) Math.ceil(state.getCurrentHp(character));
        String health = respawnSeconds > 0 ? "Возрождение " + respawnSeconds + " с" : "HP " + hp;
        PlayerProgressState progress = state.getPlayerProgress(character);
        canvas.setColor(MatchArt.TEXT);
        canvas.drawString(character.getDisplayName() + "  ·  " + health, x + 36, y + 13);
        canvas.setColor(MatchArt.MUTED_TEXT);
        canvas.drawString("Золото " + progress.gold() + "  ·  XP " + progress.experience(), x + 36, y + 25);
    }

    private void drawAbilityStatus(Graphics2D canvas) {
        int y = getHeight() - getShopHeight() - ABILITY_HEIGHT - PADDING / 2;
        int width = getWidth() - 2 * PADDING;
        if (state == null || !state.hasCharacter(playerCharacter) || abilityLabel == null || y < getMapTop() || width < 100) {
            return;
        }

        MatchArt.drawCard(canvas, PADDING, y, width, ABILITY_HEIGHT, CARD_EDGE);
        MatchArt.drawPortrait(canvas, playerCharacter, PADDING + 8, y + 8, 46, true);
        drawLocalPlayerStats(canvas, PADDING + 63, y);
        int right = PADDING + width - 58;
        if (playerCharacter == UnitType.MORGAT) {
            drawLocalAbility(canvas, right, y + 7, true, width >= 560);
            drawLocalAbility(canvas, right - 54, y + 7, false, false);
        } else {
            drawLocalAbility(canvas, right, y + 7, false, width >= 440);
        }
    }

    private void drawLocalPlayerStats(Graphics2D canvas, int x, int y) {
        PlayerProgressState progress = state.getPlayerProgress(playerCharacter);
        int respawn = state.getRemainingRespawnSeconds(playerCharacter);
        long hp = (long) Math.ceil(state.getCurrentHp(playerCharacter));
        canvas.setFont(getFont().deriveFont(Font.BOLD, 14f));
        canvas.setColor(MatchArt.TEXT);
        canvas.drawString(playerCharacter.getDisplayName(), x, y + 18);
        canvas.setFont(getFont().deriveFont(Font.PLAIN, 12f));
        canvas.setColor(MatchArt.characterColor(playerCharacter));
        canvas.drawString(respawn > 0 ? "Возрождение " + respawn + " с" : "HP " + hp, x, y + 34);
        int mana = state.getMana(playerCharacter);
        drawMana(canvas, x, y, mana);
        canvas.setColor(MatchArt.GOLD);
        canvas.drawString("Золото " + progress.gold() + "  ·  XP " + progress.experience(), x, y + 50);
    }

    private void drawMana(Graphics2D canvas, int x, int y, int mana) {
        int left = x + (getWidth() >= 420 ? 115 : 56);
        int width = getWidth() >= 420 ? 96 : 72;
        int filled = width * mana / Match.MAX_MANA;
        canvas.setColor(new Color(34, 51, 72));
        canvas.fillRoundRect(left, y + 22, width, 15, 5, 5);
        if (filled > 0) {
            canvas.setColor(new Color(51, 102, 171));
            canvas.fillRoundRect(left, y + 22, filled, 15, 5, 5);
        }
        canvas.setColor(MatchArt.MANA);
        canvas.drawString("Мана " + mana, left + 4, y + 34);
    }

    private void drawLocalAbility(Graphics2D canvas, int x, int y, boolean stride, boolean showName) {
        if (stride) {
            MatchArt.drawTyrantStrideIcon(canvas, x, y, 48);
        } else {
            MatchArt.drawAbilityIcon(canvas, playerCharacter, x, y, 48);
        }
        String key = stride ? "E" : playerCharacter == UnitType.MORGAT ? "Q" : "W";
        canvas.setFont(getFont().deriveFont(Font.BOLD, 11f));
        canvas.setColor(MatchArt.TEXT);
        canvas.drawString(key, x + 5, y + 13);

        int cooldown = stride ? state.getTyrantStrideCooldownSeconds() : state.getRemainingAbilityCooldownSeconds(playerCharacter);
        boolean available = getDrawnPhase().isPresent() && isLivingCharacter(playerCharacter)
                && state.getPhase() != MatchPhase.FINAL_PREPARATION;
        boolean enoughMana = state.getMana(playerCharacter) >= Match.ABILITY_MANA_COST;
        if (cooldown > 0 || !available || !enoughMana) {
            canvas.setColor(new Color(8, 12, 18, 220));
            canvas.fillRoundRect(x + 7, y + 15, 34, 23, 7, 7);
            canvas.setColor(MatchArt.TEXT);
            String status = !available ? "—" : cooldown > 0 ? Integer.toString(cooldown) : "MP";
            canvas.drawString(status, x + 24 - canvas.getFontMetrics().stringWidth(status) / 2, y + 31);
        }
        if (showName) {
            canvas.setFont(getFont().deriveFont(Font.PLAIN, 13f));
            canvas.setColor(MatchArt.MUTED_TEXT);
            String name = stride ? "Поступь Тирана" : abilityLabel;
            int end = stride ? x - 62 : x - 8;
            canvas.drawString(name, end - canvas.getFontMetrics().stringWidth(name), y + 29);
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
            if (moveMarker != null) {
                MatchArt.drawMoveMarker(canvas, toScreen(moveMarker, originX, originY, halfCellHeight), halfCellHeight);
            }
            drawAbilityAnimations(canvas, originX, originY, halfCellHeight);
            int markerSize = getCharacterDiameter(halfCellHeight);
            long now = System.nanoTime();
            drawNeutralMonsters(canvas, originX, originY, halfCellHeight, markerSize, now);
            drawCharacters(canvas, originX, originY, halfCellHeight, markerSize, now);
            drawAttackAnimations(canvas, originX, originY, halfCellHeight, now);
            drawnMarkerSize = markerSize;
            drawnHalfCellHeight = halfCellHeight;
            drawnOriginX = originX;
            drawnOriginY = originY;
            drawnPhase = state.getPhase();
        }
    }

    private void drawAbilityAnimations(Graphics2D canvas, int originX, int originY, int halfCellHeight) {
        long now = System.nanoTime();
        for (Map.Entry<UnitType, Animation> entry : abilityAnimations.entrySet()) {
            Animation animation = entry.getValue();
            double progress = (now - animation.startedAtNanos) / (double) ABILITY_ANIMATION_NANOS;
            if (progress < 1) {
                MatchArt.drawAbilityEffect(canvas, entry.getKey(), toScreen(animation.from, originX, originY, halfCellHeight),
                        toScreen(animation.to, originX, originY, halfCellHeight), halfCellHeight, progress);
            }
        }
    }

    private void drawAttackAnimations(Graphics2D canvas, int originX, int originY, int halfCellHeight, long now) {
        for (AttackAnimation animation : attackAnimations) {
            double progress = (now - animation.startedAtNanos) / (double) ATTACK_ANIMATION_NANOS;
            if (progress < 1) {
                AttackEvent event = animation.event;
                MatchArt.drawBasicAttack(canvas, event.getAttacker().orElse(null),
                        toScreen(event.getOrigin(), originX, originY, halfCellHeight),
                        toScreen(event.getTarget(), originX, originY, halfCellHeight), progress);
            }
        }
    }

    private Point toScreen(PlayerPosition position, int originX, int originY, int halfCellHeight) {
        return new Point(toScreenX(position.row(), position.column(), originX, halfCellHeight),
                toScreenY(position.row(), position.column(), originY, halfCellHeight));
    }

    private void drawMap(Graphics2D canvas, int originX, int originY, int halfCellHeight) {
        int safeZoneInset = state == null ? 0 : state.getSafeZoneInset();
        PlayerPosition riftPosition = state == null ? null : state.getGoldenRiftPosition().orElse(null);
        boolean forest = map == developmentMap;
        for (int row = 0; row < map.getRowCount(); row++) {
            for (int column = 0; column < map.getColumnCount(); column++) {
                int x = toScreenX(row, column, originX, halfCellHeight);
                int y = toScreenY(row, column, originY, halfCellHeight);
                MatchArt.drawTile(canvas, x, y, halfCellHeight, forest, map.isWalkable(row, column), (row + 2 * column) % 3);
                if (forest && column == map.getColumnCount() / 2) {
                    MatchArt.drawForestDivider(canvas, x, y, halfCellHeight);
                }
                if (riftPosition != null && riftPosition.row() == row && riftPosition.column() == column) {
                    MatchArt.drawRift(canvas, x, y, halfCellHeight);
                }
                boolean dangerous = row < safeZoneInset || row >= map.getRowCount() - safeZoneInset
                        || column < safeZoneInset || column >= map.getColumnCount() - safeZoneInset;
                if (dangerous && map.isWalkable(row, column)) {
                    MatchArt.drawDanger(canvas, x, y, halfCellHeight);
                }
            }
        }
    }

    private void drawNeutralMonsters(Graphics2D canvas, int originX, int originY, int halfCellHeight, int size, long now) {
        drawnNeutralMonsterPositions = new HashMap<>();
        List<NeutralMonsterState> monsters = state.getNeutralMonsterStates();
        for (int index = 0; index < monsters.size(); index++) {
            NeutralMonsterState monster = monsters.get(index);
            double hp = monster.currentHp();
            if (hp <= 0) {
                continue;
            }

            PlayerPosition position = motionPosition(monsterMotions.get(index), monster.position(), now);
            int left = toScreenX(position.row(), position.column(), originX, halfCellHeight) - size / 2;
            int top = toScreenY(position.row(), position.column(), originY, halfCellHeight) - size / 2 - size / 3;
            MatchArt.drawMonster(canvas, left, top, size);
            if (attackMarkerMonster != null && attackMarkerMonster == index) {
                MatchArt.drawAttackMarker(canvas, left, top, size);
            }
            drawnNeutralMonsterPositions.put(index, new Point(left, top));

            String label = "HP " + (long) Math.ceil(hp);
            canvas.setColor(MatchArt.TEXT);
            canvas.drawString(label, left, top - 3);
        }
    }

    private void drawCharacters(Graphics2D canvas, int originX, int originY, int halfCellHeight, int diameter, long now) {
        Map<Point, List<UnitType>> groups = groupCharacters(originX, originY, halfCellHeight, now);
        for (Map.Entry<Point, List<UnitType>> group : groups.entrySet()) {
            if (group.getValue().size() == 1) {
                drawCharacterGroup(canvas, group.getKey(), group.getValue(), diameter, now);
            }
        }
        for (Map.Entry<Point, List<UnitType>> group : groups.entrySet()) {
            if (group.getValue().size() > 1) {
                drawCharacterGroup(canvas, group.getKey(), group.getValue(), diameter, now);
            }
        }
        drawnCharacterGroups = groups;
    }

    private Map<Point, List<UnitType>> groupCharacters(int originX, int originY, int halfCellHeight, long now) {
        Map<Point, List<UnitType>> groups = new LinkedHashMap<>();
        for (UnitType character : UnitType.values()) {
            if (!isLivingCharacter(character)) {
                continue;
            }

            PlayerPosition position = motionPosition(characterMotions.get(character), state.getPosition(character), now);
            int x = toScreenX(position.row(), position.column(), originX, halfCellHeight);
            int y = toScreenY(position.row(), position.column(), originY, halfCellHeight);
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

    private void drawCharacterGroup(Graphics2D canvas, Point center, List<UnitType> characters, int diameter, long now) {
        int markerDiameter = getMarkerDiameter(diameter, characters.size());
        for (int index = 0; index < characters.size(); index++) {
            UnitType character = characters.get(index);
            Point topLeft = getMarkerPosition(center, markerDiameter, characters.size(), index);
            MatchArt.drawUnit(canvas, character, topLeft.x, topLeft.y, markerDiameter, character == playerCharacter,
                    getStride(character, now));
            if (character == UnitType.MORGAT && state.isTyrantStrideActive()) {
                MatchArt.drawTyrantStride(canvas, topLeft.x, topLeft.y, markerDiameter);
            }
            if (character == attackMarkerCharacter) {
                MatchArt.drawAttackMarker(canvas, topLeft.x, topLeft.y, markerDiameter);
            }
            drawCombatEffect(canvas, character, topLeft, markerDiameter);
        }
    }

    private int getStride(UnitType character, long now) {
        Animation motion = characterMotions.get(character);
        if (motion == null || motion.from == motion.to || now - motion.startedAtNanos >= MOTION_ANIMATION_NANOS) {
            return 0;
        }
        return (now / 120_000_000L & 1) == 0 ? 1 : -1;
    }

    private void drawCombatEffect(Graphics2D canvas, UnitType character, Point topLeft, int diameter) {
        long hitUntil = hitUntilNanos.getOrDefault(character, 0L);
        if (hitUntil != 0 && hitUntil - System.nanoTime() > 0) {
            canvas.setColor(new Color(255, 141, 116));
        } else {
            return;
        }
        canvas.drawOval(topLeft.x - 2, topLeft.y - 2, diameter + 3, diameter + 3);
    }

    private void handleMousePress(MouseEvent event, UnitType playerCharacter, Consumer<PlayerPosition> moveAction,
                                  Consumer<UnitType> attackAction, Consumer<Integer> neutralMonsterAttackAction) {
        if (getDrawnPhase().isEmpty() || !isLivingCharacter(playerCharacter)) {
            return;
        }

        if (event.getButton() == MouseEvent.BUTTON1) {
            findMoveTarget(event.getPoint()).ifPresent(target -> {
                moveMarker = target;
                moveMarkerUntilNanos = System.nanoTime() + MOVE_MARKER_NANOS;
                animationTimer.start();
                repaint();
                moveAction.accept(target);
            });
        } else if (event.getButton() == MouseEvent.BUTTON3) {
            handleAttackPress(event.getPoint(), playerCharacter, attackAction, neutralMonsterAttackAction);
        }
    }

    private void handleAttackPress(Point click, UnitType playerCharacter, Consumer<UnitType> attackAction,
                                   Consumer<Integer> neutralMonsterAttackAction) {
        Optional<UnitType> character = findAttackTarget(click);
        if (character.isPresent()) {
            character.filter(target -> (target == UnitType.MORGAT) != (playerCharacter == UnitType.MORGAT))
                    .filter(this::isLivingCharacter).ifPresent(target -> {
                        markAttackTarget(target, null);
                        attackAction.accept(target);
                    });
        } else {
            findNeutralMonsterAttackTarget(click).ifPresent(target -> {
                markAttackTarget(null, target);
                neutralMonsterAttackAction.accept(target);
            });
        }
    }

    private void markAttackTarget(UnitType character, Integer monster) {
        attackMarkerCharacter = character;
        attackMarkerMonster = monster;
        attackMarkerUntilNanos = System.nanoTime() + ATTACK_MARKER_NANOS;
        animationTimer.start();
        repaint();
    }

    private void useIceSealUnderCursor(Runnable morgatAction, Consumer<Integer> monsterAction) {
        Point cursor = getMousePosition();
        if (cursor == null) {
            return;
        }

        UnitType target = findAttackTarget(cursor).orElse(null);
        if (target == UnitType.MORGAT && isLivingCharacter(target)) {
            morgatAction.run();
        } else if (target == null && drawnPhase == MatchPhase.DEVELOPMENT) {
            findNeutralMonsterAttackTarget(cursor).ifPresent(monsterAction);
        }
    }

    private void useShadowStepUnderCursor(Consumer<PlayerPosition> shadowStepAction) {
        Point cursor = getMousePosition();
        if (cursor != null) {
            findMoveTarget(cursor).ifPresent(shadowStepAction);
        }
    }

    private boolean isLivingCharacter(UnitType character) {
        return state != null && state.hasCharacter(character) && state.getCurrentHp(character) > 0;
    }

    private Optional<PlayerPosition> findMoveTarget(Point click) {
        double horizontalOffset = (click.x - drawnOriginX) / (2.0 * drawnHalfCellHeight);
        double verticalOffset = (click.y - drawnOriginY) / (double) drawnHalfCellHeight;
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
                return monsters.get(index).currentHp() > 0 ? Optional.of(index) : Optional.empty();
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
        for (int index = 0; index < characters.size(); index++) {
            Point topLeft = getMarkerPosition(center, markerDiameter, characters.size(), index);
            if (isInsideMarker(click, topLeft.x, topLeft.y, markerDiameter)) {
                return Optional.of(characters.get(index));
            }
        }
        return Optional.empty();
    }

    private boolean isInsideMarker(Point click, int x, int y, int diameter) {
        return click.x >= x && click.x < x + diameter && click.y >= y && click.y < y + diameter;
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
        int abilityStatusHeight = abilityLabel == null ? 0 : ABILITY_HEIGHT;
        return getHeight() - getMapTop() - PADDING - getShopHeight() - abilityStatusHeight;
    }

    private int getShopHeight() {
        return shop.isVisible() ? shop.getHeight() : 0;
    }

    private int getMapTop() {
        int columns = getStatusColumns();
        int rows = (UnitType.values().length - 1 + columns - 1) / columns;
        return 2 * PADDING + PHASE_HEIGHT + rows * (STATUS_HEIGHT + 3);
    }

    private int getStatusColumns() {
        if (getWidth() >= 700) {
            return 3;
        }
        return getWidth() >= 480 ? 2 : 1;
    }

    private int getCharacterDiameter(int halfCellHeight) {
        return Math.min(CHARACTER_DIAMETER, 2 * halfCellHeight);
    }

    private int getMarkerDiameter(int diameter, int characterCount) {
        return characterCount == 1 ? diameter : Math.max(1, diameter * 4 / 5);
    }

    private Point getMarkerPosition(Point center, int diameter, int characterCount, int index) {
        int row = index / 2;
        int rows = (characterCount + 1) / 2;
        int rowCount = Math.min(2, characterCount - row * 2);
        int rowWidth = rowCount * diameter + (rowCount - 1) * MARKER_GAP;
        int height = rows * diameter + (rows - 1) * MARKER_GAP;
        int x = center.x - rowWidth / 2 + index % 2 * (diameter + MARKER_GAP);
        int y = center.y - height / 2 - diameter / 3 + row * (diameter + MARKER_GAP);
        return new Point(x, y);
    }

    private int toScreenX(double row, double column, int originX, int halfCellHeight) {
        return (int) Math.round(originX + (column - row) * 2 * halfCellHeight);
    }

    private int toScreenY(double row, double column, int originY, int halfCellHeight) {
        return (int) Math.round(originY + (column + row) * halfCellHeight);
    }

    private record Animation(PlayerPosition from, PlayerPosition to, long startedAtNanos) {
    }

    private record AttackAnimation(AttackEvent event, long startedAtNanos) {
    }



}
