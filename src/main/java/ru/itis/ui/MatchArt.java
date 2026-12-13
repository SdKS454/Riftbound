package ru.itis.ui;

import ru.itis.game.UnitType;

import javax.swing.*;
import java.awt.*;

final class MatchArt {

    static final Color TEXT = new Color(236, 232, 214);
    static final Color MUTED_TEXT = new Color(176, 191, 186);
    static final Color GOLD = new Color(243, 193, 91);
    static final Color MANA = new Color(121, 177, 253);
    private static final Color[] GRASS = {
            new Color(54, 91, 73), new Color(48, 82, 68), new Color(62, 99, 77)
    };
    private static final Color[] STONE = {
            new Color(94, 103, 113), new Color(83, 91, 104), new Color(101, 111, 121)
    };

    private MatchArt() {
    }

    static void drawBackdrop(Graphics2D canvas, int width, int height, boolean forest) {
        Color glow = forest ? new Color(35, 57, 48) : new Color(46, 47, 66);
        canvas.setPaint(new GradientPaint(width / 2f, height / 3f, glow, 0, height, new Color(12, 17, 23)));
        canvas.fillRect(0, 0, width, height);
    }

    static void drawCard(Graphics2D canvas, int x, int y, int width, int height, Color edge) {
        canvas.setColor(new Color(19, 26, 33, 225));
        canvas.fillRoundRect(x, y, width, height, 12, 12);
        canvas.setColor(edge);
        canvas.drawRoundRect(x, y, width - 1, height - 1, 12, 12);
    }

    static void drawTile(Graphics2D canvas, int x, int y, int h, boolean forest, boolean walkable, int pattern) {
        Polygon top = diamond(x, y, h);
        Color base = (forest ? GRASS : STONE)[pattern];
        if (!walkable) {
            base = base.darker();
        }
        canvas.setColor(base.darker().darker());
        canvas.fillPolygon(diamond(x, y + Math.max(2, h / 4), h));
        canvas.setColor(base);
        canvas.fillPolygon(top);
        canvas.setColor(base.darker());
        canvas.drawPolygon(top);

        if (walkable && h >= 6) {
            drawTileDetail(canvas, x, y, h, forest, pattern);
        } else if (!walkable && forest && h >= 6) {
            drawTree(canvas, x, y, h);
        } else if (!walkable && h >= 6) {
            drawStoneBlock(canvas, x, y, h);
        }
    }

    static void drawDanger(Graphics2D canvas, int x, int y, int h) {
        Polygon area = diamond(x, y, h);
        canvas.setColor(new Color(161, 41, 61, 150));
        canvas.fillPolygon(area);
        canvas.setColor(new Color(243, 116, 113, 155));
        canvas.drawPolygon(area);
        canvas.drawLine(x - h / 2, y + h / 4, x + h / 2, y - h / 4);
    }

    static void drawRift(Graphics2D canvas, int x, int y, int h) {
        canvas.setColor(new Color(245, 180, 59, 105));
        canvas.fillPolygon(diamond(x, y, h));
        canvas.setColor(GOLD);
        canvas.drawOval(x - h, y - h / 2, 2 * h, h);
        canvas.drawOval(x - h / 2, y - h / 4, h, h / 2);
        canvas.drawLine(x, y - h / 2, x, y + h / 2);
    }

    static void drawForestDivider(Graphics2D canvas, int x, int y, int h) {
        canvas.setColor(new Color(68, 109, 124, 160));
        canvas.fillPolygon(diamond(x, y, h));
        canvas.setColor(new Color(155, 194, 187, 120));
        canvas.drawLine(x + h, y - h / 2, x - h, y + h / 2);
    }

    static void drawMoveMarker(Graphics2D canvas, Point point, int halfCellHeight) {
        int radius = Math.max(4, halfCellHeight / 2);
        canvas.setColor(new Color(89, 226, 154, 90));
        canvas.fillOval(point.x - radius, point.y - radius / 2, 2 * radius, radius);
        canvas.setColor(new Color(145, 251, 177));
        canvas.drawOval(point.x - radius, point.y - radius / 2, 2 * radius, radius);
        canvas.drawLine(point.x - 3, point.y, point.x + 3, point.y);
        canvas.drawLine(point.x, point.y - 3, point.x, point.y + 3);
    }

    static void drawAttackMarker(Graphics2D canvas, int x, int y, int size) {
        int inset = 4;
        int edge = size + 2 * inset;
        canvas.setColor(new Color(255, 116, 95));
        canvas.drawOval(x - inset, y - inset, edge, edge);
        canvas.drawLine(x + size / 2, y - inset - 4, x + size / 2, y);
        canvas.drawLine(x + size / 2, y + size, x + size / 2, y + size + inset + 4);
    }

    static void drawTyrantStride(Graphics2D canvas, int x, int y, int size) {
        canvas.setColor(new Color(249, 156, 80, 140));
        canvas.drawOval(x - 3, y + size / 2, size + 6, Math.max(4, size / 2));
        canvas.setColor(GOLD);
        canvas.drawArc(x - 6, y + size / 3, size + 12, Math.max(6, size / 2), 195, 160);
    }

    static void drawTyrantStrideIcon(Graphics2D canvas, int x, int y, int size) {
        drawCard(canvas, x, y, size, size, GOLD);
        drawTyrantStride(canvas, x + 12, y + 9, size - 24);
        canvas.setColor(GOLD);
        canvas.drawLine(x + 13, y + 31, x + 34, y + 13);
        canvas.drawLine(x + 19, y + 35, x + 36, y + 20);
    }

    static void drawAbilityEffect(Graphics2D canvas, UnitType character, Point from, Point to, int h, double progress) {
        Graphics2D effect = (Graphics2D) canvas.create();
        try {
            effect.setComposite(AlphaComposite.SrcOver.derive((float) (1 - 0.8 * progress)));
            effect.setStroke(new BasicStroke(Math.max(2, h / 6f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            switch (character) {
                case KAEL -> drawSwordArc(effect, from, h, progress);
                case LYRA -> drawDashTrail(effect, from, to);
                case EIRA -> drawIce(effect, from, to, h, progress);
                case MORGAT -> drawShockwave(effect, from, h, progress);
            }
        } finally {
            effect.dispose();
        }
    }

    static void drawBasicAttack(Graphics2D canvas, UnitType attacker, Point from, Point to, double progress) {
        Graphics2D effect = (Graphics2D) canvas.create();
        try {
            effect.setComposite(AlphaComposite.SrcOver.derive((float) (1 - progress * 0.8)));
            effect.setStroke(new BasicStroke(2.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            if (attacker == UnitType.LYRA || attacker == UnitType.EIRA) {
                drawProjectile(effect, from, to, progress, attacker == UnitType.EIRA);
            } else {
                drawMeleeImpact(effect, attacker, from, to, progress);
            }
        } finally {
            effect.dispose();
        }
    }

    private static void drawProjectile(Graphics2D effect, Point from, Point to, double progress, boolean magic) {
        double tip = Math.min(1, progress * 2.5);
        double tail = Math.max(0, tip - (magic ? 0.28 : 0.50));
        int x = interpolate(from.x, to.x, tip);
        int y = interpolate(from.y, to.y, tip) - 5;
        effect.setColor(magic ? new Color(124, 230, 251) : new Color(234, 205, 255));
        effect.drawLine(interpolate(from.x, to.x, tail), interpolate(from.y, to.y, tail) - 5, x, y);
        if (magic) {
            effect.fillOval(x - 4, y - 4, 8, 8);
            effect.setColor(new Color(232, 254, 255));
            effect.fillOval(x - 2, y - 2, 4, 4);
        }
        if (tip == 1) {
            effect.drawLine(x - 6, y, x + 6, y);
            effect.drawLine(x, y - 5, x, y + 5);
        }
    }

    private static void drawMeleeImpact(Graphics2D effect, UnitType attacker, Point from, Point to, double progress) {
        effect.setColor(attacker == null ? new Color(213, 171, 106) : characterColor(attacker));
        int size = 8 + (int) (progress * 24);
        int angle = (int) Math.toDegrees(Math.atan2(from.y - to.y, to.x - from.x));
        effect.drawArc(to.x - size / 2, to.y - size / 2 - 5, size, size, angle - 65, 130);
        effect.drawLine(to.x - 4, to.y - 8, to.x + 4, to.y - 2);
    }

    static void drawAbilityIcon(Graphics2D canvas, UnitType character, int x, int y, int size) {
        drawCard(canvas, x, y, size, size, characterColor(character));
        Graphics2D icon = (Graphics2D) canvas.create(x + 2, y + 2, size - 4, size - 4);
        try {
            int center = (size - 4) / 2;
            Point from = new Point(center, center);
            Point to = new Point(2 * center - 5, center - 6);
            if (character == UnitType.LYRA) {
                from = new Point(6, center + 6);
            }
            drawAbilityEffect(icon, character, from, to, Math.max(3, size / 9), 0.45);
        } finally {
            icon.dispose();
        }
    }

    private static void drawSwordArc(Graphics2D effect, Point point, int h, double progress) {
        int width = (int) (3 * h + 5 * h * progress);
        int height = width / 2;
        int angle = 25 + (int) (150 * progress);
        effect.setColor(GOLD);
        effect.drawArc(point.x - width / 2, point.y - height / 2, width, height, angle, 285);
        effect.setColor(TEXT);
        effect.drawArc(point.x - width / 2 + 3, point.y - height / 2 + 2, width - 6, height - 4, angle + 50, 150);
    }

    private static void drawShockwave(Graphics2D effect, Point point, int h, double progress) {
        int radius = (int) (h + 4 * h * progress);
        effect.setColor(new Color(255, 115, 91));
        effect.drawOval(point.x - radius, point.y - radius / 2, 2 * radius, radius);
        effect.setColor(new Color(255, 191, 122));
        for (int index = 0; index < 8; index++) {
            double angle = index * Math.PI / 4;
            int x = (int) (radius * Math.cos(angle));
            int y = (int) (radius * Math.sin(angle) / 2);
            effect.drawLine(point.x + x / 2, point.y + y / 2, point.x + x, point.y + y);
        }
    }

    private static void drawDashTrail(Graphics2D effect, Point from, Point to) {
        effect.setColor(new Color(159, 110, 229));
        effect.drawLine(from.x, from.y - 5, to.x, to.y - 5);
        effect.drawLine(from.x, from.y + 5, to.x, to.y + 5);
        effect.setColor(new Color(231, 207, 255));
        effect.drawLine(from.x, from.y, to.x, to.y);
        effect.drawOval(from.x - 7, from.y - 4, 14, 8);
    }

    private static void drawIce(Graphics2D effect, Point from, Point to, int h, double progress) {
        effect.setColor(new Color(135, 231, 255));
        effect.drawLine(from.x, from.y, to.x, to.y);
        int radius = (int) (h / 2 + h * progress);
        effect.drawOval(to.x - radius, to.y - radius / 2, 2 * radius, radius);
        effect.setColor(new Color(221, 250, 255));
        for (int index = -1; index <= 1; index++) {
            int x = to.x + index * radius / 2;
            int y = to.y + Math.abs(index) * radius / 4;
            int height = Math.max(4, radius - Math.abs(index) * radius / 3);
            effect.fillPolygon(new int[]{x - 3, x, x + 3, x}, new int[]{y, y - height, y, y + 3}, 4);
        }
    }

    private static int interpolate(int from, int to, double progress) {
        return (int) Math.round(from + (to - from) * progress);
    }

    static void drawPortrait(Graphics2D canvas, UnitType character, int x, int y, int size, boolean player) {
        Color color = characterColor(character);
        if (size == 1) {
            canvas.setColor(color);
            canvas.fillRect(x, y, 1, 1);
            return;
        }
        canvas.setColor(new Color(10, 14, 20, 200));
        canvas.fillOval(x, y, size, size);
        canvas.setColor(player ? GOLD : color);
        canvas.drawOval(x, y, size - 1, size - 1);
        if (size < 10) {
            canvas.setColor(color);
            canvas.fillOval(x + 1, y + 1, Math.max(1, size - 2), Math.max(1, size - 2));
            return;
        }

        Graphics2D icon = (Graphics2D) canvas.create(x, y, size, size);
        try {
            icon.scale(size / 24.0, size / 24.0);
            icon.setColor(color);
            drawCharacterIcon(icon, character);
        } finally {
            icon.dispose();
        }
    }

    static void drawMonster(Graphics2D canvas, int x, int y, int size) {
        drawGroundShadow(canvas, x, y, size, false);
        Graphics2D body = (Graphics2D) canvas.create(x, y, size, size);
        try {
            body.scale(size / 32.0, size / 32.0);
            body.setColor(new Color(52, 37, 27));
            body.fillOval(3, 10, 26, 19);
            body.fillRoundRect(4, 20, 7, 11, 3, 3);
            body.fillRoundRect(21, 20, 7, 11, 3, 3);
            body.setColor(new Color(161, 117, 69));
            body.fillOval(5, 9, 22, 17);
            body.fillPolygon(new int[]{6, 8, 14}, new int[]{16, 5, 13}, 3);
            body.fillPolygon(new int[]{18, 24, 26}, new int[]{13, 5, 16}, 3);
            body.setColor(new Color(191, 145, 94));
            body.fillOval(9, 13, 14, 14);
            body.setColor(new Color(43, 26, 21));
            body.fillOval(11, 21, 10, 4);
            body.setColor(GOLD);
            body.fillOval(11, 16, 3, 3);
            body.fillOval(18, 16, 3, 3);
        } finally {
            body.dispose();
        }
    }

    static void drawUnit(Graphics2D canvas, UnitType character, int x, int y, int size, boolean player, int stride) {
        if (size < 6) {
            canvas.setColor(characterColor(character));
            canvas.fillRect(x, y, size, size);
            return;
        }
        drawGroundShadow(canvas, x, y, size, player);
        Graphics2D body = (Graphics2D) canvas.create(x, y, size, size);
        try {
            body.scale(size / 32.0, size / 32.0);
            Color color = characterColor(character);
            drawBoots(body, color, stride);
            switch (character) {
                case KAEL -> drawKnight(body, color);
                case LYRA -> drawArcher(body, color);
                case EIRA -> drawMage(body, color);
                case MORGAT -> drawMorgat(body, color);
            }
        } finally {
            body.dispose();
        }
    }

    private static void drawGroundShadow(Graphics2D canvas, int x, int y, int size, boolean player) {
        int shadowY = y + 3 * size / 4;
        int shadowHeight = Math.max(2, size / 4);
        canvas.setColor(new Color(10, 13, 19, 160));
        canvas.fillOval(x + 2, shadowY, Math.max(1, size - 4), shadowHeight);
        if (player) {
            canvas.setColor(GOLD);
            canvas.drawArc(x + 2, shadowY, Math.max(1, size - 4), shadowHeight, 180, 180);
        }
    }

    private static void drawBoots(Graphics2D body, Color color, int stride) {
        body.setColor(new Color(17, 22, 31));
        body.fillRoundRect(9, 21 + stride, 6, 10, 3, 3);
        body.fillRoundRect(17, 21 - stride, 6, 10, 3, 3);
        body.setColor(color.darker());
        body.fillRect(10, 25 + stride, 4, 3);
        body.fillRect(18, 25 - stride, 4, 3);
    }

    private static void drawKnight(Graphics2D body, Color color) {
        body.setColor(color.darker().darker());
        body.fillPolygon(new int[]{9, 22, 25, 7}, new int[]{10, 10, 26, 26}, 4);
        body.setColor(color);
        body.fillRoundRect(8, 9, 16, 15, 5, 5);
        body.fillRoundRect(11, 2, 10, 9, 4, 4);
        body.setColor(new Color(38, 63, 83));
        body.fillRect(13, 6, 6, 2);
        body.setColor(new Color(120, 147, 177));
        body.fillPolygon(new int[]{3, 10, 13, 8, 4}, new int[]{13, 12, 20, 26, 21}, 5);
        body.setColor(GOLD);
        body.drawLine(7, 16, 8, 22);
        body.setColor(TEXT);
        body.fillPolygon(new int[]{24, 28, 29, 27}, new int[]{20, 5, 2, 20}, 4);
        body.setColor(GOLD);
        body.fillRect(23, 19, 6, 2);
    }

    private static void drawArcher(Graphics2D body, Color color) {
        body.setColor(color.darker().darker());
        body.fillPolygon(new int[]{10, 20, 24, 7}, new int[]{9, 9, 27, 24}, 4);
        body.setColor(color.darker());
        body.fillRoundRect(10, 9, 12, 14, 5, 5);
        body.setColor(color);
        body.fillPolygon(new int[]{10, 16, 22, 21, 11}, new int[]{7, 1, 7, 12, 12}, 5);
        body.setColor(new Color(220, 187, 157));
        body.fillOval(13, 7, 6, 4);
        body.setColor(GOLD);
        body.setStroke(new BasicStroke(2));
        body.drawArc(19, 8, 10, 19, -90, 180);
        body.setStroke(new BasicStroke(1));
        body.drawLine(24, 8, 24, 27);
        body.setColor(TEXT);
        body.drawLine(20, 17, 29, 15);
    }

    private static void drawMage(Graphics2D body, Color color) {
        body.setColor(color.darker().darker());
        body.fillPolygon(new int[]{11, 21, 25, 7}, new int[]{10, 10, 28, 28}, 4);
        body.setColor(color.darker());
        body.fillPolygon(new int[]{13, 19, 22, 11}, new int[]{11, 11, 26, 26}, 4);
        body.setColor(color);
        body.fillPolygon(new int[]{10, 16, 22, 19, 12}, new int[]{7, 1, 7, 12, 12}, 5);
        body.setColor(TEXT);
        body.fillOval(13, 7, 6, 4);
        body.drawLine(14, 14, 18, 27);
        body.setColor(new Color(135, 192, 205));
        body.fillRect(25, 9, 2, 19);
        body.setColor(new Color(159, 244, 253));
        body.fillPolygon(new int[]{23, 26, 29, 26}, new int[]{6, 1, 6, 11}, 4);
    }

    private static void drawMorgat(Graphics2D body, Color color) {
        body.setColor(new Color(58, 31, 39));
        body.fillPolygon(new int[]{4, 27, 25, 7}, new int[]{10, 10, 26, 26}, 4);
        body.setColor(color.darker().darker());
        body.fillRoundRect(5, 10, 22, 15, 6, 6);
        body.setColor(color);
        body.fillPolygon(new int[]{3, 8, 12, 8}, new int[]{11, 7, 14, 19}, 4);
        body.fillPolygon(new int[]{19, 25, 29, 25}, new int[]{14, 7, 11, 19}, 4);
        body.fillRoundRect(10, 4, 12, 10, 4, 4);
        body.setColor(new Color(248, 198, 129));
        body.fillPolygon(new int[]{9, 13, 12}, new int[]{1, 8, 11}, 3);
        body.fillPolygon(new int[]{23, 19, 20}, new int[]{1, 8, 11}, 3);
        body.setColor(new Color(76, 47, 42));
        body.drawLine(20, 27, 28, 17);
        body.setColor(TEXT);
        body.fillPolygon(new int[]{25, 29, 31, 29, 25}, new int[]{14, 13, 17, 21, 20}, 5);
    }

    static Icon createPortraitIcon(UnitType character, int size) {
        return new Icon() {
            @Override
            public int getIconWidth() {
                return size;
            }

            @Override
            public int getIconHeight() {
                return size;
            }

            @Override
            public void paintIcon(Component component, Graphics graphics, int x, int y) {
                Graphics2D canvas = (Graphics2D) graphics.create();
                try {
                    canvas.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    drawPortrait(canvas, character, x, y, size, false);
                } finally {
                    canvas.dispose();
                }
            }
        };
    }

    static Color characterColor(UnitType character) {
        return switch (character) {
            case KAEL -> new Color(124, 191, 246);
            case LYRA -> new Color(208, 154, 246);
            case EIRA -> new Color(119, 227, 213);
            case MORGAT -> new Color(247, 126, 118);
        };
    }

    private static Polygon diamond(int x, int y, int h) {
        return new Polygon(new int[]{x, x + 2 * h, x, x - 2 * h}, new int[]{y - h, y, y + h, y}, 4);
    }

    private static void drawTileDetail(Graphics2D canvas, int x, int y, int h, boolean forest, int pattern) {
        int offset = (pattern - 1) * h / 3;
        if (forest) {
            canvas.setColor(new Color(151, 174, 102, 120));
            canvas.drawLine(x + offset, y + h / 4, x + offset - h / 4, y - h / 6);
            canvas.drawLine(x + offset, y + h / 4, x + offset + h / 4, y - h / 5);
        } else {
            canvas.setColor(new Color(173, 186, 190, 100));
            canvas.drawLine(x - h, y - offset, x, y + h / 2 - offset);
            canvas.drawLine(x, y + h / 2 - offset, x + h, y - offset);
        }
    }

    private static void drawTree(Graphics2D canvas, int x, int y, int h) {
        canvas.setColor(new Color(47, 37, 29));
        canvas.fillRect(x - h / 7, y - h / 2, 2 * h / 7 + 1, 4 * h / 5);
        canvas.setColor(new Color(22, 61, 48));
        canvas.fillPolygon(new int[]{x, x + 3 * h / 4, x - 3 * h / 4},
                new int[]{y - 3 * h / 2, y, y}, 3);
        canvas.setColor(new Color(75, 120, 81));
        canvas.fillPolygon(new int[]{x, x + h / 2, x - h / 2},
                new int[]{y - 3 * h / 2, y - h / 3, y - h / 3}, 3);
    }

    private static void drawStoneBlock(Graphics2D canvas, int x, int y, int h) {
        int size = h / 2;
        canvas.setColor(new Color(49, 56, 70));
        canvas.fillPolygon(diamond(x, y, size));
        canvas.setColor(new Color(115, 123, 141));
        canvas.fillPolygon(diamond(x, y - h / 3, size));
        canvas.setColor(new Color(165, 171, 183));
        canvas.drawPolygon(diamond(x, y - h / 3, size));
    }

    private static void drawCharacterIcon(Graphics2D icon, UnitType character) {
        icon.setStroke(new BasicStroke(1.7f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        switch (character) {
            case KAEL -> {
                icon.fillPolygon(new int[]{6, 12, 18, 17, 12, 7}, new int[]{8, 5, 8, 14, 19, 14}, 6);
                icon.setColor(TEXT);
                icon.drawLine(8, 10, 16, 10);
                icon.drawLine(12, 9, 12, 16);
            }
            case LYRA -> {
                icon.drawArc(5, 4, 12, 16, -100, 200);
                icon.drawLine(10, 4, 10, 20);
                icon.drawLine(6, 12, 19, 12);
                icon.drawLine(16, 9, 19, 12);
            }
            case EIRA -> {
                icon.fillPolygon(new int[]{12, 18, 12, 6}, new int[]{4, 12, 20, 12}, 4);
                icon.setColor(TEXT);
                icon.drawLine(12, 7, 12, 17);
                icon.drawLine(8, 12, 16, 12);
            }
            case MORGAT -> {
                icon.fillPolygon(new int[]{5, 6, 10, 14, 18, 19, 17, 12, 7},
                        new int[]{5, 12, 9, 9, 12, 5, 16, 20, 16}, 9);
                icon.setColor(TEXT);
                icon.drawLine(8, 13, 10, 14);
                icon.drawLine(14, 14, 16, 13);
            }
        }
    }
}
