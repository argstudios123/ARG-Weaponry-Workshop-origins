package com.arg_studios.arg_weaponry.client.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.google.gson.JsonObject;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

/**
 * The {@code random} keyword in the HUD low-ammunition condition.
 *
 * <p>The notification schema has no list of alternatives, so the keyword is a coin flip gated by the comparison the
 * condition declares (or the configured threshold when it declares none). The flip is drawn once per magazine state -
 * the rounds in the magazine and its capacity - and kept until that state changes, so a frame never re-rolls and the
 * notification never flickers.</p>
 */
class AmmoConditionRandomTest {

    private static final int ROLLS = 200;

    @Test
    void randomAloneGatesTheConfiguredThreshold() {
        AmmoCondition.Parsed parsed = AmmoCondition.parse("random", 0.25);

        assertTrue(parsed.isValid(), parsed.problem());
        AmmoCondition.RandomCondition condition =
                assertInstanceOf(AmmoCondition.RandomCondition.class, parsed.condition());
        assertInstanceOf(AmmoCondition.CapacityThreshold.class, condition.comparison(),
                "'random' alone keeps the meaning of a condition with no comparison: the legacy threshold");

        // Above the threshold the condition never holds, whatever the roll.
        for (int attempt = 0; attempt < ROLLS; attempt++) {
            assertFalse(condition.matches(WeaponHudData.of(9, 10, 30, null, false)),
                    "a magazine well above the threshold is never 'low'");
        }

        // Each capacity is a new magazine state, so the pool is rolled again and both outcomes appear.
        Set<Boolean> seen = new HashSet<>();
        for (int capacity = 10; capacity < 10 + ROLLS; capacity++) {
            seen.add(condition.matches(WeaponHudData.of(1, capacity, 30, null, false)));
        }
        assertEquals(Set.of(true, false), seen, "the roll decides whether the notice shows for a magazine state");
    }

    @Test
    void theRollIsHeldForAFixedMagazineStateAndNeverFlickers() {
        AmmoCondition condition = AmmoCondition.parse("ammoCount < 5 && random", 0.25).condition();
        WeaponHudData state = WeaponHudData.of(3, 30, 30, null, false);

        boolean first = condition.matches(state);
        for (int frame = 0; frame < ROLLS; frame++) {
            assertEquals(first, condition.matches(state),
                    "the same magazine state must answer the same on every frame");
        }
    }

    @Test
    void aComparisonNextToRandomStillGatesIt() {
        AmmoCondition condition = AmmoCondition.parse("ammoCount < 5 && random", 0.25).condition();

        for (int attempt = 0; attempt < ROLLS; attempt++) {
            assertFalse(condition.matches(WeaponHudData.of(5, 30, 30, null, false)),
                    "five rounds are not below five, so the roll is never consulted");
            assertFalse(condition.matches(WeaponHudData.of(7, 30, 30, null, false)));
        }

        Set<Boolean> seen = new HashSet<>();
        for (int round = 0; round < ROLLS; round++) {
            seen.add(condition.matches(WeaponHudData.of(round % 5, 30, 30, null, false)));
        }
        assertEquals(Set.of(true, false), seen,
                "below five rounds each changed count is a new state and rolls again");
    }

    @Test
    void theKeywordWorksOnEitherSideAndCombinesWithTheLegacyKeyword() {
        AmmoCondition leading = AmmoCondition.parse("random && ammoCount < 5", 0.25).condition();
        AmmoCondition legacy = AmmoCondition.parse("low_ammo && random", 0.25).condition();

        assertInstanceOf(AmmoCondition.RandomCondition.class, leading);
        assertInstanceOf(AmmoCondition.RandomCondition.class, legacy);
        assertInstanceOf(AmmoCondition.Threshold.class, ((AmmoCondition.RandomCondition) leading).comparison());
        assertInstanceOf(AmmoCondition.CapacityThreshold.class,
                ((AmmoCondition.RandomCondition) legacy).comparison());

        for (int attempt = 0; attempt < ROLLS; attempt++) {
            assertFalse(leading.matches(WeaponHudData.of(6, 30, 30, null, false)));
            assertFalse(leading.matches(WeaponHudData.of(1, 0, 30, null, false)),
                    "an unlimited magazine is never low on ammunition, exactly like every other condition");
            assertFalse(legacy.matches(WeaponHudData.of(1, 0, 30, null, false)));
        }
    }

    @Test
    void aMalformedConditionCombinedWithRandomIsStillReported() {
        AmmoCondition.Parsed unknown = AmmoCondition.parse("random && nonsense", 0.25);
        assertFalse(unknown.isValid());
        assertInstanceOf(AmmoCondition.Never.class, unknown.condition());

        AmmoCondition.Parsed tooMany = AmmoCondition.parse("random && ammoCount < 5 && ammoCount > 1", 0.25);
        assertFalse(tooMany.isValid());
        assertInstanceOf(AmmoCondition.Never.class, tooMany.condition());
    }

    @Test
    void theExistingConditionsAreUnchanged() {
        assertInstanceOf(AmmoCondition.CapacityThreshold.class, AmmoCondition.parse(null, 0.25).condition());
        assertInstanceOf(AmmoCondition.CapacityThreshold.class, AmmoCondition.parse("low_ammo", 0.25).condition());
        AmmoCondition.Parsed threshold = AmmoCondition.parse("ammoCount < 5", 0.25);
        assertTrue(threshold.isValid());
        assertInstanceOf(AmmoCondition.Threshold.class, threshold.condition(),
                "a plain comparison is not wrapped in a roll");
        assertTrue(threshold.condition().matches(WeaponHudData.of(4, 30, 30, null, false)));
        assertFalse(threshold.condition().matches(WeaponHudData.of(5, 30, 30, null, false)));
        assertFalse(AmmoCondition.parse("reserve < 5", 0.25).isValid());
    }

    @Test
    void theHudParserReadsTheRandomConditionFromTheDocument() throws Exception {
        ValidationReport report = new ValidationReport();
        JsonObject root = JsoncReader.parse("""
                {
                  "low_ammo_text_on_crosshair": { "condition": "ammoCount < 5 && random" }
                }
                """).getAsJsonObject();

        WeaponHudConfig config = WeaponHudConfigParser.parse(root, "test_pack", "hud_ui/test.json",
                new ResourceId("test_pack", "test"), report);

        assertTrue(report.diagnostics().isEmpty(), "the document must read silently: " + report.diagnostics());
        assertEquals("ammoCount < 5 && random", config.lowAmmo().conditionSource());
        assertTrue(config.lowAmmo().conditionIsUsable());
        assertInstanceOf(AmmoCondition.RandomCondition.class, config.lowAmmo().condition());
    }
}
