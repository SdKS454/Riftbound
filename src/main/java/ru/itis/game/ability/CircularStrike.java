package ru.itis.game.ability;

import java.util.ArrayList;
import java.util.List;

import ru.itis.game.BasicAttack;
import ru.itis.game.Unit;

public class CircularStrike {

    private final BasicAttack attack;

    public CircularStrike(double damage, double radius) {
        attack = new BasicAttack(damage, radius);
    }

    public int use(Unit attacker, List<Unit> targets) {
        return hitTargets(attacker, targets).size();
    }

    public List<Unit> hitTargets(Unit attacker, List<Unit> targets) {

        if (attacker == null || targets == null) {
            throw new IllegalArgumentException("The attacker and targets are required");
        }

        List<Unit> uniqueTargets = collectUniqueTargets(targets);
        List<Unit> hits = new ArrayList<>();
        for (Unit target : uniqueTargets) {
            if (attacker.tryAttack(target, attack)) {
                hits.add(target);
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
