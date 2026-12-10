package com.arg_studios.arg_weaponry.attachment.persistence;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

/**
 * The data component that stores a weapon's attachments.
 *
 * <p>It exists next to {@code WeaponState} rather than inside it, and for the same reasons:
 * {@code persistent} makes the value part of the item's save data, {@code networkSynchronized} makes vanilla send it
 * together with the stack, and neither requires a custom packet or an item subclass. Keeping it separate means the
 * weapon state schema, its codecs and its validation are untouched by this milestone.</p>
 *
 * <p>Registration follows {@code WeaponComponents}: common code performs the registry write and each loader calls
 * {@code ArgWeaponry.registerComponents()} from its own safe registration point, before any item is constructed with
 * this component bound as a default.</p>
 */
public final class AttachmentComponents {

    /** The registry id of the attachment state component. */
    public static final Identifier ATTACHMENT_STATE_ID =
            Identifier.fromNamespaceAndPath(Constants.MOD_ID, "attachment_state");

    private static final ResourceKey<DataComponentType<?>> ATTACHMENT_STATE_KEY =
            ResourceKey.create(Registries.DATA_COMPONENT_TYPE, ATTACHMENT_STATE_ID);

    /**
     * Persistent, network-synchronized per-stack attachment state.
     *
     * <p>No item declares a default for it, so a stack that never had an attachment installed carries no value at all
     * and costs nothing; {@link AttachmentStorage} treats that as an empty tree.</p>
     */
    public static final DataComponentType<AttachmentState> ATTACHMENT_STATE =
            DataComponentType.<AttachmentState>builder()
                    .persistent(AttachmentStateCodecs.CODEC)
                    .networkSynchronized(AttachmentStateCodecs.STREAM_CODEC)
                    .build();

    /** The registry id of the attachment preset component. */
    public static final Identifier ATTACHMENT_PRESETS_ID =
            Identifier.fromNamespaceAndPath(Constants.MOD_ID, "attachment_presets");

    private static final ResourceKey<DataComponentType<?>> ATTACHMENT_PRESETS_KEY =
            ResourceKey.create(Registries.DATA_COMPONENT_TYPE, ATTACHMENT_PRESETS_ID);

    /**
     * Persistent, network-synchronized per-stack preset list.
     *
     * <p>Presets live on the stack rather than in player data for three reasons: a weapon's presets belong to that weapon,
     * vanilla already serializes the component and synchronizes it to its owner, and the server stays the only writer - the
     * client sends a preset name and never a configuration.</p>
     */
    public static final DataComponentType<com.arg_studios.arg_weaponry.attachment.preset.AttachmentPresets>
            ATTACHMENT_PRESETS = DataComponentType
                    .<com.arg_studios.arg_weaponry.attachment.preset.AttachmentPresets>builder()
                    .persistent(com.arg_studios.arg_weaponry.attachment.preset.AttachmentPresetCodecs.CODEC)
                    .networkSynchronized(com.arg_studios.arg_weaponry.attachment.preset.AttachmentPresetCodecs.STREAM_CODEC)
                    .build();

    /** The registry id of the one-bit "defaults decided" marker. */
    public static final Identifier ATTACHMENT_SEEDED_ID =
            Identifier.fromNamespaceAndPath(Constants.MOD_ID, "attachment_seeded");

    private static final ResourceKey<DataComponentType<?>> ATTACHMENT_SEEDED_KEY =
            ResourceKey.create(Registries.DATA_COMPONENT_TYPE, ATTACHMENT_SEEDED_ID);

    /**
     * Persistent marker: the server has decided this stack's starting attachment configuration.
     *
     * <p>It exists so {@code default_attachments} is applied exactly once. Without it a player who strips a weapon would get
     * the defaults back on the next tick. It is not network-synchronized because no client decision reads it.</p>
     */
    public static final DataComponentType<Boolean> ATTACHMENT_SEEDED =
            DataComponentType.<Boolean>builder()
                    .persistent(com.mojang.serialization.Codec.BOOL)
                    .build();

    /** The registry id of the stored attachment items component. */
    public static final Identifier ATTACHMENT_ITEMS_ID =
            Identifier.fromNamespaceAndPath(Constants.MOD_ID, "attachment_items");

    private static final ResourceKey<DataComponentType<?>> ATTACHMENT_ITEMS_KEY =
            ResourceKey.create(Registries.DATA_COMPONENT_TYPE, ATTACHMENT_ITEMS_ID);

    /**
     * Persistent, network-synchronized map of slot path to the real attachment item installed there.
     *
     * <p>This is what makes install/remove move items instead of just ids: the consumed stack (count 1, with every
     * data component it had) lives here until it is returned. An empty store removes the component.</p>
     */
    public static final DataComponentType<AttachmentItemStore> ATTACHMENT_ITEMS =
            DataComponentType.<AttachmentItemStore>builder()
                    .persistent(AttachmentItemStoreCodecs.CODEC)
                    .networkSynchronized(AttachmentItemStoreCodecs.STREAM_CODEC)
                    .build();

    private static boolean registered;

    private AttachmentComponents() {
    }

    /**
     * Registers {@link #ATTACHMENT_STATE}. Safe to call more than once; only the first call registers.
     *
     * @param report the report to collect diagnostics in
     */
    public static void register(ValidationReport report) {
        if (registered) {
            return;
        }
        registered = true;

        if (BuiltInRegistries.DATA_COMPONENT_TYPE.containsKey(ATTACHMENT_STATE_ID)) {
            report.error(ValidationReport.frameworkScope(), ATTACHMENT_STATE_ID.toString(),
                    "The data component id '" + ATTACHMENT_STATE_ID + "' is already registered; the attachment state"
                            + " component was skipped and nothing was overwritten");
            return;
        }

        try {
            Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, ATTACHMENT_STATE_KEY, ATTACHMENT_STATE);
        } catch (RuntimeException e) {
            report.error(ValidationReport.frameworkScope(), ATTACHMENT_STATE_ID.toString(),
                    "Failed to register the attachment state data component '" + ATTACHMENT_STATE_ID + "': "
                            + e.getMessage());
            return;
        }

        if (BuiltInRegistries.DATA_COMPONENT_TYPE.containsKey(ATTACHMENT_PRESETS_ID)) {
            report.error(ValidationReport.frameworkScope(), ATTACHMENT_PRESETS_ID.toString(),
                    "The data component id '" + ATTACHMENT_PRESETS_ID + "' is already registered; the attachment preset"
                            + " component was skipped and nothing was overwritten");
        } else {
            try {
                Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, ATTACHMENT_PRESETS_KEY, ATTACHMENT_PRESETS);
            } catch (RuntimeException e) {
                report.error(ValidationReport.frameworkScope(), ATTACHMENT_PRESETS_ID.toString(),
                        "Failed to register the attachment preset data component '" + ATTACHMENT_PRESETS_ID + "': "
                                + e.getMessage());
            }
        }

        if (BuiltInRegistries.DATA_COMPONENT_TYPE.containsKey(ATTACHMENT_SEEDED_ID)) {
            report.error(ValidationReport.frameworkScope(), ATTACHMENT_SEEDED_ID.toString(),
                    "The data component id '" + ATTACHMENT_SEEDED_ID + "' is already registered; the attachment seeding"
                            + " marker was skipped and nothing was overwritten");
        } else {
            try {
                Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, ATTACHMENT_SEEDED_KEY, ATTACHMENT_SEEDED);
            } catch (RuntimeException e) {
                report.error(ValidationReport.frameworkScope(), ATTACHMENT_SEEDED_ID.toString(),
                        "Failed to register the attachment seeding marker '" + ATTACHMENT_SEEDED_ID + "': "
                                + e.getMessage());
            }
        }

        if (BuiltInRegistries.DATA_COMPONENT_TYPE.containsKey(ATTACHMENT_ITEMS_ID)) {
            report.error(ValidationReport.frameworkScope(), ATTACHMENT_ITEMS_ID.toString(),
                    "The data component id '" + ATTACHMENT_ITEMS_ID + "' is already registered; the stored attachment"
                            + " items component was skipped and nothing was overwritten");
        } else {
            try {
                Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, ATTACHMENT_ITEMS_KEY, ATTACHMENT_ITEMS);
            } catch (RuntimeException e) {
                report.error(ValidationReport.frameworkScope(), ATTACHMENT_ITEMS_ID.toString(),
                        "Failed to register the stored attachment items component '" + ATTACHMENT_ITEMS_ID + "': "
                                + e.getMessage());
            }
        }

        Constants.LOG.info("[ARG] Registered the attachment state data component '{}'", ATTACHMENT_STATE_ID);
    }
}
