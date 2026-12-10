/*
 * Snapshot fixtures for the pure resolver tests.
 *
 * A snapshot is exactly what src/bench/scene.js produces from live Blockbench state:
 *   { nodes: [{ id, name, type, parentId, isGroup, hasGeometry, isCamera, selected }] }
 */
(function (global) {
    'use strict';

    function node(id, name, parentId, options) {
        const opts = options || {};
        return {
            id,
            name,
            type: opts.type || (opts.isGroup ? 'group' : 'cube'),
            parentId: parentId || null,
            isGroup: Boolean(opts.isGroup),
            hasGeometry: opts.hasGeometry !== undefined ? Boolean(opts.hasGeometry) : !opts.isGroup,
            isCamera: Boolean(opts.isCamera),
            selected: Boolean(opts.selected)
        };
    }

    /** Mirrors the hierarchy in the task brief and the shipped sassy DMR scope. */
    function representativeScope() {
        return {
            name: 'sassy_scope',
            nodes: [
                node('root_scope', 'sassy_scope', null, { isGroup: true }),
                node('aperture', 'scope_aperture', 'root_scope', { type: 'mesh', hasGeometry: true }),
                node('overlay', 'scope_overlay', 'root_scope', { isGroup: true, hasGeometry: false }),
                node('overlay_cube', 'scope_overlay_cube', 'overlay', { hasGeometry: true }),
                node('ring', 'scope_aperture_ring', 'root_scope', { isGroup: true, hasGeometry: false }),
                node('ring_cube_1', 'ring_cube_1', 'ring', { hasGeometry: true }),
                node('ring_cube_2', 'ring_cube_2', 'ring', { hasGeometry: true }),
                node('body', 'scope_body', 'root_scope', { type: 'mesh', hasGeometry: true }),
                node('views', 'views', null, { isGroup: true, hasGeometry: false }),
                node('scope_view', 'scope_view', 'views', { isGroup: true, hasGeometry: false }),
                node('camera', 'camera', 'scope_view', { type: 'camera', hasGeometry: false, isCamera: true })
            ]
        };
    }

    /** scope_view without a camera child: the view bone itself is the axis anchor. */
    function viewBoneOnly() {
        const fixture = representativeScope();
        fixture.nodes = fixture.nodes.filter(entry => entry.id !== 'camera');
        return fixture;
    }

    /** A bone named camera instead of a camera element. */
    function cameraBone() {
        return {
            name: 'bone_camera',
            nodes: [
                node('scope', 'scope_root', null, { isGroup: true }),
                node('overlay', 'scope_overlay', 'scope', { isGroup: true }),
                node('lens', 'lens_glass', 'overlay', { hasGeometry: true }),
                node('views', 'views', null, { isGroup: true }),
                node('scope_view', 'scope_view', 'views', { isGroup: true }),
                node('camera', 'camera', 'scope_view', { isGroup: true, hasGeometry: false })
            ]
        };
    }

    /** Dedicated reticle bone with its own geometry, inside the overlay hierarchy. */
    function dedicatedReticle() {
        return {
            name: 'dedicated_reticle',
            nodes: [
                node('scope', 'sassy_scope', null, { isGroup: true }),
                node('overlay', 'scope_overlay', 'scope', { isGroup: true }),
                node('lens', 'scope_overlay_glass', 'overlay', { hasGeometry: true }),
                node('reticle_group', 'scope_reticle', 'overlay', { isGroup: true }),
                node('reticle_geo', 'reticle_dot', 'reticle_group', { hasGeometry: true }),
                node('views', 'views', null, { isGroup: true }),
                node('scope_view', 'scope_view', 'views', { isGroup: true }),
                node('camera', 'camera', 'scope_view', { isCamera: true, hasGeometry: false })
            ]
        };
    }

    /** Overlay with two geometry children and no reticle name: must stay ambiguous. */
    function ambiguousReticle() {
        return {
            name: 'ambiguous_reticle',
            nodes: [
                node('scope', 'sassy_scope', null, { isGroup: true }),
                node('overlay', 'scope_overlay', 'scope', { isGroup: true }),
                node('lens', 'lens_a', 'overlay', { hasGeometry: true }),
                node('lens2', 'lens_b', 'overlay', { hasGeometry: true }),
                node('views', 'views', null, { isGroup: true }),
                node('scope_view', 'scope_view', 'views', { isGroup: true }),
                node('camera', 'camera', 'scope_view', { isCamera: true, hasGeometry: false })
            ]
        };
    }

    global.OAT_FIXTURES = {
        representativeScope,
        viewBoneOnly,
        cameraBone,
        dedicatedReticle,
        ambiguousReticle
    };

    /** Two overlays: ambiguous role, nothing may be written. */
    function duplicateOverlay() {
        return {
            name: 'duplicate_overlay',
            nodes: [
                node('scope', 'sassy_scope', null, { isGroup: true }),
                node('overlay_a', 'scope_overlay', 'scope', { isGroup: true }),
                node('overlay_a_geo', 'glass_a', 'overlay_a', { hasGeometry: true }),
                node('overlay_b', 'scope_overlay_backup', 'scope', { isGroup: true }),
                node('overlay_b_geo', 'glass_b', 'overlay_b', { hasGeometry: true }),
                node('views', 'views', null, { isGroup: true }),
                node('scope_view', 'scope_view', 'views', { isGroup: true }),
                node('camera', 'camera', 'scope_view', { isCamera: true, hasGeometry: false })
            ]
        };
    }

    /** A plain rifle without any optic. */
    function noOptic() {
        return {
            name: 'no_optic',
            nodes: [
                node('base', 'base', null, { isGroup: true }),
                node('body', 'body', 'base', { hasGeometry: true }),
                node('grip', 'grip', 'base', { hasGeometry: true })
            ]
        };
    }

    /** The optic group selected by the user, with an unrelated sibling group. */
    function selectedOptic() {
        const fixture = representativeScope();
        fixture.nodes.push(node('other_scope', 'scope_other', null, { isGroup: true }));
        fixture.nodes.push(node('other_geo', 'housing', 'other_scope', { hasGeometry: true }));
        fixture.nodes = fixture.nodes.map(entry =>
            entry.id === 'root_scope' || entry.id === 'overlay' || entry.id === 'aperture' || entry.id === 'ring'
                ? Object.assign({}, entry, { selected: true })
                : entry);
        return fixture;
    }

    global.OAT_FIXTURES.duplicateOverlay = duplicateOverlay;
    global.OAT_FIXTURES.noOptic = noOptic;
    global.OAT_FIXTURES.selectedOptic = selectedOptic;
})(typeof globalThis !== 'undefined' ? globalThis : this);
