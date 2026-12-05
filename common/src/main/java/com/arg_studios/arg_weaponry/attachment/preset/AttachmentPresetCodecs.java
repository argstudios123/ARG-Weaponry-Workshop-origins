package com.arg_studios.arg_weaponry.attachment.preset;

import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.ArrayList;
import java.util.List;

/**
 * The persistent and network codecs of {@link AttachmentPresets}.
 *
 * <p>Same shape and same rules as {@code AttachmentStateCodecs}: the record stays Minecraft free, the codecs live beside it,
 * and a stored entry that is not a usable attachment id or slot path is a {@link DataResult} error instead of a silently
 * dropped preset entry - losing part of a saved configuration quietly would be worse than refusing it loudly.</p>
 *
 * <h2>Save format</h2>
 * <pre>
 * "arg_weaponry:attachment_presets": {
 *   "schema": 1,                       // omitted when it equals the oldest schema
 *   "presets": [
 *     { "name": "CQB",
 *       "installed": [ { "attachment": "arg_pack:dmr_scope", "slot": "scope" },
 *                      { "attachment": "arg_pack:mini_red_dot", "slot": "scope/accessory" } ] }
 *   ]
 * }
 * </pre>
 */
public final class AttachmentPresetCodecs {

    private static final Codec<String> SLOT_PATH_CODEC =
            Codec.STRING.comapFlatMap(AttachmentPresetCodecs::parsePath, path -> path);

    private static final Codec<AttachmentInstall> INSTALL_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.comapFlatMap(AttachmentPresetCodecs::parseId, ResourceId::asString)
                    .fieldOf("attachment").forGetter(install -> install.attachmentId()),
            SLOT_PATH_CODEC.fieldOf("slot").forGetter(AttachmentInstall::path)
    ).apply(instance, AttachmentInstall::of));

    private static final Codec<AttachmentPreset> PRESET_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.comapFlatMap(AttachmentPresetCodecs::parseName, name -> name)
                    .fieldOf("name").forGetter(AttachmentPreset::name),
            INSTALL_CODEC.listOf().optionalFieldOf("installed", List.of())
                    .forGetter(AttachmentPreset::installs)
    ).apply(instance, AttachmentPreset::new));

    /** The persistent codec used by the data component. */
    public static final Codec<AttachmentPresets> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.validate(AttachmentPresetCodecs::validateSchema)
                    .optionalFieldOf("schema", AttachmentPresets.MINIMUM_SCHEMA)
                    .forGetter(ignored -> AttachmentPresets.CURRENT_SCHEMA),
            PRESET_CODEC.listOf().optionalFieldOf("presets", List.of())
                    .forGetter(AttachmentPresets::presets)
    ).apply(instance, (schema, presets) -> new AttachmentPresets(presets)));

    private AttachmentPresetCodecs() {
    }

    /**
     * The network codec used by the component's synchronization.
     *
     * <p>A var-int count, then per preset a name and its installations. A stream is only exchanged between two sides of the
     * same mod version, so the schema is not written - the same reasoning {@code AttachmentStateCodecs} uses.</p>
     */
    public static final StreamCodec<RegistryFriendlyByteBuf, AttachmentPresets> STREAM_CODEC = StreamCodec.of(
            (buffer, presets) -> {
                ByteBufCodecs.VAR_INT.encode(buffer, presets.size());
                for (AttachmentPreset preset : presets.presets()) {
                    buffer.writeUtf(preset.name(), AttachmentPreset.MAX_NAME_LENGTH);
                    ByteBufCodecs.VAR_INT.encode(buffer, preset.size());
                    for (AttachmentInstall install : preset.installs()) {
                        buffer.writeUtf(install.attachmentId().asString(), AttachmentPresets.MAX_ID_LENGTH);
                        buffer.writeUtf(install.path(), AttachmentPresets.MAX_PATH_LENGTH);
                    }
                }
            },
            buffer -> {
                int count = ByteBufCodecs.VAR_INT.decode(buffer);
                int limit = Math.max(0, Math.min(count, AttachmentPresets.MAX_PRESETS));
                List<AttachmentPreset> presets = new ArrayList<>(limit);
                for (int index = 0; index < limit; index++) {
                    String name = buffer.readUtf(AttachmentPreset.MAX_NAME_LENGTH);
                    int entries = ByteBufCodecs.VAR_INT.decode(buffer);
                    int installLimit = Math.max(0, Math.min(entries, AttachmentPresets.MAX_PRESET_INSTALLS));
                    List<AttachmentInstall> installs = new ArrayList<>(installLimit);
                    for (int entry = 0; entry < installLimit; entry++) {
                        ResourceId.Result id = ResourceId.tryParse(buffer.readUtf(AttachmentPresets.MAX_ID_LENGTH));
                        if (!id.isValid()) {
                            throw new IllegalArgumentException("Invalid attachment id in a preset stream: "
                                    + id.error());
                        }
                        installs.add(AttachmentInstall.of(id.id(), buffer.readUtf(AttachmentPresets.MAX_PATH_LENGTH)));
                    }
                    presets.add(new AttachmentPreset(name, installs));
                }
                return new AttachmentPresets(presets);
            });

    private static DataResult<ResourceId> parseId(String raw) {
        ResourceId.Result parsed = ResourceId.tryParse(raw);
        return parsed.isValid() ? DataResult.success(parsed.id())
                : DataResult.error(() -> "Invalid attachment id '" + raw + "': " + parsed.error());
    }

    private static DataResult<String> parsePath(String raw) {
        try {
            List<String> segments = AttachmentInstall.parsePath(raw);
            if (segments.isEmpty()) {
                return DataResult.error(() -> "A preset entry needs a slot path but the value is empty");
            }
            return DataResult.success(String.join(AttachmentInstall.SEPARATOR, segments));
        } catch (IllegalArgumentException e) {
            return DataResult.error(e::getMessage);
        }
    }

    private static DataResult<String> parseName(String raw) {
        String normalised = AttachmentPreset.normaliseName(raw);
        return AttachmentPreset.isUsableName(normalised) ? DataResult.success(normalised)
                : DataResult.error(() -> "A preset name must be 1 to " + AttachmentPreset.MAX_NAME_LENGTH
                        + " printable characters");
    }

    private static DataResult<Integer> validateSchema(int schema) {
        if (schema < AttachmentPresets.MINIMUM_SCHEMA || schema > AttachmentPresets.CURRENT_SCHEMA) {
            return DataResult.error(() -> "Unsupported attachment preset schema " + schema + "; this build reads "
                    + AttachmentPresets.MINIMUM_SCHEMA + " to " + AttachmentPresets.CURRENT_SCHEMA);
        }
        return DataResult.success(schema);
    }
}
