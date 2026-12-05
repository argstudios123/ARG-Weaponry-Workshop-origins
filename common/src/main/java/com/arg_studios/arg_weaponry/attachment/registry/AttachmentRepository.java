package com.arg_studios.arg_weaponry.attachment.registry;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.attachment.connector.ConnectorCatalog;
import com.arg_studios.arg_weaponry.core.PackDiagnostic.Severity;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.pack.ContentPack;

import java.util.List;

/**
 * The attachment registry of the running game, and the single place it is built.
 *
 * <p>It follows {@code AmmunitionRegistry}: a volatile snapshot that is replaced as a whole, so a reader never sees a
 * half-built registry and no lookup needs a lock. The value is built during {@code ArgWeaponry.init()} from the same
 * content-pack pass as the weapons, and rebuilt by {@link #reload(List)} on a resource reload.</p>
 *
 * <h2>Reloads never duplicate</h2>
 * <p>{@link #load(List, ValidationReport)} always starts from an empty result and replaces the snapshot, and
 * {@link #reload(List)} calls it with its own report. Registering the same definition twice is therefore impossible
 * across reloads; only a real duplicate <em>inside one pass</em> is reported, which is what the duplicate-id check is
 * for. The connector catalog is cleared at the same time so an edited model is re-read.</p>
 */
public final class AttachmentRepository {

    private static volatile AttachmentRegistry registry = AttachmentRegistry.empty();
    private static volatile AttachmentLoadResult lastLoad = AttachmentLoadResult.empty();

    private AttachmentRepository() {
    }

    /**
     * Loads every attachment definition from the given packs and replaces the registry.
     *
     * @param packs  the discovered content packs, may be {@code null}
     * @param report the report to collect diagnostics in
     * @return the load result
     */
    public static AttachmentLoadResult load(List<ContentPack> packs, ValidationReport report) {
        AttachmentLoadResult result = AttachmentDefinitionLoader.load(packs, report);
        registry = AttachmentRegistry.of(result.definitions(), report);
        lastLoad = result;
        ConnectorCatalog.instance().clear();
        com.arg_studios.arg_weaponry.attachment.connector.AttachmentConnectors.clear();
        com.arg_studios.arg_weaponry.attachment.networking.AttachmentHosts.clear();
        Constants.LOG.info("[ARG] Attachment definitions: {} parsed, {} rejected; {} registered, {} categor(ies),"
                        + " {} group(s)", result.definitions().size(), result.rejected().size(), registry.size(),
                registry.categories().size(), registry.groups().size());
        for (AttachmentLoadResult.RejectedDefinition rejected : result.rejected()) {
            Constants.LOG.warn("[ARG]   rejected attachment definition {}: {}", rejected.source(), rejected.reason());
        }
        return result;
    }

    /**
     * Re-reads the attachment definitions of the already discovered packs.
     *
     * <p>Called by the client resource-reload listener and available to a server-side reload path. It changes only
     * attachment data: existing stacks keep the ids they store, and an id that no longer resolves is simply not rendered
     * any more (the install stays in the save so a re-added pack restores it).</p>
     *
     * @param packs the discovered content packs
     * @return the load result
     */
    public static AttachmentLoadResult reload(List<ContentPack> packs) {
        ValidationReport report = new ValidationReport();
        AttachmentLoadResult result = load(packs, report);
        report.logAll();
        Constants.LOG.info("[ARG] Attachment reload: {} error(s), {} warning(s)", report.count(Severity.ERROR),
                report.count(Severity.WARNING));
        return result;
    }

    /** @return the current registry; never {@code null}, possibly empty. */
    public static AttachmentRegistry registry() {
        return registry;
    }

    /** @return the result of the last load. */
    public static AttachmentLoadResult lastLoad() {
        return lastLoad;
    }

    /** Drops the registry, used when a test or a shutdown has to return to a known state. */
    public static void clear() {
        registry = AttachmentRegistry.empty();
        lastLoad = AttachmentLoadResult.empty();
        ConnectorCatalog.instance().clear();
    }
}
