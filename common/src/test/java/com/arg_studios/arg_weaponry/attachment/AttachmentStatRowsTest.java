package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentStatLines;
import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentStatLines.Line;
import com.arg_studios.arg_weaponry.attachment.client.gui.layout.AttachmentStatRows;
import com.arg_studios.arg_weaponry.attachment.client.gui.layout.Rect;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinitionParser;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import org.junit.jupiter.api.Test;

import java.util.List;

/**
 * The details panel's stat rows are planned, not capped: every row the attachment declares is in the plan, and the ones
 * that do not fit are reached by scrolling instead of being dropped.
 */
class AttachmentStatRowsTest {

    private static final int ROW_HEIGHT = 18;

    @Test
    void anAttachmentWithThreeModifiersYieldsThreeRenderedRows() {
        AttachmentDefinition grip = parse("""
                {
                  "tooltip": [{
                    "show_recoil_multiplier": true,
                    "show_spread_multiplier": true,
                    "show_aim_speed": true
                  }],
                  "advanced_features": [{
                    "feature_type": "weapon_modifiers",
                    "modifiers": {
                      "recoil_multiplier": 0.9,
                      "spread_multiplier": 1.2,
                      "aim_speed_multiplier": 0.95
                    }
                  }]
                }""");

        List<Line> rows = AttachmentStatLines.of(grip, key -> key);
        AttachmentStatRows plan = AttachmentStatRows.of(new Rect(10, 20, 200, 120), ROW_HEIGHT, rows.size(), 0);

        assertEquals(3, rows.size(), "the attachment opted into three modifiers");
        assertEquals(3, plan.visibleRows(), "all three rows fit the area");
        assertEquals(3, plan.renderedRows());
        assertEquals(0, plan.firstRow());
        assertEquals(3, plan.lastRow());
        assertFalse(plan.scrollable());
        assertEquals(20, plan.yOf(0), "the rows are stacked, not drawn at the same y");
        assertEquals(38, plan.yOf(1));
        assertEquals(56, plan.yOf(2));
        assertEquals(3 * ROW_HEIGHT, plan.contentHeight(), "the content height follows the row count");
    }

    @Test
    void rowsThatDoNotFitScrollInsteadOfBeingDropped() {
        Rect viewport = new Rect(0, 0, 100, 3 * ROW_HEIGHT);
        AttachmentStatRows plan = AttachmentStatRows.of(viewport, ROW_HEIGHT, 8, 0);

        assertEquals(3, plan.visibleRows(), "the viewport holds three whole rows");
        assertEquals(8, plan.rowCount(), "the plan still knows every row");
        assertTrue(plan.scrollable());
        assertEquals(5, plan.maxScroll());

        AttachmentStatRows end = AttachmentStatRows.of(viewport, ROW_HEIGHT, 8, 99);
        assertEquals(5, end.firstRow(), "a scroll past the end is clamped to the last page");
        assertEquals(8, end.lastRow());
        assertEquals(viewport.bottom(), end.rowArea().bottom(), "the rendered rows never leave the area");

        assertEquals(0, AttachmentStatRows.of(viewport, ROW_HEIGHT, 8, -3).firstRow(),
                "a negative scroll stays on the first page");
    }

    private static AttachmentDefinition parse(String extra) {
        String json = "{\"attachment_name\": \"rows\", \"attachment_id\": \"arg_pack:rows\","
                + " \"attachment_category\": \"grips\", " + extra.substring(1);
        try {
            return new AttachmentDefinitionParser("arg_pack", "attachments/test/rows.json",
                    new ResourceId("arg_pack", "attachments/test/rows"), new ValidationReport())
                    .parse(JsoncReader.parse(json).getAsJsonObject());
        } catch (JsoncReader.JsoncException e) {
            throw new AssertionError("the test document is not valid JSON: " + e.getMessage(), e);
        }
    }
}
