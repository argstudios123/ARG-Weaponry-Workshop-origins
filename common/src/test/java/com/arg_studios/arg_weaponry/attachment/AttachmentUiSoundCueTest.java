package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.client.audio.AttachmentUiSoundCues;
import com.arg_studios.arg_weaponry.attachment.client.audio.AttachmentUiSoundCues.Action;
import com.arg_studios.arg_weaponry.attachment.client.audio.AttachmentUiSoundCues.HoverGate;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

/**
 * The attachment screen's audio contract: six declared cues, a file for each, a real Ogg stream behind each file, and a hover
 * tick that fires on entry rather than every frame.
 */
class AttachmentUiSoundCueTest {

    private static final String SOUND_ROOT = "assets/arg_weaponry/sounds/";

    @Test
    void sixDistinctCuesAreDeclared() {
        assertEquals(6, AttachmentUiSoundCues.ALL.size());
        assertEquals(6, new HashSet<>(AttachmentUiSoundCues.ALL).size(), "cue ids are unique");
        for (String cue : AttachmentUiSoundCues.ALL) {
            assertTrue(cue.startsWith("ui.attachment_"), "the cues live in the screen's own namespace: " + cue);
        }
        assertNotNull(AttachmentUiSoundCues.HOVER);
        assertEquals(AttachmentUiSoundCues.HOVER, AttachmentUiSoundCues.cueFor(Action.HOVER));
        assertEquals(AttachmentUiSoundCues.SELECT, AttachmentUiSoundCues.cueFor(Action.SELECT));
        assertEquals(AttachmentUiSoundCues.APPLY, AttachmentUiSoundCues.cueFor(Action.APPLY));
        assertEquals(AttachmentUiSoundCues.REMOVE, AttachmentUiSoundCues.cueFor(Action.REMOVE));
        assertEquals(AttachmentUiSoundCues.BACK, AttachmentUiSoundCues.cueFor(Action.BACK));
        assertEquals(AttachmentUiSoundCues.PRESET, AttachmentUiSoundCues.cueFor(Action.PRESET));
        assertNull(AttachmentUiSoundCues.cueFor(null), "no action means no sound");
    }

    @Test
    void everyCueDeclaresAnOggFileThatIsReallyOgg() throws Exception {
        for (String cue : AttachmentUiSoundCues.ALL) {
            String resource = SOUND_ROOT + AttachmentUiSoundCues.resourcePath(cue) + ".ogg";
            try (InputStream in = getClass().getClassLoader().getResourceAsStream(resource)) {
                assertNotNull(in, "missing sound file: " + resource);
                byte[] header = in.readNBytes(4);
                assertEquals(4, header.length, "a sound file is not empty: " + resource);
                assertEquals("OggS", new String(header, StandardCharsets.US_ASCII),
                        "a real Ogg stream, not a renamed WAV: " + resource);
            }
        }
    }

    @Test
    void soundsJsonDeclaresEveryCueInThisModsNamespace() throws Exception {
        JsonObject document;
        try (InputStream in = getClass().getClassLoader()
                .getResourceAsStream("assets/arg_weaponry/sounds.json")) {
            assertNotNull(in, "assets/arg_weaponry/sounds.json is missing");
            document = JsoncReader.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        }
        for (String cue : AttachmentUiSoundCues.ALL) {
            assertTrue(document.has(cue), "sounds.json does not declare '" + cue + "'");
            String path = document.getAsJsonObject(cue).getAsJsonArray("sounds")
                    .get(0).getAsJsonObject().get("name").getAsString();
            assertEquals("arg_weaponry:" + AttachmentUiSoundCues.resourcePath(cue), path,
                    "the entry points at the shipped file for '" + cue + "'");
        }
    }

    @Test
    void theHoverTickFiresOnEntryAndNotEveryFrame() {
        HoverGate gate = new HoverGate();

        assertFalse(gate.enter(""), "nothing hovered is silent");
        assertTrue(gate.enter("slot:scope"), "entering an element plays");
        assertFalse(gate.enter("slot:scope"), "staying on it is silent, frame after frame");
        assertFalse(gate.enter("slot:scope"));
        assertTrue(gate.enter("attachment:arg_pack:dmr_scope"), "moving to another element plays again");
        assertFalse(gate.enter(""), "leaving everything is silent");
        assertTrue(gate.enter("attachment:arg_pack:dmr_scope"), "coming back plays again");
    }

    @Test
    void clearingTheGateMakesTheNextEntryAudibleAgain() {
        HoverGate gate = new HoverGate();
        assertTrue(gate.enter("preset:0"));
        assertEquals("preset:0", gate.current());

        gate.clear();

        assertEquals("", gate.current());
        assertTrue(gate.enter("preset:0"), "a reopened screen starts silent and its first hover is audible");
        assertFalse(gate.enter("preset:0"));
    }

    @Test
    void theResourcePathFollowsTheCueId() {
        assertEquals("ui/attachment_hover", AttachmentUiSoundCues.resourcePath(AttachmentUiSoundCues.HOVER));
        assertEquals("ui/attachment_preset", AttachmentUiSoundCues.resourcePath("UI.Attachment_Preset "));
        assertEquals("ui/attachment_hover", AttachmentUiSoundCues.resourcePath(null), "a null cue is the safe default");
    }
}
