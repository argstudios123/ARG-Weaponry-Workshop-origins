package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.category.AttachmentCategory;
import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentTextKeys;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * The attachment interface's naming rules: the translation keys, the readable fallback, and the promise that an internal
 * identifier never reaches a label.
 */
class AttachmentTextKeysTest {

    @Test
    void anIdentifierBecomesReadableWords() {
        assertEquals("Skeleton Grip", AttachmentTextKeys.pretty("skeleton_grip"));
        assertEquals("Dmr Default Scope", AttachmentTextKeys.pretty("dmr_default_scope_tooltip.json"));
        assertEquals("Arg Suppressor", AttachmentTextKeys.pretty("arg_suppressor"));
        assertEquals("Reflex Sight", AttachmentTextKeys.pretty("reflex-sight"));
        assertEquals("Muzzle", AttachmentTextKeys.pretty("muzzle"));
    }

    @Test
    void aNamespacedIdentifierIsPrettifiedByItsPath() {
        assertEquals("Arg Suppressor", AttachmentTextKeys.pretty("arg_pack:arg_suppressor"));
        assertEquals("Skeleton Grip", AttachmentTextKeys.pretty("some_pack:skeleton_grip"));
    }

    @Test
    void anEmptyOrMissingIdentifierShowsNothingRatherThanNull() {
        assertEquals("", AttachmentTextKeys.pretty(null));
        assertEquals("", AttachmentTextKeys.pretty(""));
        assertEquals("", AttachmentTextKeys.pretty("   "));
        assertEquals("", AttachmentTextKeys.pretty("arg_pack:"));
    }

    @Test
    void separatorsCollapseIntoOneSpace() {
        assertEquals("A B", AttachmentTextKeys.pretty("a__b"));
        assertEquals("A B", AttachmentTextKeys.pretty("a / b"));
        assertEquals("Scope Mount", AttachmentTextKeys.pretty("scope/mount"));
    }

    @Test
    void theKeysLiveUnderTheAttachmentsOwnNamespace() {
        ResourceId id = new ResourceId("arg_pack", "arg_suppressor");
        assertEquals("attachment.arg_pack.arg_suppressor", AttachmentTextKeys.nameKey(id));
        assertEquals("attachment.arg_pack.arg_suppressor.description", AttachmentTextKeys.descriptionKey(id));
        assertNull(AttachmentTextKeys.nameKey(null));
        assertNull(AttachmentTextKeys.descriptionKey(null));
    }

    @Test
    void aCategoryKeyTheLanguageLacksNeverReachesThePlayerAsARawKey() {
        assertEquals("Stocks",
                AttachmentTextKeys.categoryLabel("stocks", "arg_pack.category.stocks.name", null),
                "the pack lang has no entry for the declared key, so the readable category name is shown instead");
        assertEquals("Magazines",
                AttachmentTextKeys.categoryLabel("magazines", "arg_pack.category.magazines.name",
                        "arg_pack.category.magazines.name"),
                "a language that echoes the key back counts as a missing translation");
        assertEquals("Muzzles",
                AttachmentTextKeys.categoryLabel("muzzle", "arg_pack.category.muzzle.name", "Muzzles"),
                "a translated key is shown as the language wrote it");
        assertEquals("thermal", AttachmentTextKeys.categoryLabel("thermal", null, null),
                "a category that declared no key keeps its identifier, exactly as before");
        assertEquals("", AttachmentTextKeys.categoryLabel(null, "arg_pack.category.stocks.name", null));
        assertEquals("", AttachmentTextKeys.categoryLabel("  ", "arg_pack.category.stocks.name", null));
    }

    @Test
    void theFallbackNamePrefersTheAuthoredNameAndFallsBackToTheId() {
        AttachmentDefinition authored = definition("arg_pack:arg_suppressor", "ARG Suppressor", "muzzle");
        assertEquals("ARG Suppressor", AttachmentTextKeys.fallbackName(authored));

        AttachmentDefinition identifierOnly = definition("arg_pack:skeleton_grip", "skeleton_grip", "grips");
        assertEquals("Skeleton Grip", AttachmentTextKeys.fallbackName(identifierOnly));

        AttachmentDefinition unnamed = definition("arg_pack:reflex_sight", "  ", "scope");
        assertEquals("Reflex Sight", AttachmentTextKeys.fallbackName(unnamed));

        assertEquals("", AttachmentTextKeys.fallbackName(null));
    }

    @Test
    void everyShippedAttachmentHasANameInItsPackLanguageFile() throws Exception {
        java.util.Set<String> keys = packEnglishKeys();
        // The four attachments the default pack ships. Their names live in the pack's own language file now: the mod
        // language carries no pack content at all.
        for (String[] attachment : new String[][] {
                {"arg_pack", "arg_suppressor"}, {"arg_pack", "dmr_default_scope"},
                {"arg_pack", "reflex_sight"}, {"arg_pack", "skeleton_grip"}}) {
            ResourceId id = new ResourceId(attachment[0], attachment[1]);
            assertTrue(keys.contains("item." + attachment[0] + "." + attachment[1]),
                    "missing item name for " + id.asString());
            assertTrue(keys.contains(AttachmentTextKeys.nameKey(id)),
                    "missing attachment name for " + id.asString());
        }
    }

    @Test
    void theEmptySlotLabelIsTheExactEnglishPhrase() throws Exception {
        assertEquals("No attachment", englishValue("gui.arg_weaponry.attachments.no_attachment"));
    }

    @Test
    void theEquippedLabelIsAModLanguageEntryDefaultingToEquipped() throws Exception {
        assertEquals("gui.arg_weaponry.attachments.equipped", AttachmentTextKeys.EQUIPPED_KEY);
        assertEquals("Equipped", AttachmentTextKeys.EQUIPPED_FALLBACK);
        assertEquals("Equipped", englishValue(AttachmentTextKeys.EQUIPPED_KEY),
                "the label shown on the installed attachment must come from the mod language file, so it can be renamed");
    }

    @Test
    void inventoryGatingAndToastStringsAreInEnglish() throws Exception {
        assertEquals("Not in inventory", englishValue("gui.arg_weaponry.attachments.not_in_inventory"));
        assertEquals("Not supported", englishValue("gui.arg_weaponry.attachments.not_supported"));
        assertEquals("%s installed", englishValue("gui.arg_weaponry.attachments.installed"));
        assertEquals("%s removed", englishValue("gui.arg_weaponry.attachments.removed"));
        assertEquals("%s → %s", englishValue("gui.arg_weaponry.attachments.swapped"));
        assertEquals("Apply", englishValue("gui.arg_weaponry.attachments.footer.apply"));
        assertEquals("Remove", englishValue("gui.arg_weaponry.attachments.footer.remove"));
    }

    private static AttachmentDefinition definition(String id, String name, String category) {
        int colon = id.indexOf(':');
        ResourceId resource = new ResourceId(id.substring(0, colon), id.substring(colon + 1));
        return new AttachmentDefinition(resource, resource, name, null, new AttachmentCategory(category),
                List.of(), true, List.of(), resource, resource, null, null, null, null, java.util.Set.of(), List.of(),
                null);
    }

    private static java.util.Set<String> packEnglishKeys() throws Exception {
        return com.arg_studios.arg_weaponry.json.JsoncReader.parse(packEnglishJson()).getAsJsonObject().keySet();
    }

    private static String englishValue(String key) throws Exception {
        return com.arg_studios.arg_weaponry.json.JsoncReader.parse(englishJson()).getAsJsonObject()
                .get(key).getAsString();
    }

    private static String packEnglishJson() throws Exception {
        return resource("assets/arg_weaponry/weapon_packs/arg_default_pack/assets/arg_pack/lang/en_us.json");
    }

    private static String englishJson() throws Exception {
        return resource("assets/arg_weaponry/lang/en_us.json");
    }

    private static String resource(String path) throws Exception {
        try (java.io.InputStream in = AttachmentTextKeysTest.class.getClassLoader().getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalStateException(path + " is missing");
            }
            return new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
    }
}
