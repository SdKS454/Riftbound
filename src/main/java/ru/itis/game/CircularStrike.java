package ru.itis.game;

import java.util.ArrayList;
import java.util.List;

public class CircularStrike {

    private final BasicAttack attack;

    public CircularStrike(double damage, double radius) {
        attack = new BasicAttack(damage, radius);
    }

    public int use(Unit attacker, List<Unit> targets) {

        if (attacker == null || targets == null) {
            throw new IllegalArgumentException("The attacker and targets are required");
        }

        List<Unit> uniqueTargets = collectUniqueTargets(targets);
        int hits = 0;
        for (Unit target : uniqueTargets) {
            if (attacker.tryAttack(target, attack)) {
                hits++;
            }
        }
        return hits;
    }

    private List<Unit> collectUniqueTargets(List<Unit> targets) {

        List<Unit> uniqueTargets = new ArrayList<>();

        for (Unit target : targets) {

            if (target == null) {
                throw new IllegalArgumentException("A target is required");
            }

            if (!uniqueTargets.contains(target)) {
                uniqueTargets.add(target);
            }
        }

        return uniqueTargets;
    }
}
