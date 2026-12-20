package com.arg_studios.arg_weaponry.attachment.networking;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentCompatibilityPolicy;
import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentHost;
import com.arg_studios.arg_weaponry.attachment.compatibility.VirtualSlots;
import com.arg_studios.arg_weaponry.attachment.connector.ConnectorCatalog;
import com.arg_studios.arg_weaponry.attachment.connector.ConnectorResolver;
import com.arg_studios.arg_weaponry.attachment.connector.HostModelResolution;
import com.arg_studios.arg_weaponry.attachment.connector.HostSource;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRepository;
import com.arg_studios.arg_weaponry.attachment.weapon.WeaponAttachmentCompatibility;
import com.arg_studios.arg_weaponry.client.display.WeaponDisplay;
import com.arg_studios.arg_weaponry.client.display.WeaponDisplayLoader;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Resolves the host a slot path belongs to, on either side.
 *
 * <p>The weapon's connectors are not stored on the weapon definition: they live in the model the display document names,
 * which is why the display document is read here. Both the server (validating a request) and the screen (listing slots)
 * go through this class, so the slots a player sees and the slots the server accepts are, by construction, the same
 * set.</p>
 */
public final class AttachmentHosts {

    /**
     * Hosts resolved during this generation, keyed by the owning pack and the definition's own identity.
     *
     * <p>Resolving a host reads the definition's display document and parses its model, so it must not happen per frame
     * or per GUI tick. The cache is cleared by {@link #clear()}, which the content reload calls, so an edited model or
     * display document is picked up exactly like every other content change.</p>
     */
    private static final java.util.Map<String, AttachmentHost> HOSTS =
            new java.util.concurrent.ConcurrentHashMap<>();

    /** Hosts whose failure has already been explained, so an empty screen is never a silent mystery. */
    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();

    /**
     * The resolution of each host for this content generation, including the ones that failed.
     *
     * <p>The screen asks for the reason every time it draws while a weapon has no slot, so the resolution - not only its
     * slots - is cached: resolving reads a display document and parses a model, which must happen once per generation and
     * never per frame. {@link #clear()} drops both, so a reload re-evaluates a pack that was just fixed.</p>
     */
    private static final java.util.Map<String, HostModelResolution> RESOLUTIONS =
            new java.util.concurrent.ConcurrentHashMap<>();

    private AttachmentHosts() {
    }

    /**
     * The cached resolution of a weapon's connectors, resolving it on first use.
     *
     * <p>Unlike {@link #weapon(ContentPack, WeaponDefinition)}, this also exposes <em>why</em> a host has no slot, which
     * is what the customization screen shows instead of an unexplained empty panel.</p>
     *
     * @param pack       the weapon's content pack
     * @param definition the weapon definition
     * @return the resolution, never {@code null}
     */
    public static HostModelResolution status(ContentPack pack, WeaponDefinition definition) {
        if (pack == null || definition == null) {
            return HostModelResolution.displayUnavailable();
        }
        String key = key(pack, definition);
        HostModelResolution cached = RESOLUTIONS.get(key);
        if (cached != null) {
            return cached;
        }
        ValidationReport report = new ValidationReport();
        HostModelResolution resolution = resolveWeaponModel(pack, definition, report);
        report.logAll();
        if (!resolution.isResolved()) {
            warnOnce(key, definition, resolution);
        }
        RESOLUTIONS.put(key, resolution);
        return resolution;
    }

    /**
     * @param pack       the weapon's content pack
     * @param definition the weapon definition
     * @return the weapon as a host: its declared policy and the connector slots of its model
     */
    public static AttachmentHost weapon(ContentPack pack, WeaponDefinition definition) {
        if (pack == null || definition == null) {
            return AttachmentHost.none();
        }
        String key = key(pack, definition);
        AttachmentHost cached = HOSTS.get(key);
        if (cached != null) {
            return cached;
        }
        AttachmentCompatibilityPolicy policy = WeaponAttachmentCompatibility.of(definition).policy();
        HostModelResolution resolution = status(pack, definition);
        // [needs_connectors] The virtual slots come from the content, never from a gun id or a feature name: one slot per
        // category that has a connector-less attachment this gun accepts. A model that already declares such a connector
        // keeps it, so nothing is offered twice. The screen and the server both read this host, so they cannot disagree.
        List<String> virtualSlots = VirtualSlots.forHost(registry(), policy, resolution.slots());
        if (!resolution.isResolved() && virtualSlots.isEmpty()) {
            // The reason is already reported once by status(...); an empty host is returned so the screen can show it.
            return new AttachmentHost(policy, List.of());
        }
        AttachmentHost host = new AttachmentHost(policy, resolution.slots(), virtualSlots);
        HOSTS.put(key, host);
        return host;
    }

    /**
     * @param pack       the weapon's content pack
     * @param definition the weapon definition
     * @return the cache key of that host for this generation
     */
    private static String key(ContentPack pack, WeaponDefinition definition) {
        return pack.id() + "|weapon|" + definition.fileIdentity().asString();
    }

    /**
     * @param pack       the weapon's content pack
     * @param definition the weapon definition
     * @return the connector slot names of the weapon's display model, in hierarchy order
     */
    public static List<String> weaponSlots(ContentPack pack, WeaponDefinition definition) {
        return weaponSlots(pack, definition, new ValidationReport());
    }

    /**
     * @param pack       the weapon's content pack
     * @param definition the weapon definition
     * @param report     the report to collect findings in
     * @return the connector slot names of the weapon's display model, in hierarchy order
     */
    public static List<String> weaponSlots(ContentPack pack, WeaponDefinition definition, ValidationReport report) {
        return resolveWeaponModel(pack, definition, report).slots();
    }

    /**
     * Resolves the geometry a weapon definition names and reads its attachment connectors.
     *
     * <p>This is the whole "does this weapon have rails" question, and it is answered in one place so the screen, the
     * server and a test cannot disagree. The step that fails is reported instead of being flattened into an empty list:
     * an empty list is a legitimate answer (a weapon may genuinely have no connectors), a silent one is not.</p>
     *
     * @param pack       the weapon's content pack
     * @param definition the weapon definition
     * @param report     the report to collect findings in
     * @return the resolution, never {@code null}
     */
    public static HostModelResolution resolveWeaponModel(ContentPack pack, WeaponDefinition definition,
                                                         ValidationReport report) {
        HostSource source = HostSource.of(pack, definition);
        if (source == null) {
            return HostModelResolution.displayUnavailable();
        }
        return resolveHostModel(source, report);
    }

    /**
     * Resolves the geometry a host names and reads its attachment connectors.
     *
     * <p>This is the one implementation of "does this host have rails", used by the weapon host and by a nested host
     * alike, and by the tests. The step that fails is reported rather than flattened into an empty list: an empty list is
     * a legitimate answer (a model may genuinely have no connector), a silent one is not.</p>
     *
     * @param source the host's resources and policy
     * @param report the report to collect findings in, may be {@code null}
     * @return the resolution, never {@code null}
     */
    public static HostModelResolution resolveHostModel(HostSource source, ValidationReport report) {
        if (source == null) {
            return HostModelResolution.displayUnavailable();
        }
        ValidationReport effectiveReport = report == null ? new ValidationReport() : report;
        Optional<WeaponDisplay> display =
                WeaponDisplayLoader.load(source.pack(), source.displayId(), source.sourceLabel(), effectiveReport);
        if (display.isEmpty() || !display.get().isRenderable()) {
            return HostModelResolution.displayUnavailable();
        }
        ResourceId modelId = display.get().model();
        WeaponModel model = ConnectorCatalog.instance().model(source.pack(), modelId);
        if (model == null) {
            HostModelResolution resolution = HostModelResolution.modelUnavailable(modelId);
            effectiveReport.warning(source.pack().id(), source.sourceLabel(), "$.display",
                    resolution.describeFailure(source.hostName()));
            return resolution;
        }
        HostModelResolution resolution = HostModelResolution.resolved(ConnectorResolver.slotNames(model), modelId,
                model.bonesInOrder().size());
        if (!resolution.isResolved()) {
            effectiveReport.warning(source.pack().id(), source.sourceLabel(), "$.display", "The model '"
                    + modelId + "' of '" + source.hostName() + "' (" + resolution.boneCount() + " bones) declares no"
                    + " attachment connector: no bone is named 'ac_<slot>' or 'am_<slot>'");
        }
        return resolution;
    }

    /**
     * Resolves the host an installation sits on.
     *
     * @param registry the current registry
     * @param tree     the weapon's installed attachments
     * @param hostPath the host path; the empty string means the weapon
     * @param pack     the weapon's pack, used for the weapon host
     * @param weapon   the weapon definition, used for the weapon host
     * @return the host, or {@link AttachmentHost#none()} when the host cannot be resolved
     */
    public static AttachmentHost resolve(AttachmentRegistry registry, AttachmentTree tree, String hostPath,
                                         ContentPack pack, WeaponDefinition weapon) {
        String path = hostPath == null ? "" : hostPath.trim();
        if (path.isEmpty()) {
            return weapon(pack, weapon);
        }
        AttachmentInstall host = tree == null ? null : tree.installAt(path);
        if (host == null) {
            return AttachmentHost.none();
        }
        AttachmentDefinition definition = registry.find(host.attachmentId()).orElse(null);
        if (definition == null) {
            return AttachmentHost.none();
        }
        if (!definition.needsConnectors()) {
            // [needs_connectors] It declares no geometry, so it offers no child slot either - and asking the model cache
            // for a model the content never intended to ship would only report a missing resource for a complete pack.
            return new AttachmentHost(
                    AttachmentCompatibilityPolicy.of(definition.supportedAttachments(), definition.supportedGroups()),
                    List.of());
        }
        String key = registry.packOf(definition.id()) == null ? "?" : registry.packOf(definition.id()).id();
        key = key + "|attachment|" + definition.idString();
        AttachmentHost cached = HOSTS.get(key);
        if (cached == null) {
            ContentPack hostPack = registry.packOf(definition.id());
            cached = new AttachmentHost(
                    AttachmentCompatibilityPolicy.of(definition.supportedAttachments(), definition.supportedGroups()),
                    ConnectorCatalog.instance().slots(hostPack, definition.model()));
            HOSTS.put(key, cached);
        }
        // The connector this host is mounted with belongs to the host itself. Withdrawing it here is what stops the
        // screen from offering "this optic's own mount" as a place for a second attachment, and it makes the client's
        // slot list agree with the server's refusal. The cached value keeps every connector, because which one is
        // occupied depends on the path the host is installed at, not on the definition.
        return cached.withoutSlot(host.slot());
    }

    /** Drops the resolved hosts; called on a content or resource reload. */
    public static void clear() {
        HOSTS.clear();
        RESOLUTIONS.clear();
        REPORTED.clear();
    }

    /**
     * @param slotPath a slot path
     * @return the host path it belongs to; the empty string for a weapon-level slot
     */
    public static String hostPathOf(String slotPath) {
        if (slotPath == null) {
            return "";
        }
        try {
            List<String> segments = AttachmentInstall.parsePath(slotPath);
            if (segments.size() <= 1) {
                return "";
            }
            return String.join(AttachmentInstall.SEPARATOR, segments.subList(0, segments.size() - 1));
        } catch (IllegalArgumentException e) {
            Constants.LOG.debug("[ARG] Ignoring an unusable attachment slot path '{}': {}", slotPath, e.getMessage());
            return "";
        }
    }

    /** @return the registry every host resolution reads. */
    public static AttachmentRegistry registry() {
        return AttachmentRepository.registry();
    }

    /**
     * Explains once why a weapon has no usable connector.
     *
     * @param key        the cache key of the host
     * @param definition the weapon definition
     * @param resolution the failed resolution
     */
    private static void warnOnce(String key, WeaponDefinition definition, HostModelResolution resolution) {
        if (!REPORTED.add(key)) {
            return;
        }
        String hostName = definition.authoritativeId() == null
                ? definition.fileIdentity().asString() : definition.authoritativeId().asString();
        Constants.LOG.warn("[ARG] {}", resolution.describeFailure(hostName));
    }
}
