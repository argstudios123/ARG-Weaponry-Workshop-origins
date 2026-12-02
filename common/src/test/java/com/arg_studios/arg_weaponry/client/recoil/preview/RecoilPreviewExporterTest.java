package com.arg_studios.arg_weaponry.client.recoil.preview;

import com.arg_studios.arg_weaponry.client.recoil.RecoilProfile;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The export document and its file handling, verified without a game. */
class RecoilPreviewExporterTest {

    private static final double EPSILON = 1.0E-9;

    private static RecoilProfile.Sustained config() {
        return RecoilProfile.Sustained.of(new WeaponDefinition.SustainedRecoil(
                0.08, 0.02, 0.0, 0.03, 0.15, 0.6));
    }

    @Test
    void theDocumentContainsOnlyTheSixSchemaPropertiesInTheDocumentedBlock() throws Exception {
        JsonObject root = JsoncReader.parse(RecoilPreviewExporter.json(config())).getAsJsonObject();

        assertEquals(1, root.size());
        JsonObject block = root.getAsJsonObject("sustained_firing_recoil");
        assertEquals(6, block.size());
        assertEquals(0.6, block.get("sustained_recoil_global_strength").getAsDouble(), EPSILON);
        assertEquals(0.08, block.get("positionZCap").getAsDouble(), EPSILON);
        assertEquals(0.02, block.get("positionZIncrement").getAsDouble(), EPSILON);
        assertEquals(0.0, block.get("pitchIncrement").getAsDouble(), EPSILON);
        assertEquals(0.03, block.get("positionYIncrement").getAsDouble(), EPSILON);
        assertEquals(0.15, block.get("aiming_modifier").getAsDouble(), EPSILON);
    }

    @Test
    void theFileNameUsesTheWeaponIdentifierOnly() {
        assertEquals("ak47.json", RecoilPreviewExporter.fileNameFor("arg_pack:weapons/assault_rifles/ak47"));
        assertEquals("m1911.json", RecoilPreviewExporter.fileNameFor("arg_pack:m1911"));
        assertEquals("m249.json", RecoilPreviewExporter.fileNameFor("m249"));
        assertEquals("weapon.json", RecoilPreviewExporter.fileNameFor(null));
    }

    @Test
    void exportCreatesTheDirectoryAndWritesAParseableDocument(@TempDir Path gameDirectory) throws Exception {
        RecoilPreviewExporter.Result result = RecoilPreviewExporter.export(gameDirectory, "arg_pack:ak47", config());

        assertTrue(result.success(), result.message());
        Path file = gameDirectory.resolve(RecoilPreviewExporter.DIRECTORY).resolve("ak47.json");
        assertEquals(file, result.file());
        JsonObject root = JsoncReader.parse(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
        assertEquals(0.08, root.getAsJsonObject("sustained_firing_recoil")
                .get("positionZCap").getAsDouble(), EPSILON);
    }

    @Test
    void aSecondExportOverwritesOnlyItsOwnFileAndNoOriginalDefinition(@TempDir Path gameDirectory) throws Exception {
        Path directory = gameDirectory.resolve(RecoilPreviewExporter.DIRECTORY);
        Files.createDirectories(directory);
        Path original = directory.resolve("original.json");
        Files.writeString(original, "{\"untouched\":true}", StandardCharsets.UTF_8);

        RecoilPreviewExporter.export(gameDirectory, "arg_pack:ak47", config());
        RecoilProfile.Sustained changed = RecoilPreviewProperty.POSITION_Z_CAP.write(config(), 0.04);
        RecoilPreviewExporter.Result second = RecoilPreviewExporter.export(gameDirectory, "arg_pack:ak47", changed);

        assertTrue(second.success(), second.message());
        assertTrue(second.overwritten());
        assertEquals("{\"untouched\":true}", Files.readString(original, StandardCharsets.UTF_8));
        JsonObject root = JsoncReader.parse(Files.readString(second.file(), StandardCharsets.UTF_8))
                .getAsJsonObject();
        assertEquals(0.04, root.getAsJsonObject("sustained_firing_recoil")
                .get("positionZCap").getAsDouble(), EPSILON);
    }
}
