package com.arg_studios.arg_weaponry.client.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.pack.ContentPackSource;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * How a weapon selects a HUD, checked against the shipped documents.
 *
 * <h2>Why this does not load a {@code WeaponDefinition}</h2>
 * <p>{@code common}'s test source set is deliberately headless - no Minecraft, no DataFixerUpper - and a weapon definition
 * cannot exist without {@code FireMode}, whose codecs come from DataFixerUpper. Loading a whole definition here would fail
 * for a reason that has nothing to do with HUDs.</p>
 *
 * <p>So the association is asserted from both ends instead: the weapon documents the mod ships declare a HUD reference that
 * the HUD loader resolves, and the parser recognises {@code hud_id} as a documented property (so a pack using it gets no
 * "unknown property" finding). The precedence between the two spellings and the fallback are covered where they belong: in
 * {@link WeaponHudConfigs} (a weapon that names nothing, or names a document that is missing, gets the built-in HUD).</p>
 */
class WeaponHudAssociationTest {

    private static final Path SHIPPED_PACK = shippedPackRoot();

    @Test
    void everyShippedWeaponDeclaresAHudThatResolves() throws Exception {
        ContentPack pack = new ContentPack("arg_default_pack", ContentPackSource.BUNDLED, null, SHIPPED_PACK,
                List.of("arg_pack"));
        int checked = 0;
        for (Path weaponFile : shippedWeapons()) {
            JsonObject weapon = JsoncReader.parse(Files.readString(weaponFile, StandardCharsets.UTF_8))
                    .getAsJsonObject();
            String reference = reference(weapon);
            if (reference == null) {
                continue;
            }
            checked++;
            assertTrue(WeaponHudConfigs.resolve(pack, reference).isPresent(),
                    weaponFile.getFileName() + " selects the HUD '" + reference + "', which must exist");
            WeaponHudConfig config = WeaponHudConfigs.instance().get(pack, reference);
            assertFalse(config.sourceName().equals("built-in defaults"),
                    "the HUD of " + weaponFile.getFileName() + " must not fall back to the built-in one");
        }
        WeaponHudConfigs.instance().clear();
        assertTrue(checked > 0, "the shipped pack has at least one weapon that selects a HUD");
    }

    @Test
    void theShippedWeaponsShareOneHudDocument() throws Exception {
        ContentPack pack = new ContentPack("arg_default_pack", ContentPackSource.BUNDLED, null, SHIPPED_PACK,
                List.of("arg_pack"));
        List<String> references = shippedWeapons().stream().map(WeaponHudAssociationTest::referenceOf)
                .filter(java.util.Objects::nonNull).distinct().toList();
        WeaponHudConfigs.instance().clear();

        for (String reference : references) {
            assertTrue(WeaponHudConfigs.instance().find(pack, reference).isPresent(), reference);
        }
        assertEquals(references.size(), WeaponHudConfigs.instance().size(),
                "one document per distinct reference, read once however many weapons select it");
        WeaponHudConfigs.instance().clear();
    }

    private static String referenceOf(Path weaponFile) {
        try {
            return reference(JsoncReader.parse(Files.readString(weaponFile, StandardCharsets.UTF_8))
                    .getAsJsonObject());
        } catch (Exception e) {
            throw new IllegalStateException("the shipped weapon must be valid JSON: " + weaponFile, e);
        }
    }

    /** @return the HUD reference a weapon document declares, {@code hud_id} first, then {@code custom_hud_ui}. */
    private static String reference(JsonObject weapon) {
        JsonElement hudId = weapon.get("hud_id");
        if (hudId != null && hudId.isJsonPrimitive()) {
            return hudId.getAsString();
        }
        JsonElement legacy = weapon.get("custom_hud_ui");
        return legacy != null && legacy.isJsonPrimitive() ? legacy.getAsString() : null;
    }

    private static List<Path> shippedWeapons() throws Exception {
        Path directory = SHIPPED_PACK.resolve("assets/arg_pack/weapons_registry/weapons");
        try (var walk = Files.walk(directory)) {
            return walk.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(".json")).sorted().toList();
        }
    }

    private static Path shippedPackRoot() {
        Path path = Path.of("src/main/resources/assets/arg_weaponry/weapon_packs/arg_default_pack");
        return Files.isDirectory(path) ? path
                : Path.of("common/src/main/resources/assets/arg_weaponry/weapon_packs/arg_default_pack");
    }
}
