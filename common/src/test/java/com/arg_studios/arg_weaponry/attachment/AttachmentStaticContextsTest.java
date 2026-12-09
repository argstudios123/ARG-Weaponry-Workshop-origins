package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.display.AttachmentStaticContexts;
import com.arg_studios.arg_weaponry.client.display.DisplayTransform;
import com.arg_studios.arg_weaponry.client.display.WeaponDisplay;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import org.junit.jupiter.api.Test;

import java.util.Map;

/**
 * Attachment items draw the slot icon in GUI and the 3D model everywhere else, with a third-person fallback for
 * missing first-person transforms.
 */
class AttachmentStaticContextsTest {

    @Test
    void guiUsesTheSlotIconAndEveryOtherContextDrawsTheModel() {
        assertTrue(AttachmentStaticContexts.usesSlotIcon("gui"));
        assertFalse(AttachmentStaticContexts.rendersStatically("gui"));
        assertTrue(AttachmentStaticContexts.rendersStatically("firstperson_righthand"));
        assertTrue(AttachmentStaticContexts.rendersStatically("firstperson_lefthand"));
        assertTrue(AttachmentStaticContexts.rendersStatically("thirdperson_righthand"));
        assertTrue(AttachmentStaticContexts.rendersStatically("ground"));
        assertTrue(AttachmentStaticContexts.rendersStatically("fixed"));
        assertTrue(AttachmentStaticContexts.rendersStatically("on_shelf"));
        assertTrue(AttachmentStaticContexts.rendersStatically("head"));
    }

    @Test
    void aMissingFirstPersonTransformUsesTheMatchingThirdPersonEntry() {
        DisplayTransform thirdRight = new DisplayTransform(new Vec3(1, 2, 3), Vec3.ZERO, new Vec3(0.5F, 0.5F, 0.5F));
        DisplayTransform thirdLeft = new DisplayTransform(new Vec3(4, 5, 6), Vec3.ZERO, new Vec3(0.3F, 0.3F, 0.3F));
        WeaponDisplay display = new WeaponDisplay(new ResourceId("arg_pack", "display/attachments/grips/skeleton_grip"),
                new ResourceId("arg_pack", "attachments/underbarrel/skeleton_grip"),
                new ResourceId("arg_pack", "attachments/underbarrel/skeleton_grip"), null, null,
                Map.of("thirdperson_righthand", thirdRight, "thirdperson_lefthand", thirdLeft));

        assertEquals(thirdRight, AttachmentStaticContexts.transform(display, "firstperson_righthand"));
        assertEquals(thirdLeft, AttachmentStaticContexts.transform(display, "firstperson_lefthand"));
        assertEquals(thirdRight, AttachmentStaticContexts.transform(display, "thirdperson_righthand"));
        assertEquals("thirdperson_righthand",
                AttachmentStaticContexts.firstPersonFallback("firstperson_righthand"));
        assertEquals("thirdperson_lefthand",
                AttachmentStaticContexts.firstPersonFallback("firstperson_lefthand"));
    }

    @Test
    void anAuthoredFirstPersonTransformWinsOverTheFallback() {
        DisplayTransform first = new DisplayTransform(new Vec3(9, 9, 9), Vec3.ZERO, new Vec3(1, 1, 1));
        DisplayTransform third = new DisplayTransform(new Vec3(1, 2, 3), Vec3.ZERO, new Vec3(0.5F, 0.5F, 0.5F));
        WeaponDisplay display = new WeaponDisplay(new ResourceId("arg_pack", "display/attachments/x"),
                new ResourceId("arg_pack", "attachments/x"),
                new ResourceId("arg_pack", "attachments/x"), null, null,
                Map.of("firstperson_righthand", first, "thirdperson_righthand", third));

        assertEquals(first, AttachmentStaticContexts.transform(display, "firstperson_righthand"));
    }

    @Test
    void aContextWithNoEntryUsesIdentity() {
        WeaponDisplay display = new WeaponDisplay(new ResourceId("arg_pack", "display/attachments/x"),
                new ResourceId("arg_pack", "attachments/x"),
                new ResourceId("arg_pack", "attachments/x"), null, null, Map.of());

        assertEquals(DisplayTransform.IDENTITY, AttachmentStaticContexts.transform(display, "ground"));
        assertEquals(DisplayTransform.IDENTITY, AttachmentStaticContexts.transform(display, "firstperson_righthand"));
    }

    @Test
    void firstPersonFallbackIsReportedWhenTheKeyIsMissing() {
        DisplayTransform third = new DisplayTransform(new Vec3(0.02F, 1.19F, -3.33F), Vec3.ZERO,
                new Vec3(0.59F, 0.59F, 0.59F));
        Map<String, DisplayTransform> transforms = Map.of("thirdperson_righthand", third);
        assertTrue(com.arg_studios.arg_weaponry.client.display.editor.DisplayEditorSource
                .usesThirdPersonFallback(transforms, "firstperson_righthand"));
        assertFalse(com.arg_studios.arg_weaponry.client.display.editor.DisplayEditorSource
                .usesThirdPersonFallback(transforms, "thirdperson_righthand"));
        Map<String, DisplayTransform> authored = Map.of("firstperson_righthand", DisplayTransform.IDENTITY,
                "thirdperson_righthand", third);
        assertFalse(com.arg_studios.arg_weaponry.client.display.editor.DisplayEditorSource
                .usesThirdPersonFallback(authored, "firstperson_righthand"));
    }
}
