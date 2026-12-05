package com.arg_studios.arg_weaponry.attachment.client.aiming;

import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.definition.feature.AimingFeature;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;

/**
 * The magnification an installed optical attachment contributes to the existing aiming system.
 *
 * <p>This is an adapter, not an aiming implementation: it only answers "which magnification should the current aim use".
 * The transition, the easing curves, the FOV multiplier, the sprint and reload rules and the sprint guards all stay in
 * {@code WeaponAiming} / {@code AimZoom}, which is why a scope cannot introduce a second ADS path.</p>
 *
 * <h2>Which level is used</h2>
 * <p>The shallowest installed attachment that declares an {@code Aiming} feature decides, and the level played with is the
 * one the player has cycled to for that weapon stack ({@code ScopeZoomSelection}), defaulting to the first authored
 * {@code zooming_levels} entry. A creator lists the closest magnification first, so {@code [1, 4, 8]} makes the scope aim
 * at {@code 1x} until the zoom key selects {@code 4x} or {@code 8x}; anything beyond the levels the optic actually offers
 * is clamped away before it reaches this class.</p>
 *
 * <p>The factor is in the same convention {@code aiming.aiming_zoom} uses ({@code 1} = no zoom), so the value can be
 * handed to the existing zoom code unchanged.</p>
 */
public final class AttachmentAimZoom {

    private AttachmentAimZoom() {
    }

    /**
     * @param tree     the held weapon's installed attachments, may be {@code null}
     * @param registry the current registry, may be {@code null}
     * @return the {@code Aiming} feature that drives the aim, or {@code null} when no installed attachment declares one
     */
    public static AimingFeature aimingFor(AttachmentTree tree, AttachmentRegistry registry) {
        AttachmentInstall best = aimingInstallFor(tree, registry);
        if (best == null) {
            return null;
        }
        AttachmentDefinition definition = registry.find(best.attachmentId()).orElse(null);
        return definition == null ? null : definition.aiming();
    }

    /**
     * The installation whose {@code Aiming} feature drives the zoom.
     *
     * <p>Same rule as {@link #aimingFor(AttachmentTree, AttachmentRegistry)} - the shallowest installed attachment that
     * declares the feature - exposed so the zoom selection can key itself on <em>which</em> optic is fitted and not only on
     * the weapon it is fitted to.</p>
     *
     * @param tree     the held weapon's installed attachments, may be {@code null}
     * @param registry the current registry, may be {@code null}
     * @return the installation, or {@code null} when no installed attachment declares an {@code Aiming} feature
     */
    public static AttachmentInstall aimingInstallFor(AttachmentTree tree, AttachmentRegistry registry) {
        if (tree == null || registry == null || tree.isEmpty()) {
            return null;
        }
        AttachmentInstall best = null;
        for (AttachmentInstall install : tree.installs()) {
            if (best == null || install.depth() < best.depth()) {
                AttachmentDefinition definition = registry.find(install.attachmentId()).orElse(null);
                if (definition != null && definition.aiming() != null) {
                    best = install;
                }
            }
        }
        return best;
    }

    /**
     * @param tree     the held weapon's installed attachments
     * @param registry the current registry
     * @return the magnification factor to use, or {@code 0} when no installed attachment changes the zoom
     */
    public static double zoomFor(AttachmentTree tree, AttachmentRegistry registry) {
        return zoomFor(tree, registry, 0);
    }

    /**
     * @param tree     the held weapon's installed attachments
     * @param registry the current registry
     * @param index    the magnification level the player selected for this stack; clamped into the levels the optic offers
     * @return the magnification factor to use, or {@code 0} when no installed attachment changes the zoom
     */
    public static double zoomFor(AttachmentTree tree, AttachmentRegistry registry, int index) {
        AimingFeature aiming = aimingFor(tree, registry);
        // zoomAt already answers baseZoom() for an index outside the list, so an index left over from a stronger optic
        // can never produce a level the installed optic does not declare.
        return aiming == null ? 0.0D : aiming.zoomAt(index);
    }

    /**
     * @param tree     the held weapon's installed attachments
     * @param registry the current registry
     * @return how many magnification levels the installed optical attachment offers; {@code 0} when none
     */
    public static int levelCount(AttachmentTree tree, AttachmentRegistry registry) {
        AimingFeature aiming = aimingFor(tree, registry);
        return aiming == null ? 0 : aiming.levelCount();
    }
}
