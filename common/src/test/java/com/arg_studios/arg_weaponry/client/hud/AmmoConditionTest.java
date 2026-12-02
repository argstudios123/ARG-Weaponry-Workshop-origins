package com.arg_studios.arg_weaponry.client.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The restricted ammunition condition.
 *
 * <p>The document writes {@code "ammoCount < 5"}; this test pins what that means, what it refuses, and that a refused value
 * can never show a warning. There is no script engine anywhere in the path - the grammar is one variable, one comparison and
 * one integer - so an injection attempt is simply an unparsable string.</p>
 */
class AmmoConditionTest {

    @Test
    void theDocumentedExpressionComparesTheLoadedMagazine() {
        AmmoCondition condition = AmmoCondition.parse("ammoCount < 5", 0.0).condition();

        assertInstanceOf(AmmoCondition.Threshold.class, condition);
        assertTrue(condition.matches(ammo(4)));
        assertFalse(condition.matches(ammo(5)), "below five means five does not match");
        assertFalse(condition.matches(ammo(6)));
    }

    @Test
    void everyComparisonOperatorWorks() {
        assertTrue(AmmoCondition.parse("ammoCount > 5", 0).condition().matches(ammo(6)));
        assertFalse(AmmoCondition.parse("ammoCount > 5", 0).condition().matches(ammo(5)));
        assertTrue(AmmoCondition.parse("ammoCount >= 5", 0).condition().matches(ammo(5)));
        assertTrue(AmmoCondition.parse("ammoCount <= 5", 0).condition().matches(ammo(5)));
        assertTrue(AmmoCondition.parse("ammoCount == 0", 0).condition().matches(ammo(0)));
        assertTrue(AmmoCondition.parse("ammoCount != 0", 0).condition().matches(ammo(1)));
        assertFalse(AmmoCondition.parse("ammoCount != 0", 0).condition().matches(ammo(0)));
        assertTrue(AmmoCondition.parse("ammoCount > -1", 0).condition().matches(ammo(0)),
                "a negative threshold is a number, not an error");
    }

    @Test
    void whitespaceIsIrrelevant() {
        for (String raw : new String[]{"ammoCount<5", "ammoCount <5", "ammoCount< 5", "  ammoCount   <   5  "}) {
            AmmoCondition.Parsed parsed = AmmoCondition.parse(raw, 0);
            assertTrue(parsed.isValid(), raw);
            assertTrue(parsed.condition().matches(ammo(4)), raw);
            assertFalse(parsed.condition().matches(ammo(5)), raw);
        }
    }

    @Test
    void anythingElseIsRefusedAndNeverMatches() {
        for (String raw : new String[]{"ammoCount", "ammoCount <", "reserve < 5", "ammoCount < five",
                "ammoCount < 5 || true", "ammoCount + 1 < 5", "low_ammo_count < 5", "5 > ammoCount",
                "ammoCount < 5; System.exit(0)", "javascript:alert(1)", "ammoCount ~ 5"}) {
            AmmoCondition.Parsed parsed = AmmoCondition.parse(raw, 0);
            assertFalse(parsed.isValid(), "must be refused: " + raw);
            assertFalse(parsed.condition().matches(ammo(0)), "a refused condition never shows: " + raw);
            assertFalse(parsed.condition().isUsable(), raw);
            assertTrue(parsed.problem().contains(raw), "the problem quotes the value: " + parsed.problem());
        }
    }

    @Test
    void theLegacyKeywordStillMeansAFractionOfTheMagazine() {
        AmmoCondition.Parsed parsed = AmmoCondition.parse("low_ammo", 0.25);

        assertTrue(parsed.isValid());
        AmmoCondition.CapacityThreshold legacy = assertInstanceOf(AmmoCondition.CapacityThreshold.class,
                parsed.condition());
        assertEquals(7, legacy.limit(30), "a quarter of thirty rounds");
        assertTrue(legacy.matches(WeaponHudData.of(7, 30, 90, "auto", false)));
        assertFalse(legacy.matches(WeaponHudData.of(8, 30, 90, "auto", false)));
        assertTrue(AmmoCondition.parse("low_ammo", 5).condition().matches(WeaponHudData.of(5, 30, 0, null, false)),
                "a value above one is an absolute round count");
    }

    @Test
    void aMissingConditionUsesTheDocumentedDefault() {
        AmmoCondition.Parsed parsed = AmmoCondition.parse(null, WeaponHudConfig.DEFAULT_LOW_AMMO_THRESHOLD);

        assertTrue(parsed.isValid());
        assertInstanceOf(AmmoCondition.CapacityThreshold.class, parsed.condition());
        assertFalse(parsed.condition().matches(ammo(30)), "a full magazine is never low");
        assertTrue(parsed.condition().matches(ammo(1)));
    }

    @Test
    void anUnlimitedMagazineIsNeverLowOnAmmo() {
        WeaponHudData unlimited = WeaponHudData.of(0, 0, 0, null, false);

        assertTrue(unlimited.unlimited());
        assertFalse(AmmoCondition.parse("ammoCount < 5", 0).condition().matches(unlimited));
        assertFalse(AmmoCondition.parse("low_ammo", 0.25).condition().matches(unlimited));
    }

    @Test
    void theConditionReadsTheMagazineAndNeverTheReserve() {
        WeaponHudData plentyInReserve = WeaponHudData.of(0, 30, 500, "auto", false);
        WeaponHudData emptyReserve = WeaponHudData.of(3, 30, 0, "auto", false);

        assertTrue(AmmoCondition.parse("ammoCount < 5", 0).condition().matches(plentyInReserve));
        assertTrue(AmmoCondition.parse("ammoCount < 5", 0).condition().matches(emptyReserve));
    }

    @Test
    void aMissingDataValueIsSimplyNoMatch() {
        assertFalse(AmmoCondition.parse("ammoCount < 5", 0).condition().matches(null));
        assertFalse(AmmoCondition.parse("low_ammo", 0.25).condition().matches(null));
    }

    private static WeaponHudData ammo(int ammo) {
        return WeaponHudData.of(ammo, 30, 90, "auto", false);
    }
}
