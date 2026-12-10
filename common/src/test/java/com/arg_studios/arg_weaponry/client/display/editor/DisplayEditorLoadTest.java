package com.arg_studios.arg_weaponry.client.display.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.display.AttachmentStaticContexts;
import com.arg_studios.arg_weaponry.client.display.AmmunitionDisplay;
import com.arg_studios.arg_weaponry.client.display.DisplayTransform;
import com.arg_studios.arg_weaponry.client.display.WeaponDisplay;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The editor loads the same display_views numbers the in-game renderer uses, for a weapon, an
 * attachment and an ammo item, in every context.
 */
class DisplayEditorLoadTest {

    private static final String WEAPON = "assets/arg_weaponry/weapon_packs/arg_default_pack/assets/"
            + "arg_pack/display/weapons/assault_rifles/ak74m/ak74m.json";
    private static final String ATTACHMENT = "assets/arg_weaponry/weapon_packs/arg_default_pack/assets/"
            + "arg_pack/display/attachments/scopes/dmr_default_scope_tooltip.json.json";
    private static final String AMMO = "assets/arg_weaponry/weapon_packs/arg_default_pack/assets/"
            + "arg_pack/display/ammunition/dmrs_ammo/dmr_ammo.json";

    @Test
    void aWeaponAttachmentAndAmmoLoadTheRendererValuesForEveryContext() {
        WeaponDisplay weapon = weaponDisplay(WEAPON);
        WeaponDisplay attachment = weaponDisplay(ATTACHMENT);
        AmmunitionDisplay ammo = ammoDisplay(AMMO);

        DisplayEditorValues weaponValues = new DisplayEditorValues();
        weaponValues.loadTransforms(context -> DisplayEditorSource.weapon(weapon, context));
        DisplayEditorValues attachmentValues = new DisplayEditorValues();
        attachmentValues.loadTransforms(context -> DisplayEditorSource.attachment(attachment, context));
        DisplayEditorValues ammoValues = new DisplayEditorValues();
        ammoValues.loadTransforms(context -> DisplayEditorSource.ammo(ammo, context));

        for (String context : DisplayEditorValues.WEAPON_CONTEXTS) {
            assertSameTransform(context, DisplayEditorSource.weapon(weapon, context),
                    weaponValues.transform(context));
        }
        for (String context : DisplayEditorValues.ITEM_CONTEXTS) {
            assertSameTransform(context, DisplayEditorSource.attachment(attachment, context),
                    attachmentValues.transform(context));
            assertSameTransform(context, AttachmentStaticContexts.transform(attachment, context),
                    attachmentValues.transform(context));
            assertSameTransform(context, DisplayEditorSource.ammo(ammo, context),
                    ammoValues.transform(context));
        }
    }

    @Test
    void aMissingLefthandKeyFallsBackToTheRighthandValues() {
        DisplayTransform right = new DisplayTransform(new Vec3(1.0F, 2.0F, 3.0F), new Vec3(10.0F, 20.0F, 30.0F),
                new Vec3(0.5F, 0.5F, 0.5F));
        Map<String, DisplayTransform> transforms = Map.of("thirdperson_righthand", right);
        DisplayTransform left = DisplayEditorSource.resolve(transforms, "thirdperson_lefthand", false);
        assertSameTransform("thirdperson_lefthand", right, left);
        DisplayEditorValues values = new DisplayEditorValues();
        values.loadTransforms(context -> DisplayEditorSource.resolve(transforms, context, false));
        assertEquals(1.0F, values.get("thirdperson_lefthand", DisplayEditorValues.TRANSLATION), 0.0F);
        assertEquals(20.0F, values.get("thirdperson_lefthand", DisplayEditorValues.ROTATION + 1), 0.0F);
    }

    @Test
    void firstPersonLefthandFallsBackThroughFirstPersonThenThirdPerson() {
        DisplayTransform thirdRight = new DisplayTransform(new Vec3(4.0F, 5.0F, 6.0F), Vec3.ZERO,
                new Vec3(1.0F, 1.0F, 1.0F));
        Map<String, DisplayTransform> transforms = Map.of("thirdperson_righthand", thirdRight);
        DisplayTransform firstLeft = DisplayEditorSource.resolve(transforms, "firstperson_lefthand", true);
        assertSameTransform("firstperson_lefthand", thirdRight, firstLeft);
    }

    @Test
    void copyBetweenHandsKeepsIdenticalAuthoredValues() {
        DisplayEditorValues values = new DisplayEditorValues();
        values.set("thirdperson_righthand", DisplayEditorValues.TRANSLATION, 2.0F);
        values.set("thirdperson_righthand", DisplayEditorValues.ROTATION + 1, 15.0F);
        float[] copied = values.get("thirdperson_righthand").clone();
        for (int field = 0; field < DisplayEditorValues.FIELD_COUNT; field++) {
            values.set("thirdperson_lefthand", field, copied[field], false);
        }
        assertEquals(2.0F, values.get("thirdperson_lefthand", DisplayEditorValues.TRANSLATION), 0.0F);
        assertEquals(15.0F, values.get("thirdperson_lefthand", DisplayEditorValues.ROTATION + 1), 0.0F);
        assertEquals("thirdperson_righthand", DisplayEditorSource.otherHand("thirdperson_lefthand"));
        assertEquals("firstperson_lefthand", DisplayEditorSource.otherHand("firstperson_righthand"));
    }

    @Test
    void attachmentFirstPersonFallsBackToTheMatchingThirdPersonKey() {
        WeaponDisplay attachment = weaponDisplay(ATTACHMENT);
        assertTrue(!attachment.transforms().containsKey("firstperson_righthand"));
        DisplayTransform third = attachment.transform("thirdperson_righthand");
        DisplayTransform first = DisplayEditorSource.attachment(attachment, "firstperson_righthand");
        assertSameTransform("firstperson_righthand", third, first);

        DisplayEditorValues values = new DisplayEditorValues();
        values.loadTransforms(context -> DisplayEditorSource.attachment(attachment, context));
        assertEquals(third.translation().x(), values.get("firstperson_righthand", 0), 1.0E-5F);
        assertEquals(third.translation().y(), values.get("firstperson_righthand", 1), 1.0E-5F);
        assertEquals(third.translation().z(), values.get("firstperson_righthand", 2), 1.0E-5F);
    }

    @Test
    void ak74mThirdRightLoadsThePackTranslationWithZeroRotation() {
        WeaponDisplay weapon = weaponDisplay(WEAPON);
        DisplayEditorValues values = new DisplayEditorValues();
        values.loadTransforms(context -> DisplayEditorSource.weapon(weapon, context));
        assertEquals(0.02F, values.get("thirdperson_righthand", DisplayEditorValues.TRANSLATION), 1.0E-5F);
        assertEquals(1.19F, values.get("thirdperson_righthand", DisplayEditorValues.TRANSLATION + 1), 1.0E-5F);
        assertEquals(-3.33F, values.get("thirdperson_righthand", DisplayEditorValues.TRANSLATION + 2), 1.0E-5F);
        assertEquals(0.0F, values.get("thirdperson_righthand", DisplayEditorValues.ROTATION), 0.0F);
        assertEquals(0.0F, values.get("thirdperson_righthand", DisplayEditorValues.ROTATION + 1), 0.0F);
        assertEquals(0.0F, values.get("thirdperson_righthand", DisplayEditorValues.ROTATION + 2), 0.0F);
        assertEquals(0.59F, values.get("thirdperson_righthand", DisplayEditorValues.SCALE), 1.0E-5F);
    }

    private static void assertSameTransform(String context, DisplayTransform expected, DisplayTransform actual) {
        assertEquals(expected.translation().x(), actual.translation().x(), 1.0E-5F, context + " TX");
        assertEquals(expected.translation().y(), actual.translation().y(), 1.0E-5F, context + " TY");
        assertEquals(expected.translation().z(), actual.translation().z(), 1.0E-5F, context + " TZ");
        assertEquals(expected.rotation().x(), actual.rotation().x(), 1.0E-5F, context + " RX");
        assertEquals(expected.rotation().y(), actual.rotation().y(), 1.0E-5F, context + " RY");
        assertEquals(expected.rotation().z(), actual.rotation().z(), 1.0E-5F, context + " RZ");
        assertEquals(expected.scale().x(), actual.scale().x(), 1.0E-5F, context + " SX");
        assertEquals(expected.scale().y(), actual.scale().y(), 1.0E-5F, context + " SY");
        assertEquals(expected.scale().z(), actual.scale().z(), 1.0E-5F, context + " SZ");
    }

    private static WeaponDisplay weaponDisplay(String resource) {
        JsonObject document = read(resource);
        ResourceId id = new ResourceId("arg_pack", "display/test");
        return new WeaponDisplay(id, id, id, null, null, transforms(document));
    }

    private static AmmunitionDisplay ammoDisplay(String resource) {
        JsonObject document = read(resource);
        ResourceId id = new ResourceId("arg_pack", "display/ammo");
        return new AmmunitionDisplay(id, AmmunitionDisplay.Mode.ITEM, null, null, null, null,
                transforms(document));
    }

    private static Map<String, DisplayTransform> transforms(JsonObject document) {
        JsonObject views = document.getAsJsonObject("display_views");
        assertNotNull(views);
        Map<String, DisplayTransform> transforms = new LinkedHashMap<>();
        for (String context : DisplayEditorValues.ALL_CONTEXTS) {
            JsonElement element = views.get(context);
            if (element == null || !element.isJsonObject()) {
                continue;
            }
            JsonObject entry = element.getAsJsonObject();
            transforms.put(context, new DisplayTransform(
                    vector(entry, "translation"), vector(entry, "rotation"), vector(entry, "scale")));
        }
        return transforms;
    }

    private static Vec3 vector(JsonObject entry, String key) {
        if (!entry.has(key)) {
            return null;
        }
        JsonArray array = entry.getAsJsonArray(key);
        return new Vec3(array.get(0).getAsFloat(), array.get(1).getAsFloat(), array.get(2).getAsFloat());
    }

    private static JsonObject read(String resource) {
        try (InputStream stream = DisplayEditorLoadTest.class.getClassLoader().getResourceAsStream(resource)) {
            assertNotNull(stream, resource);
            JsonElement root = JsoncReader.parse(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
            return root.getAsJsonObject();
        } catch (Exception exception) {
            throw new AssertionError("could not read " + resource, exception);
        }
    }
}
