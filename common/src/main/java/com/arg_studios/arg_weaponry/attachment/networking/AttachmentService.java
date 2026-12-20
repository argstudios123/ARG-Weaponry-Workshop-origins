package com.arg_studios.arg_weaponry.attachment.networking;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.features.magazine_override.MagazineAmmoReturn;
import com.arg_studios.arg_weaponry.attachment.authority.AttachmentAuthority;
import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentHost;
import com.arg_studios.arg_weaponry.attachment.connector.AttachmentConnectors;
import com.arg_studios.arg_weaponry.attachment.connector.HostModelResolution;
import com.arg_studios.arg_weaponry.attachment.inventory.AttachmentItemMath;
import com.arg_studios.arg_weaponry.attachment.inventory.AttachmentItemTransfer;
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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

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

    /**
     * Last processed request sequence per player, so a duplicated packet (retry, lag) cannot consume or return an
     * item twice. The cached verdict is replayed; nothing is mutated.
     */
    private static final ConcurrentHashMap<UUID, SequenceGate> SEQUENCES = new ConcurrentHashMap<>();

    private AttachmentService() {
    }

    /**
     * @param player   the requesting player
     * @param sequence the request sequence
     * @return the cached verdict when this packet must not mutate anything, or {@code null} to process it
     */
    public static AttachmentVerdict ignored(ServerPlayer player, int sequence) {
        if (player == null || sequence < 1) {
            return AttachmentVerdict.NOT_A_WEAPON;
        }
        SequenceGate gate = SEQUENCES.get(player.getUUID());
        return gate == null ? null : gate.ignore(sequence);
    }

    /**
     * Forgets a disconnected or changing player's sequence gate.
     *
     * @param playerId the player, may be {@code null}
     */
    public static void forget(UUID playerId) {
        if (playerId != null) {
            SEQUENCES.remove(playerId);
        }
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
        AttachmentAuthority.Result result = AttachmentAuthority.installReplacing(tree, candidate, host.policy(),
                host.allSlots(), AttachmentConnectors.slots(AttachmentRepository.registry(), candidate), slotPath,
                AttachmentLimits.current(), host.virtualSlots());
        if (!result.accepted()) {
            return result.verdict();
        }

        String path;
        try {
            path = String.join(AttachmentInstall.SEPARATOR, AttachmentInstall.parsePath(slotPath));
        } catch (IllegalArgumentException e) {
            return AttachmentVerdict.CONNECTOR_NOT_FOUND;
        }
        AttachmentInstall existing = tree.installAt(path);
        String existingId = existing == null ? "" : existing.attachmentId().asString();
        int owned = AttachmentItemTransfer.countOf(player, candidate.idString());
        List<AttachmentItemMath.Token> subtree = tokensOf(stack, tree, path);
        AttachmentItemMath.Decision decision = AttachmentItemMath.install(result.verdict(), candidate.idString(), "",
                existingId, subtree, owned);
        if (!decision.accepted()) {
            return decision.verdict();
        }
        if (decision.kind() == AttachmentItemMath.Kind.NONE) {
            return AttachmentVerdict.ACCEPTED;
        }

        ItemStack consumed = ItemStack.EMPTY;
        if (decision.consumes()) {
            consumed = AttachmentItemTransfer.takeOne(player, candidate.idString());
            if (consumed.isEmpty()) {
                return AttachmentVerdict.NOT_IN_INVENTORY;
            }
        }

        List<ItemStack> returned = AttachmentItemTransfer.itemsOfSubtree(stack, tree, path);
        AttachmentItemTransfer.clearSubtree(stack, path);
        AttachmentStorage.setTree(stack, result.tree());
        if (!consumed.isEmpty()) {
            AttachmentItemTransfer.store(stack, path, consumed);
        }
        for (ItemStack giveBack : returned) {
            AttachmentItemTransfer.giveOrDrop(player, giveBack);
        }
        player.getInventory().setChanged();
        if (player.containerMenu != null) {
            player.containerMenu.broadcastChanges();
        }
        Constants.LOG.debug("[ARG] {} {} '{}' at '{}'", player.getName().getString(),
                decision.kind().name().toLowerCase(), candidate.idString(), slotPath);
        enforceMagazineCapacity(player, stack);
        return AttachmentVerdict.ACCEPTED;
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
        if (!result.accepted()) {
            return result.verdict();
        }
        List<ItemStack> returned = AttachmentItemTransfer.itemsOfSubtree(stack, tree, path);
        AttachmentItemTransfer.clearSubtree(stack, path);
        AttachmentStorage.setTree(stack, result.tree());
        for (ItemStack giveBack : returned) {
            AttachmentItemTransfer.giveOrDrop(player, giveBack);
        }
        player.getInventory().setChanged();
        if (player.containerMenu != null) {
            player.containerMenu.broadcastChanges();
        }
        boolean known = AttachmentRepository.registry().find(installed.attachmentId()).isPresent();
        Constants.LOG.debug("[ARG] {} removed '{}' from '{}' ({} installation(s) cleared, {} left; its definition"
                        + " {})", player.getName().getString(), installed.attachmentId(), path,
                before - result.tree().size(), result.tree().size(),
                known ? "still loads" : "no longer loads, so the stale install is cleared");
        enforceMagazineCapacity(player, stack);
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
        // [magazine_override] The host, not the raw model resolution: a gun whose magazine_override feature offers the
        // virtual 'magazines' mount can hold a magazine in a preset even though no bone hosts it.
        AttachmentHost host = AttachmentHosts.weapon(item.pack(), item.definition());
        if (!host.hasSlots()) {
            return AttachmentVerdict.CONNECTOR_NOT_FOUND;
        }
        AttachmentPresetValidator.Application application = AttachmentPresetValidator.apply(
                AttachmentRepository.registry(), preset, WeaponAttachmentCompatibility.of(item.definition()).policy(),
                host.allSlots(), host.virtualSlots(), AttachmentLimits.current());
        if (!application.accepted()) {
            Constants.LOG.debug("[ARG] The preset '{}' of {} was refused: {} at '{}' ({})", name,
                    player.getName().getString(), application.verdict(), application.failedAt(),
                    application.failedAttachment());
            return application.verdict();
        }
        AttachmentVerdict items = applyTreeWithItems(player, stack, application.tree());
        if (!items.isAccepted()) {
            return items;
        }
        Constants.LOG.debug("[ARG] {} loaded the preset '{}' with {} attachment(s)", player.getName().getString(), name,
                application.tree().size());
        return AttachmentVerdict.ACCEPTED;
    }

    /**
     * Replaces the weapon's tree with {@code target}, consuming newly required items and returning items that leave.
     *
     * <p>Installations that stay at the same path with the same id are left alone - their stored item is kept, nothing
     * is consumed. Everything else is a remove-then-install, refused as a whole if any newly required item is missing
     * refused as a whole if any newly required item is missing.</p>
     */
    private static AttachmentVerdict applyTreeWithItems(ServerPlayer player, ItemStack stack, AttachmentTree target) {
        AttachmentTree current = AttachmentStorage.tree(stack);
        Map<String, Integer> needed = new LinkedHashMap<>();
        for (AttachmentInstall install : target.installs()) {
            AttachmentInstall existing = current.installAt(install.path());
            if (existing != null && existing.attachmentId().equals(install.attachmentId())) {
                continue;
            }
            needed.merge(install.attachmentId().asString(), 1, Integer::sum);
        }
        for (Map.Entry<String, Integer> entry : needed.entrySet()) {
            if (AttachmentItemTransfer.countOf(player, entry.getKey()) < entry.getValue()) {
                return AttachmentVerdict.NOT_IN_INVENTORY;
            }
        }

        List<ItemStack> returned = new ArrayList<>();
        for (AttachmentInstall install : current.installs()) {
            AttachmentInstall keep = target.installAt(install.path());
            if (keep != null && keep.attachmentId().equals(install.attachmentId())) {
                continue;
            }
            ItemStack stored = AttachmentStorage.items(stack).at(install.path());
            if (!stored.isEmpty()) {
                returned.add(stored);
            }
            AttachmentItemTransfer.clearSubtree(stack, install.path());
        }

        List<ItemStack> consumed = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : needed.entrySet()) {
            for (int index = 0; index < entry.getValue(); index++) {
                ItemStack taken = AttachmentItemTransfer.takeOne(player, entry.getKey());
                if (taken.isEmpty()) {
                    for (ItemStack giveBack : consumed) {
                        AttachmentItemTransfer.giveOrDrop(player, giveBack);
                    }
                    return AttachmentVerdict.NOT_IN_INVENTORY;
                }
                consumed.add(taken);
            }
        }

        AttachmentStorage.setTree(stack, target);
        for (AttachmentInstall install : target.installs()) {
            AttachmentInstall existing = current.installAt(install.path());
            if (existing != null && existing.attachmentId().equals(install.attachmentId())) {
                continue;
            }
            ItemStack taken = takeMatching(consumed, install.attachmentId().asString());
            if (!taken.isEmpty()) {
                AttachmentItemTransfer.store(stack, install.path(), taken);
            }
        }
        for (ItemStack giveBack : returned) {
            AttachmentItemTransfer.giveOrDrop(player, giveBack);
        }
        player.getInventory().setChanged();
        if (player.containerMenu != null) {
            player.containerMenu.broadcastChanges();
        }
        enforceMagazineCapacity(player, stack);
        return AttachmentVerdict.ACCEPTED;
    }

    /**
     * Keeps a weapon's loaded rounds inside the capacity its (possibly just changed) magazine gives it.
     *
     * <p>The effective capacity is a property of the fitted magazine, so every write of the attachment tree is a
     * potential over-fill: an extended magazine can be removed while the gun holds more rounds than the standard one
     * takes. The clamp and the return of the excess are owned by {@code MagazineAmmoClamp}; this method only marks the
     * moment - after the tree and the stored items are committed, so ammunition cannot be lost if the change itself
     * failed.</p>
     *
     * @param player the player whose weapon changed
     * @param stack  the weapon stack
     */
    private static void enforceMagazineCapacity(ServerPlayer player, ItemStack stack) {
        MagazineAmmoReturn.enforce(player, stack);
    }

    private static ItemStack takeMatching(List<ItemStack> consumed, String attachmentId) {
        for (int index = 0; index < consumed.size(); index++) {
            ItemStack stack = consumed.get(index);
            if (stack.getItem() instanceof com.arg_studios.arg_weaponry.item.AttachmentItem item
                    && item.attachmentId().equals(attachmentId)) {
                return consumed.remove(index);
            }
        }
        return consumed.isEmpty() ? ItemStack.EMPTY : consumed.remove(0);
    }

    /**
     * Records that this sequence has been processed, so a retry of the same packet is a no-op.
     *
     * @param player   the player
     * @param sequence the request sequence
     * @param verdict  the verdict that was produced
     * @return {@code verdict}
     */
    public static AttachmentVerdict remember(ServerPlayer player, int sequence, AttachmentVerdict verdict) {
        if (player == null || sequence < 1 || verdict == null) {
            return verdict;
        }
        SEQUENCES.computeIfAbsent(player.getUUID(), ignored -> new SequenceGate()).remember(sequence, verdict);
        return verdict;
    }

    private static List<AttachmentItemMath.Token> tokensOf(ItemStack stack, AttachmentTree tree, String path) {
        List<AttachmentItemMath.Token> tokens = new ArrayList<>();
        if (tree == null || path == null || path.isEmpty()) {
            return tokens;
        }
        for (ItemStack stored : AttachmentItemTransfer.itemsOfSubtree(stack, tree, path)) {
            if (stored.getItem() instanceof com.arg_studios.arg_weaponry.item.AttachmentItem item) {
                tokens.add(AttachmentItemMath.Token.of(item.attachmentId()));
            }
        }
        return tokens;
    }

    private static final class SequenceGate {

        private int lastSequence;
        private AttachmentVerdict lastVerdict = AttachmentVerdict.NOT_A_WEAPON;
        private long lastNanos;

        synchronized AttachmentVerdict ignore(int sequence) {
            if (AttachmentRequestGate.isStale(lastSequence, sequence)
                    || AttachmentRequestGate.inCooldown(lastNanos, System.nanoTime())) {
                return lastSequence == 0 ? null : lastVerdict;
            }
            return null;
        }

        synchronized AttachmentVerdict remember(int sequence, AttachmentVerdict verdict) {
            lastSequence = sequence;
            lastVerdict = verdict;
            lastNanos = System.nanoTime();
            return verdict;
        }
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
