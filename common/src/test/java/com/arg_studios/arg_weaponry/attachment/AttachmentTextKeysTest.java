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
        assertEquals("attachment_category.muzzle", AttachmentTextKeys.categoryKey(new AttachmentCategory("muzzle")));
        assertNull(AttachmentTextKeys.nameKey(null));
        assertNull(AttachmentTextKeys.categoryKey(null));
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
    void everyShippedAttachmentAndCategoryHasAnEnglishEntry() throws Exception {
        java.util.Set<String> keys = englishKeys();
        // The four attachments the default pack ships, with the description the details box shows under the name.
        for (String[] attachment : new String[][] {
                {"arg_pack", "arg_suppressor"}, {"arg_pack", "dmr_default_scope_tooltip.json"},
                {"arg_pack", "reflex_sight"}, {"arg_pack", "skeleton_grip"}}) {
            ResourceId id = new ResourceId(attachment[0], attachment[1]);
            assertTrue(keys.contains(AttachmentTextKeys.nameKey(id)),
                    "missing English name for " + id.asString());
            assertTrue(keys.contains(AttachmentTextKeys.descriptionKey(id)),
                    "missing English description for " + id.asString());
        }
        for (String category : List.of("muzzle", "scope", "grips", "stock", "barrel", "magazine", "custom")) {
            assertTrue(keys.contains(AttachmentTextKeys.categoryKey(new AttachmentCategory(category))),
                    "missing English category label for " + category);
        }
    }

    @Test
    void theEmptySlotLabelIsTheExactEnglishPhrase() throws Exception {
        assertEquals("No attachment", englishValue("gui.arg_weaponry.attachments.no_attachment"));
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
                List.of(), List.of(), resource, resource, null, null, java.util.Set.of(), List.of(), null);
    }

    private static java.util.Set<String> englishKeys() throws Exception {
        return com.arg_studios.arg_weaponry.json.JsoncReader.parse(englishJson()).getAsJsonObject().keySet();
    }

    private static String englishValue(String key) throws Exception {
        return com.arg_studios.arg_weaponry.json.JsoncReader.parse(englishJson()).getAsJsonObject()
                .get(key).getAsString();
    }

    private static String englishJson() throws Exception {
        try (java.io.InputStream in = AttachmentTextKeysTest.class.getClassLoader()
                .getResourceAsStream("assets/arg_weaponry/lang/en_us.json")) {
            if (in == null) {
                throw new IllegalStateException("assets/arg_weaponry/lang/en_us.json is missing");
            }
            return new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
    }
}
