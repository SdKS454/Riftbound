package ru.itis.game;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BasicAttackTest {

    @Test
    void damagesTargetAtMaximumRange() {

        BasicAttack attack = new BasicAttack(25, 2);
        Health attacker = new Health(100);
        Health target = new Health(100);

        assertTrue(attack.tryAttack(attacker, target, 2));
        assertEquals(75.0, target.getCurrentHp());
    }

    @Test
    void leavesTargetUnchangedBeyondRange() {

        BasicAttack attack = new BasicAttack(25, 2);
        Health attacker = new Health(100);
        Health target = new Health(100);

        assertFalse(attack.tryAttack(attacker, target, 3));
        assertEquals(100.0, target.getCurrentHp());
    }

    @Test
    void deadAttackerCannotAttack() {

        BasicAttack attack = new BasicAttack(25, 2);
        Health attacker = new Health(100);
        Health target = new Health(100);
        attacker.decreaseBy(100);

        assertFalse(attack.tryAttack(attacker, target, 1));
        assertEquals(100.0, target.getCurrentHp());
    }
}
