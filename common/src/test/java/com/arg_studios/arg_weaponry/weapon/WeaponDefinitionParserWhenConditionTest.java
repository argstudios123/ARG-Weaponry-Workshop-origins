package com.arg_studios.arg_weaponry.weapon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.client.animation.IdleAnimationSelector;
import com.arg_studios.arg_weaponry.core.PackDiagnostic;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

/**
 * The {@code when} property of an animation or reload entry, read in both of its spellings.
 *
 * <p>A pack may write the condition as a string ({@code "when": "random"}) or as an array of strings
 * ({@code "when": ["ammoCount > 0", "random"]}) where every item must hold. The parser normalizes the array into the
 * one conjunction spelling the evaluators read ({@code ammoCount > 0 && random}) and never reports a finding for a
 * well-formed declaration of either kind. The three readers that share the property - {@code readAnimationSelections}
 * (idle/inspect/fire/holster), {@code readDrawSelections} and {@code readReloadSteps} - are exercised, and so is the
 * shipped weapon that already writes the array form.</p>
 */
class WeaponDefinitionParserWhenConditionTest {

    @Test
    void aStringWhenIsKeptExactlyAsWritten() {
        ValidationReport report = new ValidationReport();

        List<WeaponDefinition.AnimationSelection> fire = parser(report).readAnimationSelections(
                JsonParser.parseString("""
                        { "fire_anims": [
                          { "name": "anim.model.fire2", "duration": 0.36, "when": "random" },
                          { "name": "anim.model.fire_last", "duration": 0.36, "when": "ammoCount == 0" }
                        ] }
                        """).getAsJsonObject(), "fire_anims");

        assertEquals(2, fire.size());
        assertEquals("random", fire.get(0).when());
        assertEquals("ammoCount == 0", fire.get(1).when());
        assertTrue(report.diagnostics().isEmpty(), "a plain string must not produce a finding: " + report.diagnostics());
    }

    @Test
    void anArrayWhenIsNormalizedIntoAConjunction() {
        ValidationReport report = new ValidationReport();

        List<WeaponDefinition.AnimationSelection> fire = parser(report).readAnimationSelections(
                JsonParser.parseString("""
                        { "fire_anims": [
                          { "name": "anim.model.fire", "duration": 0.36,
                            "when": ["ammoCount > 0", "random"] },
                          { "name": "anim.model.fire2", "duration": 0.36, "when": "random" }
                        ] }
                        """).getAsJsonObject(), "fire_anims");

        assertEquals(2, fire.size());
        assertEquals("ammoCount > 0 && random", fire.get(0).when(),
                "every item of the array must be satisfied, so they are joined and never lost");
        assertEquals("random", fire.get(1).when());
        assertTrue(report.diagnostics().isEmpty(),
                "a well-formed array must not produce a finding: " + report.diagnostics());

        assertEquals(Boolean.FALSE, IdleAnimationSelector.matches(fire.get(0).when(), 0),
                "the ammo item still gates the entry");
        assertEquals(Boolean.TRUE, IdleAnimationSelector.matches(fire.get(0).when(), 1));
    }

    @Test
    void anArrayItemThatIsNotAStringIsReportedAndTheRestIsKept() {
        ValidationReport report = new ValidationReport();

        List<WeaponDefinition.AnimationSelection> fire = parser(report).readAnimationSelections(
                JsonParser.parseString("""
                        { "fire_anims": [
                          { "name": "anim.model.fire", "duration": 0.36,
                            "when": ["ammoCount > 0", 7, "random"] }
                        ] }
                        """).getAsJsonObject(), "fire_anims");

        assertEquals("ammoCount > 0 && random", fire.get(0).when());
        assertEquals(1, report.diagnostics().size(), report.diagnostics().toString());
        assertTrue(report.diagnostics().get(0).location().endsWith("fire_anims[0].when[1]"),
                "the finding points at the offending item: " + report.diagnostics().get(0).location());
    }

    @Test
    void aWhenThatIsNeitherStringNorArrayIsReportedAndIgnored() {
        ValidationReport report = new ValidationReport();

        List<WeaponDefinition.AnimationSelection> fire = parser(report).readAnimationSelections(
                JsonParser.parseString("""
                        { "fire_anims": [
                          { "name": "anim.model.fire", "duration": 0.36, "when": true }
                        ] }
                        """).getAsJsonObject(), "fire_anims");

        assertEquals(1, fire.size());
        assertNull(fire.get(0).when(), "the property is ignored, which means 'always', exactly as before");
        assertEquals(1, report.diagnostics().size(), report.diagnostics().toString());
        assertEquals(PackDiagnostic.Severity.WARNING, report.diagnostics().get(0).severity());
    }

    @Test
    void theDrawAndReloadReadersAcceptTheArrayFormToo() {
        ValidationReport report = new ValidationReport();
        WeaponDefinitionParser parser = parser(report);

        List<WeaponDefinition.DrawSelection> draws = parser.readDrawSelections(
                JsonParser.parseString("""
                        { "draw_anims": [
                          { "name": "anim.model.draw", "duration": 0.9,
                            "when": ["ammoCount > 0", "random"] }
                        ] }
                        """).getAsJsonObject());
        assertEquals("ammoCount > 0 && random", draws.get(0).when());

        List<WeaponDefinition.ReloadStep> steps = parser.readReloadSteps(
                JsonParser.parseString("""
                        { "reload_sequences": [
                          { "stage": "prepare", "animation": "anim.model.reload_a", "duration": 0.4,
                            "when": ["ammo_count >= 0", "random"] }
                        ] }
                        """).getAsJsonObject());
        assertEquals("ammo_count >= 0 && random", steps.get(0).when());
        assertTrue(report.diagnostics().isEmpty(), "both array forms must read silently: " + report.diagnostics());
    }

    @Test
    void theShippedWeaponThatWritesTheArrayFormParsesAndSelectsAmongItsRandomClips() throws Exception {
        String resource = "assets/arg_weaponry/weapon_packs/arg_default_pack/assets/arg_pack/"
                + "weapons_registry/weapons/assault_rifles/akr74ru.json";
        JsonObject document;
        try (InputStream stream = WeaponDefinitionParserWhenConditionTest.class.getClassLoader()
                .getResourceAsStream(resource)) {
            if (stream == null) {
                throw new IllegalStateException("The shipped weapon resource " + resource
                        + " is not on the test classpath");
            }
            document = JsoncReader.parse(new String(stream.readAllBytes(), StandardCharsets.UTF_8))
                    .getAsJsonObject();
        }
        ValidationReport report = new ValidationReport();
        List<WeaponDefinition.AnimationSelection> fire =
                parser(report).readAnimationSelections(document, "fire_anims");

        assertEquals(4, fire.size());
        assertEquals("ammoCount > 0 && random", fire.get(0).when(),
                "the shipped array is read as a conjunction, not dropped as an unknown type");
        assertEquals("random", fire.get(1).when());
        assertEquals("random", fire.get(2).when());
        assertEquals("ammoCount == 0", fire.get(3).when());
        assertTrue(report.diagnostics().isEmpty(), "the shipped declaration must read silently: " + report.diagnostics());

        assertEquals("anim.model.fire_last",
                IdleAnimationSelector.select(fire, 0).animation().orElse(null),
                "the last-round clip still wins on an empty magazine");
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 200; i++) {
            seen.add(IdleAnimationSelector.select(fire, 5).animation().orElse(null));
        }
        assertEquals(Set.of("anim.model.fire", "anim.model.fire2", "anim.model.fire3"), seen,
                "all three random entries are eligible above zero rounds");
    }

    // ---------------------------------------------------------------- helpers

    private static WeaponDefinitionParser parser(ValidationReport report) {
        return new WeaponDefinitionParser("arg_pack", "weapons/when_test.json",
                new ResourceId("arg_pack", "weapons/when_test"), report);
    }
}
