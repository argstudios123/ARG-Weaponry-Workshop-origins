package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.item.AttachmentItemIds;
import com.arg_studios.arg_weaponry.item.AttachmentItem;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * The attachment-item id rule: one definition, one item id, and the three refusal reasons.
 *
 * <p>The registration pass itself needs the Minecraft item registry, so what is asserted here is the decision it acts on -
 * including the duplicate that a reload would otherwise try to register twice.</p>
 */
class AttachmentItemIdTest {

    @Test
    void theItemIdIsTheAttachmentId() {
        AttachmentDefinition definition = AttachmentRegistryTest.definition("dmr_scope", "scope", List.of());

        ResourceId id = AttachmentItemIds.itemIdFor(definition);

        assertEquals("arg_pack", id.namespace());
        assertEquals("dmr_scope", id.path());
        assertEquals("arg_pack:dmr_scope", id.asString(), "the item id and the attachment id are the same string");
    }

    @Test
    void aRegisterableDefinitionIsRegistered() {
        AttachmentDefinition definition = AttachmentRegistryTest.definition("suppressor", "muzzle", List.of());

        assertEquals(AttachmentItemIds.Decision.REGISTER, AttachmentItemIds.decide(definition, true, false));
    }

    @Test
    void aMissingDefinitionIsInvalid() {
        assertEquals(AttachmentItemIds.Decision.INVALID, AttachmentItemIds.decide(null, true, false));
        assertNull(AttachmentItemIds.itemIdFor(null));
    }

    @Test
    void aForeignNamespaceIsRefused() {
        AttachmentDefinition definition = AttachmentRegistryTest.definition("red_dot", "scope", List.of());

        assertEquals(AttachmentItemIds.Decision.WRONG_NAMESPACE, AttachmentItemIds.decide(definition, false, false));
    }

    @Test
    void anIdThatIsAlreadyRegisteredIsRefusedInsteadOfOverwritten() {
        AttachmentDefinition definition = AttachmentRegistryTest.definition("acro_scope", "scope", List.of());

        assertEquals(AttachmentItemIds.Decision.DUPLICATE, AttachmentItemIds.decide(definition, true, true),
                "a second registration of the same id must be refused, which is what a reload would attempt");
    }

    @Test
    void theNamespaceIsCheckedBeforeTheDuplicate() {
        AttachmentDefinition definition = AttachmentRegistryTest.definition("laser", "accessory", List.of());

        assertEquals(AttachmentItemIds.Decision.WRONG_NAMESPACE, AttachmentItemIds.decide(definition, false, true),
                "a foreign id is reported as such even if something else already owns it");
    }

    @Test
    void everyAttachmentItemIsUnstackable() {
        assertEquals(1, AttachmentItem.DEFAULT_STACK_SIZE);
    }
}
