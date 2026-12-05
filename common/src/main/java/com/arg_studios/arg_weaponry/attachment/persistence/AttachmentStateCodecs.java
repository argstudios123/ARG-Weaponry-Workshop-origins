package com.arg_studios.arg_weaponry.attachment.persistence;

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
 * The persistent and network codecs of {@link AttachmentState}.
 *
 * <p>They live next to the state so the record itself stays Minecraft free and can be built and compared in a headless
 * test, exactly like {@code BoneTransformPolicy} versus {@code AnimatedBoneTransform}.</p>
 *
 * <h2>What is validated on read</h2>
 * <p>A stored attachment id that is not a usable {@code namespace:path}, or a slot path that is not a valid chain of
 * slot names, is a {@link DataResult} error rather than a silently dropped entry: a save that contains one must fail
 * loudly instead of quietly losing a player's attachment. A schema version this build does not know is rejected the same
 * way.</p>
 */
public final class AttachmentStateCodecs {

    /** One installation: the attachment id and its slot path. */
    private static final Codec<String> SLOT_PATH_CODEC =
            Codec.STRING.comapFlatMap(AttachmentStateCodecs::parsePath, path -> path);

    private static final Codec<AttachmentInstall> INSTALL_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.comapFlatMap(AttachmentStateCodecs::parseId, ResourceId::asString)
                    .fieldOf("attachment").forGetter(install -> install.attachmentId()),
            SLOT_PATH_CODEC.fieldOf("slot").forGetter(AttachmentInstall::path)
    ).apply(instance, AttachmentInstall::of));

    /**
     * The persistent codec used by the data component.
     *
     * <p>{@code schema} is optional and defaults to {@link AttachmentState#MINIMUM_SCHEMA}, and the installations are
     * omitted when there are none, so an ordinary unmodified weapon costs nothing in the save file.</p>
     */
    public static final Codec<AttachmentState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.validate(AttachmentStateCodecs::validateSchema)
                    .optionalFieldOf("schema", AttachmentState.MINIMUM_SCHEMA)
                    .forGetter(AttachmentState::schema),
            INSTALL_CODEC.listOf().optionalFieldOf("installed", List.of())
                    .forGetter(AttachmentState::installs)
    ).apply(instance, AttachmentState::new));

    /**
     * The network codec used by the component's synchronization.
     *
     * <p>A var-int count, then one attachment id and one slot path per installation. The schema is reconstructed from
     * {@link AttachmentState#CURRENT_SCHEMA}: a network stream is only exchanged between two sides of the same mod
     * version, so it is not a save format.</p>
     */
    public static final StreamCodec<RegistryFriendlyByteBuf, AttachmentState> STREAM_CODEC = StreamCodec.of(
            (buffer, state) -> {
                ByteBufCodecs.VAR_INT.encode(buffer, state.installs().size());
                for (AttachmentInstall install : state.installs()) {
                    buffer.writeUtf(install.attachmentId().asString(), AttachmentState.MAX_ID_LENGTH);
                    buffer.writeUtf(install.path(), AttachmentState.MAX_PATH_LENGTH);
                }
            },
            buffer -> {
                int count = ByteBufCodecs.VAR_INT.decode(buffer);
                List<AttachmentInstall> installs = new ArrayList<>(Math.max(0, Math.min(count, 1024)));
                for (int index = 0; index < count; index++) {
                    ResourceId.Result id = ResourceId.tryParse(buffer.readUtf(AttachmentState.MAX_ID_LENGTH));
                    if (!id.isValid()) {
                        throw new IllegalArgumentException("Invalid attachment id in an attachment state stream: "
                                + id.error());
                    }
                    String path = buffer.readUtf(AttachmentState.MAX_PATH_LENGTH);
                    installs.add(AttachmentInstall.of(id.id(), path));
                }
                return new AttachmentState(AttachmentState.CURRENT_SCHEMA, installs);
            });

    private AttachmentStateCodecs() {
    }

    private static DataResult<ResourceId> parseId(String raw) {
        ResourceId.Result parsed = ResourceId.tryParse(raw);
        return parsed.isValid() ? DataResult.success(parsed.id())
                : DataResult.error(() -> "Invalid attachment id '" + raw + "': " + parsed.error());
    }

    private static DataResult<String> parsePath(String raw) {
        try {
            List<String> segments = AttachmentInstall.parsePath(raw);
            if (segments.isEmpty()) {
                return DataResult.error(() -> "An installed attachment needs a slot path but the value is empty");
            }
            return DataResult.success(String.join(AttachmentInstall.SEPARATOR, segments));
        } catch (IllegalArgumentException e) {
            return DataResult.error(e::getMessage);
        }
    }

    private static DataResult<Integer> validateSchema(int schema) {
        if (schema < AttachmentState.MINIMUM_SCHEMA || schema > AttachmentState.CURRENT_SCHEMA) {
            return DataResult.error(() -> "Unsupported attachment state schema " + schema + "; this build reads "
                    + AttachmentState.MINIMUM_SCHEMA + " to " + AttachmentState.CURRENT_SCHEMA);
        }
        return DataResult.success(schema);
    }
}
