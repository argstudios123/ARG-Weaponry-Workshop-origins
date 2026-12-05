package com.arg_studios.arg_weaponry.attachment.networking;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.attachment.authority.AttachmentAuthority;
import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentHost;
import com.arg_studios.arg_weaponry.attachment.connector.AttachmentConnectors;
import com.arg_studios.arg_weaponry.attachment.connector.HostModelResolution;
import com.arg_studios.arg_weaponry.attachment.preset.AttachmentPreset;
import com.arg_studios.arg_weaponry.attachment.preset.AttachmentPresetStorage;
import com.arg_studios.arg_weaponry.attachment.preset.AttachmentPresetValidator;
import com.arg_studios.arg_weaponry.attachment.preset.AttachmentPresets;
import com.arg_studios.arg_weaponry.attachment.weapon.WeaponAttachmentCompatibility;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentVerdict;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentLimits;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;
import com.arg_studios.arg_weaponry.attachment.persistence.AttachmentStorage;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRepository;
import com.arg_studios.arg_weaponry.item.WeaponItem;
import com.arg_studios.arg_weaponry.platform.Services;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * The authoritative attachment action.
 *
 * <h2>Server truth</h2>
 * <p>It resolves everything from its own side: the player's main-hand stack, the weapon definition behind it, the
 * weapon's connectors, the requested definition from its own registry, the host of the requested slot path and its
 * connectors. The client supplies an intent (action, slot path, attachment id) and nothing else, and every refusal is
 * re-derived here even if the screen already greyed the entry out.</p>
 *
 * <p>The approved tree is written to the stack's data component, which is {@code persistent} and
 * {@code networkSynchronized}: the change survives a save, and the client's copy of the stack - and therefore the
 * customization screen - is updated by vanilla. No state is trusted from, or pushed to, a client-side store.</p>
 */
public final class AttachmentService {

    private AttachmentService() {
    }

    /**
     * Handles one install request.
     *
     * @param player       the requesting player, resolved by the server
     * @param slotPath     the slot path to install on
     * @param attachmentId the attachment to install
     * @return the decision
     */
    public static AttachmentVerdict install(ServerPlayer player, String slotPath, String attachmentId) {
        ItemStack stack = mainHandWeapon(player);
        if (stack == null) {
            return AttachmentVerdict.NOT_A_WEAPON;
        }
        WeaponItem item = (WeaponItem) stack.getItem();
        AttachmentDefinition candidate = AttachmentRepository.registry().find(attachmentId).orElse(null);
        if (candidate == null) {
            return AttachmentVerdict.UNKNOWN_ATTACHMENT;
        }
        AttachmentTree tree = AttachmentStorage.tree(stack);
        AttachmentHost host = AttachmentHosts.resolve(AttachmentRepository.registry(), tree,
                AttachmentHosts.hostPathOf(slotPath), item.pack(), item.definition());
        AttachmentAuthority.Result result = AttachmentAuthority.install(tree, candidate, host.policy(), host.slots(),
                AttachmentConnectors.slots(AttachmentRepository.registry(), candidate), slotPath,
                AttachmentLimits.current());
        if (result.accepted()) {
            AttachmentStorage.setTree(stack, result.tree());
            Constants.LOG.debug("[ARG] {} installed '{}' at '{}'", player.getName().getString(),
                    candidate.idString(), slotPath);
        }
        return result.verdict();
    }

    /**
     * Handles one removal request.
     *
     * <p>The server validates the intent against its own copy of the stack before writing anything: the slot path must be
     * a usable chain of slot names, something must actually be installed there, and the installed id must still be a
     * usable attachment identifier. The last check is deliberately not "does the definition still load": an install whose
     * pack was removed has to stay removable, otherwise a player could never clear it.</p>
     *
     * <p>{@link AttachmentAuthority#remove} removes that installation <em>and</em> everything nested on it and nothing
     * else, so removing an optic can never take a muzzle or a stock with it. The resulting tree replaces the stack's
     * data component, which is persistent and network-synchronized, so the change survives switching weapons, inventory
     * moves and a save/reload, and the client's own copy - and therefore its rendering and its screen - is updated by
     * vanilla.</p>
     *
     * @param player   the requesting player, resolved by the server
     * @param slotPath the slot path to clear, including everything installed on it
     * @return the decision
     */
    public static AttachmentVerdict remove(ServerPlayer player, String slotPath) {
        ItemStack stack = mainHandWeapon(player);
        if (stack == null) {
            return AttachmentVerdict.NOT_A_WEAPON;
        }
        List<String> segments;
        try {
            segments = AttachmentInstall.parsePath(slotPath);
        } catch (IllegalArgumentException e) {
            // A path that is not a chain of slot names cannot address an installation.
            return AttachmentVerdict.NOT_INSTALLED;
        }
        if (segments.isEmpty()) {
            return AttachmentVerdict.NOT_INSTALLED;
        }
        String path = String.join(AttachmentInstall.SEPARATOR, segments);
        AttachmentTree tree = AttachmentStorage.tree(stack);
        AttachmentInstall installed = tree.installAt(path);
        if (installed == null) {
            // Nothing is installed there: the client's view was stale or the removal is a replay.
            return AttachmentVerdict.NOT_INSTALLED;
        }
        int before = tree.size();
        AttachmentAuthority.Result result = AttachmentAuthority.remove(tree, path);
        if (result.accepted()) {
            AttachmentStorage.setTree(stack, result.tree());
            boolean known = AttachmentRepository.registry().find(installed.attachmentId()).isPresent();
            Constants.LOG.debug("[ARG] {} removed '{}' from '{}' ({} installation(s) cleared, {} left; its definition"
                            + " {})", player.getName().getString(), installed.attachmentId(), path,
                    before - result.tree().size(), result.tree().size(),
                    known ? "still loads" : "no longer loads, so the stale install is cleared");
        }
        return result.verdict();
    }

    /**
     * @param player the player, may be {@code null}
     * @return the main-hand weapon stack, or {@code null} when the main hand holds no ARG weapon
     */
    private static ItemStack mainHandWeapon(ServerPlayer player) {
        if (player == null || !player.isAlive() || player.isSpectator()) {
            return null;
        }
        ItemStack stack = player.getMainHandItem();
        if (!(stack.getItem() instanceof WeaponItem)) {
            return null;
        }
        return stack;
    }

    /**
     * Handles one preset request.
     *
     * <p>Server truth, like {@link #install}: the client names a preset, the server reads the stored preset from its own copy
     * of the stack, replays every entry through the authority against its own registry and only then writes the resulting
     * tree. A preset whose attachments no longer exist, whose connectors are gone or whose nesting no longer fits is
     * refused whole, so a weapon can never end up half-configured.</p>
     *
     * @param player the requesting player, resolved by the server
     * @param action the preset action
     * @param name   the preset name the client asked for
     * @return the decision
     */
    public static AttachmentVerdict preset(ServerPlayer player, AttachmentRequestPayload.Action action, String name) {
        ItemStack stack = mainHandWeapon(player);
        if (stack == null) {
            return AttachmentVerdict.NOT_A_WEAPON;
        }
        if (!AttachmentPreset.isUsableName(name)) {
            return AttachmentVerdict.PRESET_NAME_INVALID;
        }
        return switch (action) {
            case SAVE_PRESET -> savePreset(player, stack, name);
            case LOAD_PRESET -> loadPreset(player, stack, name);
            case DELETE_PRESET -> AttachmentPresetStorage.delete(stack, name)
                    ? AttachmentVerdict.ACCEPTED : AttachmentVerdict.PRESET_UNKNOWN;
            default -> AttachmentVerdict.PRESET_UNKNOWN;
        };
    }

    private static AttachmentVerdict savePreset(ServerPlayer player, ItemStack stack, String name) {
        if (AttachmentStorage.tree(stack).isEmpty()) {
            // Nothing attached: a preset that restores nothing is a footgun, not a feature.
            return AttachmentVerdict.PRESET_EMPTY;
        }
        AttachmentPresets current = AttachmentPresetStorage.presets(stack);
        boolean replacing = current.find(name) != null;
        if (!replacing && !current.hasRoom()) {
            return AttachmentVerdict.PRESET_LIMIT_REACHED;
        }
        if (!AttachmentPresetStorage.save(stack, name)) {
            return AttachmentVerdict.PRESET_NAME_INVALID;
        }
        Constants.LOG.debug("[ARG] {} saved the preset '{}' with {} attachment(s)", player.getName().getString(), name,
                AttachmentStorage.tree(stack).size());
        return AttachmentVerdict.ACCEPTED;
    }

    private static AttachmentVerdict loadPreset(ServerPlayer player, ItemStack stack, String name) {
        AttachmentPreset preset = AttachmentPresetStorage.find(stack, name);
        if (preset == null) {
            return AttachmentVerdict.PRESET_UNKNOWN;
        }
        WeaponItem item = (WeaponItem) stack.getItem();
        AttachmentHosts.clear();
        HostModelResolution resolution = AttachmentHosts.resolveHostModel(
                com.arg_studios.arg_weaponry.attachment.connector.HostSource.of(item.pack(), item.definition()),
                new ValidationReport());
        if (resolution.status() != HostModelResolution.Status.RESOLVED) {
            return AttachmentVerdict.CONNECTOR_NOT_FOUND;
        }
        AttachmentPresetValidator.Application application = AttachmentPresetValidator.apply(
                AttachmentRepository.registry(), preset, WeaponAttachmentCompatibility.of(item.definition()).policy(),
                resolution.slots(), AttachmentLimits.current());
        if (!application.accepted()) {
            Constants.LOG.debug("[ARG] The preset '{}' of {} was refused: {} at '{}' ({})", name,
                    player.getName().getString(), application.verdict(), application.failedAt(),
                    application.failedAttachment());
            return application.verdict();
        }
        AttachmentStorage.setTree(stack, application.tree());
        Constants.LOG.debug("[ARG] {} loaded the preset '{}' with {} attachment(s)", player.getName().getString(), name,
                application.tree().size());
        return AttachmentVerdict.ACCEPTED;
    }

    /**
     * Sends the verdict to the client when its connection accepts the payload.
     *
     * @param player   the player, may be {@code null}
     * @param action   the request's action
     * @param slotPath the request's slot path
     * @param id       the request's attachment id
     * @param verdict  the decision
     * @param sequence the request's sequence
     */
    public static void reply(ServerPlayer player, AttachmentRequestPayload.Action action, String slotPath, String id,
                             AttachmentVerdict verdict, int sequence) {
        if (player == null || verdict == null) {
            return;
        }
        if (!Services.NETWORK.canSendToPlayer(player, AttachmentResultPayload.TYPE)) {
            return;
        }
        Services.NETWORK.sendToPlayer(player,
                new AttachmentResultPayload(action, slotPath, id, verdict, sequence));
    }
}
