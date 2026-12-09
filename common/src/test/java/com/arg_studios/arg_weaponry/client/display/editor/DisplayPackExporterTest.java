package com.arg_studios.arg_weaponry.client.display.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

class DisplayPackExporterTest {

    @Test
    void packExportReplacesOnlyDisplayViews() {
        JsonObject existing = JsonParser.parseString("""
                {
                  "model": "arg_pack:attachments/scopes/sassy_dmr_scope",
                  "texture": "arg_pack:attachments/scopes/sassy_dmr_scope",
                  "slot": "arg_pack:gui/attachments/slots/sassy_dmr_scope",
                  "display_views": { "gui": { "scale": [0.3, 0.3, 0.3] } }
                }
                """).getAsJsonObject();
        JsonObject views = JsonParser.parseString("""
                { "thirdperson_righthand": { "translation": [0, 1, 0] } }
                """).getAsJsonObject();
        JsonObject merged = DisplayPackExporter.withDisplayViews(existing, views);
        assertEquals("arg_pack:attachments/scopes/sassy_dmr_scope", merged.get("model").getAsString());
        assertEquals("arg_pack:attachments/scopes/sassy_dmr_scope", merged.get("texture").getAsString());
        assertEquals("arg_pack:gui/attachments/slots/sassy_dmr_scope", merged.get("slot").getAsString());
        assertTrue(merged.getAsJsonObject("display_views").has("thirdperson_righthand"));
        assertTrue(!merged.getAsJsonObject("display_views").has("gui"));
        assertEquals("model", merged.keySet().iterator().next());
        assertTrue(merged.keySet().toArray()[merged.size() - 1].equals("display_views"));
    }
}
