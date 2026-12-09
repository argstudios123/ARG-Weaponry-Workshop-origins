/*
 * Pure geometry ownership.
 *
 * A scope hierarchy can nest roles: a reticle cube can live inside the overlay group, and an
 * aperture ring can live inside the aperture group. Every geometry element is owned by exactly one
 * role so that no element is translated twice and the overlay is measured without the reticle that
 * sits inside it:
 *
 *   reticle > overlay > aperture > ring
 *
 * The result is a plain { role: [elementIds] } map plus the list of elements that no role owns.
 */
(function (global) {
    'use strict';

    const OAT = global.OAT = global.OAT || {};
    const ROLES = OAT.roles;

    const ORDER = Object.freeze(['reticle', 'overlay', 'aperture', 'ring']);

    function assignGeometry(nodes, roles) {
        const index = ROLES.createIndex(nodes);
        const ownership = { reticle: [], overlay: [], aperture: [], ring: [] };
        const ownerOf = Object.create(null);
        const conflicts = [];

        for (const role of ORDER) {
            const entry = roles && roles[role];
            if (!entry || entry.status !== 'found' || !entry.id || !index.byId[entry.id]) continue;
            const node = index.byId[entry.id];
            const scope = ROLES.collectSubtree(index, entry.id, null, !node.isGroup);
            for (const id of scope) {
                const candidate = index.byId[id];
                if (!candidate || candidate.isGroup || !candidate.hasGeometry) continue;
                if (ownerOf[id]) {
                    conflicts.push({ id, owner: ownerOf[id], skippedBy: role });
                    continue;
                }
                ownerOf[id] = role;
                ownership[role].push(id);
            }
        }

        const unowned = nodes
            .filter(node => node && !node.isGroup && node.hasGeometry && !ownerOf[node.id])
            .map(node => node.id);

        return { ownership, ownerOf, unowned, conflicts };
    }

    /** True when every role that must be aligned has at least one geometry element. */
    function validateOwnership(ownership, requiredRoles) {
        const missing = [];
        for (const role of requiredRoles || []) {
            if (!ownership[role] || !ownership[role].length) missing.push(role);
        }
        return { ok: missing.length === 0, missing };
    }

    OAT.ownership = Object.freeze({ ORDER, assignGeometry, validateOwnership });
})(typeof globalThis !== 'undefined' ? globalThis : this);
