/*
 * Optic Alignment Tool - Blockbench companion plugin
 * Version: 1.0.0
 * Target: Blockbench 5.2.x (verified against 5.2.2 and 5.2.4)
 *
 * GENERATED FILE - edit src/*.js and rebuild with: python3 build.py
 */

// ---- src/core/constants.js ----
/*
 * Optic Alignment Tool — shared constants.
 *
 * Everything in src/core is pure JavaScript: no Blockbench, no THREE, no DOM. That keeps the
 * alignment mathematics unit testable outside the application and keeps the Blockbench adapter
 * in src/bench/ the only place that touches host objects.
 */
(function (global) {
    'use strict';

    const OAT = global.OAT = global.OAT || {};

    OAT.constants = Object.freeze({
        PLUGIN_ID: 'optic_alignment_tool',
        PLUGIN_TITLE: 'Optic Alignment Tool',
        VERSION: '1.0.0',
        MIN_VERSION: '5.2.0',
        PANEL_ID: 'optic_alignment_tool_panel',
        PREVIEW_ROOT_NAME: 'oat_optical_axis_preview',
        PREVIEW_OBJECTS: Object.freeze({
            AXIS: 'oat_axis_line',
            CAMERA: 'oat_camera_marker',
            CENTER_PREFIX: 'oat_center_'
        }),
        /** World-space forward axis of a Blockbench camera element (see docs/API-RESEARCH.md). */
        DEFAULT_FORWARD_AXIS: Object.freeze([0, 0, -1]),
        /** Maximum accepted residual after applying corrections, in model units. */
        DEFAULT_TOLERANCE: 0.0005,
        /** Corrections below this magnitude are treated as "already aligned". */
        ZERO_EPSILON: 1e-7,
        /** Axis sample length used by the viewport preview, in model units. */
        PREVIEW_AXIS_BACK: 2,
        PREVIEW_AXIS_FORWARD: 16,
        ROLES: Object.freeze(['overlay', 'reticle', 'aperture', 'ring']),
        ROLE_LABELS: Object.freeze({
            camera: 'Scope Camera',
            view: 'Scope View',
            overlay: 'Scope Overlay',
            reticle: 'Reticle',
            aperture: 'Aperture',
            ring: 'Aperture Ring'
        })
    });
})(typeof globalThis !== 'undefined' ? globalThis : this);

// ---- src/core/math3.js ----
/*
 * Pure 3D math used by every calculation in the Optic Alignment Tool.
 *
 * Representations:
 *   vector     -> [x, y, z]
 *   quaternion -> [x, y, z, w]   (identical to THREE.Quaternion#toArray)
 *   transform  -> { position: [x, y, z], quaternion: [x, y, z, w] }
 *
 * No Blockbench or THREE object is referenced here. The Blockbench adapter feeds real
 * world-space transforms into these functions, and tests exercise them directly.
 */
(function (global) {
    'use strict';

    const OAT = global.OAT = global.OAT || {};

    const EPSILON = 1e-9;

    function vec(x, y, z) {
        return [x || 0, y || 0, z || 0];
    }

    function isVec(value) {
        return Array.isArray(value) && value.length === 3
            && Number.isFinite(value[0]) && Number.isFinite(value[1]) && Number.isFinite(value[2]);
    }

    function clone(value) {
        return [value[0], value[1], value[2]];
    }

    function add(a, b) {
        return [a[0] + b[0], a[1] + b[1], a[2] + b[2]];
    }

    function sub(a, b) {
        return [a[0] - b[0], a[1] - b[1], a[2] - b[2]];
    }

    function scale(a, factor) {
        return [a[0] * factor, a[1] * factor, a[2] * factor];
    }

    function mulComponents(a, b) {
        return [a[0] * b[0], a[1] * b[1], a[2] * b[2]];
    }

    function negate(a) {
        return [-a[0], -a[1], -a[2]];
    }

    function dot(a, b) {
        return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
    }

    function cross(a, b) {
        return [
            a[1] * b[2] - a[2] * b[1],
            a[2] * b[0] - a[0] * b[2],
            a[0] * b[1] - a[1] * b[0]
        ];
    }

    function lengthSquared(a) {
        return dot(a, a);
    }

    function length(a) {
        return Math.sqrt(lengthSquared(a));
    }

    function distance(a, b) {
        return length(sub(a, b));
    }

    function normalize(a) {
        const len = length(a);
        if (!Number.isFinite(len) || len < EPSILON) return [0, 0, 0];
        return [a[0] / len, a[1] / len, a[2] / len];
    }

    function isZero(a, epsilon) {
        const limit = Number.isFinite(epsilon) ? epsilon : EPSILON;
        return Math.abs(a[0]) <= limit && Math.abs(a[1]) <= limit && Math.abs(a[2]) <= limit;
    }

    function maxAbs(a) {
        return Math.max(Math.abs(a[0]), Math.abs(a[1]), Math.abs(a[2]));
    }

    function formatNumber(value, digits) {
        if (!Number.isFinite(value)) return String(value);
        const places = Number.isInteger(digits) ? digits : 4;
        const rounded = Number(value.toFixed(places));
        return String(Object.is(rounded, -0) ? 0 : rounded);
    }

    function describe(a, digits) {
        const places = Number.isInteger(digits) ? digits : 4;
        return '[' + a.map(value => formatNumber(value, places)).join(', ') + ']';
    }

    // ---- quaternions -------------------------------------------------------------------

    function quatIdentity() {
        return [0, 0, 0, 1];
    }

    function isQuat(value) {
        return Array.isArray(value) && value.length === 4
            && value.every(component => Number.isFinite(component));
    }

    function quatFromAxisAngle(axis, radians) {
        const unit = normalize(axis);
        if (isZero(unit)) return quatIdentity();
        const half = radians / 2;
        const sin = Math.sin(half);
        return [unit[0] * sin, unit[1] * sin, unit[2] * sin, Math.cos(half)];
    }

    function quatMultiply(a, b) {
        // Hamilton product, matching THREE.Quaternion#multiplyQuaternions argument order.
        const ax = a[0], ay = a[1], az = a[2], aw = a[3];
        const bx = b[0], by = b[1], bz = b[2], bw = b[3];
        return [
            ax * bw + aw * bx + ay * bz - az * by,
            ay * bw + aw * by + az * bx - ax * bz,
            az * bw + aw * bz + ax * by - ay * bx,
            aw * bw - ax * bx - ay * by - az * bz
        ];
    }

    function quatConjugate(q) {
        return [-q[0], -q[1], -q[2], q[3]];
    }

    function quatNormalize(q) {
        const len = Math.sqrt(q[0] * q[0] + q[1] * q[1] + q[2] * q[2] + q[3] * q[3]);
        if (!Number.isFinite(len) || len < EPSILON) return quatIdentity();
        return [q[0] / len, q[1] / len, q[2] / len, q[3] / len];
    }

    /** Rotates a vector by a unit quaternion: v + 2w(q x v) + 2q x (q x v). */
    function quatRotate(q, v) {
        const qx = q[0], qy = q[1], qz = q[2], qw = q[3];
        const tx = 2 * (qy * v[2] - qz * v[1]);
        const ty = 2 * (qz * v[0] - qx * v[2]);
        const tz = 2 * (qx * v[1] - qy * v[0]);
        return [
            v[0] + qw * tx + (qy * tz - qz * ty),
            v[1] + qw * ty + (qz * tx - qx * tz),
            v[2] + qw * tz + (qx * ty - qy * tx)
        ];
    }

    /** Rotates a vector by the inverse of q. */
    function quatRotateInverse(q, v) {
        return quatRotate(quatConjugate(q), v);
    }

    // ---- transforms --------------------------------------------------------------------

    function transformIdentity() {
        return { position: [0, 0, 0], quaternion: quatIdentity() };
    }

    /**
     * Composes two rigid transforms: world = parent * child.
     * Position is expressed in the parent's local space, exactly like a scene graph node.
     */
    function transformCompose(parent, child) {
        return {
            position: add(parent.position, quatRotate(parent.quaternion, child.position)),
            quaternion: quatNormalize(quatMultiply(parent.quaternion, child.quaternion))
        };
    }

    function transformApply(transform, point) {
        return add(transform.position, quatRotate(transform.quaternion, point));
    }

    /** Converts a world-space offset into the local space of a transform (rotation only). */
    function transformInverseVector(transform, worldVector) {
        return quatRotateInverse(transform.quaternion, worldVector);
    }

    function transformInversePoint(transform, worldPoint) {
        return quatRotateInverse(transform.quaternion, sub(worldPoint, transform.position));
    }

    OAT.math3 = Object.freeze({
        EPSILON,
        vec, isVec, clone, add, sub, scale, mulComponents, negate, dot, cross,
        lengthSquared, length, distance, normalize, isZero, maxAbs, describe, formatNumber,
        quatIdentity, isQuat, quatFromAxisAngle, quatMultiply, quatConjugate, quatNormalize,
        quatRotate, quatRotateInverse,
        transformIdentity, transformCompose, transformApply, transformInverseVector, transformInversePoint
    });
})(typeof globalThis !== 'undefined' ? globalThis : this);

// ---- src/core/geometry.js ----
/*
 * Pure geometry helpers: bounds, geometric centres and optical-axis projections.
 */
(function (global) {
    'use strict';

    const OAT = global.OAT = global.OAT || {};
    const M = OAT.math3;

    /**
     * Bounding box of world-space points.
     * The centre of the axis-aligned bounds is the geometric centre reported to the user; it is
     * computed from real vertices, never from a bone pivot.
     */
    function bounds(points) {
        if (!Array.isArray(points) || points.length === 0) return null;
        const min = [Infinity, Infinity, Infinity];
        const max = [-Infinity, -Infinity, -Infinity];
        let count = 0;
        for (const point of points) {
            if (!M.isVec(point)) continue;
            for (let axis = 0; axis < 3; axis++) {
                if (point[axis] < min[axis]) min[axis] = point[axis];
                if (point[axis] > max[axis]) max[axis] = point[axis];
            }
            count++;
        }
        if (count === 0) return null;
        return {
            min,
            max,
            center: [(min[0] + max[0]) / 2, (min[1] + max[1]) / 2, (min[2] + max[2]) / 2],
            size: [max[0] - min[0], max[1] - min[1], max[2] - min[2]],
            count
        };
    }

    function centroid(points) {
        if (!Array.isArray(points) || points.length === 0) return null;
        const sum = [0, 0, 0];
        let count = 0;
        for (const point of points) {
            if (!M.isVec(point)) continue;
            sum[0] += point[0];
            sum[1] += point[1];
            sum[2] += point[2];
            count++;
        }
        if (count === 0) return null;
        return [sum[0] / count, sum[1] / count, sum[2] / count];
    }

    /** Validates and normalises an {origin, direction} optical axis description. */
    function makeAxis(origin, direction) {
        if (!M.isVec(origin) || !M.isVec(direction)) return null;
        const unit = M.normalize(direction);
        if (M.isZero(unit)) return null;
        return { origin: M.clone(origin), direction: unit };
    }

    /**
     * Projects a point onto the optical axis.
     *   along         signed distance along the direction
     *   perpendicular vector from the axis to the point (zero when exactly on the axis)
     *   distance      length of the perpendicular vector
     *   onAxis        closest point on the axis
     */
    function projectOnAxis(point, axis) {
        if (!M.isVec(point) || !axis) return null;
        const relative = M.sub(point, axis.origin);
        const along = M.dot(relative, axis.direction);
        const onAxis = M.add(axis.origin, M.scale(axis.direction, along));
        const perpendicular = M.sub(point, onAxis);
        return {
            point: M.clone(point),
            along,
            onAxis,
            perpendicular,
            distance: M.length(perpendicular)
        };
    }

    /** Distance from a point to the line, without building the projection result. */
    function axisDistance(point, axis) {
        const projection = projectOnAxis(point, axis);
        return projection ? projection.distance : Infinity;
    }

    OAT.geometry = Object.freeze({ bounds, centroid, makeAxis, projectOnAxis, axisDistance });
})(typeof globalThis !== 'undefined' ? globalThis : this);

// ---- src/core/optics.js ----
/*
 * Pure optical-alignment planning.
 *
 * The optical axis is an infinite line through the camera's world position, along its world-space
 * forward direction. Aligning a component means translating it so that its measured geometric
 * centre lies on that line. Only the component of the offset that is perpendicular to the axis is
 * removed: the axial (depth) position is preserved, so lens order, reticle depth and housing
 * thickness are never altered.
 */
(function (global) {
    'use strict';

    const OAT = global.OAT = global.OAT || {};
    const M = OAT.math3;
    const G = OAT.geometry;
    const C = OAT.constants;

    /**
     * Plans one translation.
     * @param {number[]} center measured world-space geometric centre
     * @param {{origin:number[], direction:number[]}} axis
     * @param {number} tolerance
     */
    function planTranslation(center, axis, tolerance) {
        const limit = Number.isFinite(tolerance) ? tolerance : C.DEFAULT_TOLERANCE;
        const projection = G.projectOnAxis(center, axis);
        if (!projection) {
            return { ok: false, error: 'A component has no measurable geometry centre.' };
        }
        const correction = M.negate(projection.perpendicular);
        return {
            ok: true,
            center: projection.point,
            along: projection.along,
            onAxis: projection.onAxis,
            offset: projection.perpendicular,
            distance: projection.distance,
            correction,
            magnitude: M.length(correction),
            aligned: projection.distance <= limit,
            actionable: M.maxAbs(correction) > C.ZERO_EPSILON
        };
    }

    /**
     * Verifies a planned correction: the centre moved by the correction must land on the axis and
     * its axial position must be unchanged.
     */
    function verifyTranslation(center, correction, originalAlong, axis, tolerance) {
        const limit = Number.isFinite(tolerance) ? tolerance : C.DEFAULT_TOLERANCE;
        const moved = M.add(center, correction);
        const projection = G.projectOnAxis(moved, axis);
        if (!projection) return { ok: false, residual: Infinity };
        const axialDrift = Math.abs(projection.along - originalAlong);
        return {
            ok: projection.distance <= limit && axialDrift <= limit,
            residual: projection.distance,
            axialDrift,
            movedCenter: moved
        };
    }

    /**
     * Builds a full plan for the requested components.
     * @param {{axis: object, tolerance: number, targets: Array<{role: string, center: number[]}>}} options
     */
    function planAlignment(options) {
        const axis = options && options.axis;
        const targets = options && Array.isArray(options.targets) ? options.targets : [];
        const tolerance = options && Number.isFinite(options.tolerance) ? options.tolerance : C.DEFAULT_TOLERANCE;
        if (!axis) return { ok: false, error: 'No optical axis was found.', targets: [] };

        const planned = targets.map(target => {
            const plan = planTranslation(target.center, axis, tolerance);
            return Object.assign({
                role: target.role,
                label: target.label || target.role,
                elementIds: target.elementIds || []
            }, plan);
        });

        const failing = planned.filter(plan => !plan.ok);
        if (failing.length) {
            return { ok: false, error: 'A component has no measurable geometry centre.', targets: planned };
        }
        return {
            ok: true,
            axis,
            tolerance,
            targets: planned,
            actionable: planned.some(plan => plan.actionable),
            aligned: planned.every(plan => plan.aligned),
            maxDistance: planned.reduce((value, plan) => Math.max(value, plan.distance), 0)
        };
    }

    OAT.optics = Object.freeze({ planTranslation, verifyTranslation, planAlignment });
})(typeof globalThis !== 'undefined' ? globalThis : this);

// ---- src/core/roles.js ----
/*
 * Pure optic-role resolution.
 *
 * The resolver never touches Blockbench objects. It receives a plain snapshot of the outliner
 * (ids, names, types, parent/child relations, geometry and camera flags) and decides which nodes
 * play which role. Because it is pure it can be tested against synthetic hierarchies without
 * launching the application.
 *
 * Rules of engagement:
 *   - names are hints, not proof; structural checks (parent/child, geometry presence) are required
 *   - two equally good candidates make a role ambiguous and block the write operation
 *   - when nothing is found the role is reported as missing with the reason
 */
(function (global) {
    'use strict';

    const OAT = global.OAT = global.OAT || {};
    const C = OAT.constants;

    const PATTERNS = Object.freeze({
        view: /^(scope[_\-\s]?view|aiming[_\-\s]?view|aim[_\-\s]?view|ads[_\-\s]?view|default[_\-\s]?view|scope[_\-\s]?camera|views?|camera|cam)$/i,
        camera: /^((scope|optic|aim(ing)?)[_\-\s]?)?(camera|cam)$|(^|[_\-\s])(camera|cam)($|[_\-\s])/i,
        overlay: /overlay|reticle[_\-\s]?(plane|panel|sheet|quad|overlay)|lens[_\-\s]?(plane|glass|quad)|(^|[_\-\s])(glass|lens)([_\-\s]|$)/i,
        ring: /(^|[_\-\s])ring($|[_\-\s])|_ring\b|ring_/i,
        aperture: /aperture|objective[_\-\s]?lens|ocular|front[_\-\s]?lens|scope[_\-\s]?tube/i,
        reticle: /reticle|cross[_\-\s]?hair|aim[_\-\s]?point|red[_\-\s]?dot|(^|[_\-\s])dot([_\-\s]|$)|center[_\-\s]?dot/i,
        scopeRoot: /scope|optic|sight|scope[_\-\s]?body|weapon[_\-\s]?optic/i
    });

    const PRIORITY = Object.freeze(['reticle', 'overlay', 'aperture', 'ring']);

    function isGroupNode(node) {
        return Boolean(node && node.isGroup);
    }

    function createIndex(nodes) {
        const byId = Object.create(null);
        const children = Object.create(null);
        const roots = [];
        for (const node of nodes || []) {
            if (!node || typeof node.id !== 'string') continue;
            byId[node.id] = node;
            children[node.id] = [];
        }
        for (const node of nodes || []) {
            if (!byId[node.id]) continue;
            const parentId = node.parentId;
            if (typeof parentId === 'string' && byId[parentId]) {
                children[parentId].push(node.id);
            } else {
                roots.push(node.id);
            }
        }
        return { byId, children, roots };
    }

    function ancestorChain(index, id) {
        const chain = [];
        let current = index.byId[id];
        let guard = 0;
        while (current && typeof current.parentId === 'string' && index.byId[current.parentId] && guard++ < 512) {
            current = index.byId[current.parentId];
            chain.push(current.id);
        }
        return chain;
    }

    function pathOf(index, id) {
        const names = [index.byId[id] ? (index.byId[id].name || index.byId[id].type) : id];
        for (const ancestorId of ancestorChain(index, id)) {
            const node = index.byId[ancestorId];
            names.unshift(node.name || node.type);
        }
        return names.join('/');
    }

    function depthOf(index, id) {
        return ancestorChain(index, id).length;
    }

    function collectSubtree(index, id, output, includeSelf) {
        const list = output || [];
        if (!index.byId[id]) return list;
        if (includeSelf) list.push(id);
        const stack = index.children[id].slice();
        let guard = 0;
        while (stack.length && guard++ < 100000) {
            const next = stack.shift();
            list.push(next);
            const kids = index.children[next];
            if (kids && kids.length) stack.unshift(...kids);
        }
        return list;
    }

    function isInsideSubtree(index, id, ancestorId) {
        if (id === ancestorId) return true;
        return ancestorChain(index, id).includes(ancestorId);
    }

    function lowestCommonAncestor(index, ids) {
        const present = (ids || []).filter(id => index.byId[id]);
        if (!present.length) return null;
        if (present.length === 1) return present[0];
        let chain = [present[0]].concat(ancestorChain(index, present[0]));
        for (const id of present.slice(1)) {
            const candidateChain = new Set([id].concat(ancestorChain(index, id)));
            chain = chain.filter(candidateId => candidateChain.has(candidateId));
            if (!chain.length) return null;
        }
        return chain.length ? chain[0] : null;
    }

    function makeRole(status, node, index, extra) {
        const base = { status, id: null, name: null, path: null };
        if (node) {
            base.id = node.id;
            base.name = node.name || node.type;
            base.path = pathOf(index, node.id);
        }
        return Object.assign(base, extra || {});
    }

    function matches(node, key) {
        const name = String(node && node.name || '');
        return Boolean(name) && PATTERNS[key].test(name);
    }

    function hasGeometryDescendant(index, id) {
        const scope = id ? collectSubtree(index, id, null, false) : Object.keys(index.byId);
        return scope.some(candidateId => {
            const node = index.byId[candidateId];
            return node && !isGroupNode(node) && node.hasGeometry;
        });
    }

    /**
     * Chooses the best candidate. Returns {node, ambiguous, candidates}.
     * Identical top scores mean the role is ambiguous; no candidate is picked by chance.
     */
    function chooseNode(index, candidateIds, score) {
        if (!candidateIds.length) return { node: null, ambiguous: false, candidates: [] };
        const scored = candidateIds.map(id => ({ id, score: score(index.byId[id], id, index) }));
        scored.sort((a, b) => {
            const left = a.score.join('|');
            const right = b.score.join('|');
            if (left < right) return -1;
            if (left > right) return 1;
            return 0;
        });
        const best = scored[0];
        const ties = scored.filter(entry => entry.score.join('|') === best.score.join('|'));
        return {
            node: index.byId[best.id],
            ambiguous: ties.length > 1,
            candidates: scored.map(entry => entry.id)
        };
    }

    function rankContainer(node, id, index) {
        return [isGroupNode(node) ? '0' : '1', String(depthOf(index, id)).padStart(4, '0')];
    }

    function rankElement(node, id, index) {
        return [isGroupNode(node) ? '1' : '0', String(depthOf(index, id)).padStart(4, '0')];
    }

    /** Resolves the camera/view anchor. The camera transform is the optical-axis reference. */
    function resolveCamera(index, nodes) {
        const cameraElements = nodes.filter(node => node.isCamera);
        const viewGroups = nodes.filter(node => isGroupNode(node) && matches(node, 'view'));
        const namedView = viewGroups.filter(node => /^scope[_\-\s]?view$/i.test(node.name || ''));
        const preferredViews = namedView.length ? namedView : viewGroups.filter(view => {
            const subtree = collectSubtree(index, view.id, null, false);
            return subtree.some(id => index.byId[id].isCamera || matches(index.byId[id], 'camera'));
        });

        let view = null;
        if (preferredViews.length === 1) {
            view = preferredViews[0];
        } else if (preferredViews.length > 1) {
            const picked = chooseNode(index, preferredViews.map(node => node.id),
                (node, id) => [String(depthOf(index, id)).padStart(4, '0')]);
            if (picked.ambiguous) {
                return {
                    view: makeRole('ambiguous', null, index, {
                        reason: 'Multiple view groups match: ' + picked.candidates
                            .map(id => pathOf(index, id)).join(', ')
                    }),
                    camera: makeRole('ambiguous', null, index, { reason: 'The view group is ambiguous.' })
                };
            }
            view = picked.node;
        }
        if (!view && viewGroups.length) view = viewGroups[0];

        const cameraInView = view
            ? collectSubtree(index, view.id, null, true)
                .map(id => index.byId[id])
                .filter(node => node.isCamera)
            : [];
        if (cameraInView.length === 1) {
            return {
                view: makeRole('found', view, index),
                camera: makeRole('found', cameraInView[0], index, { kind: 'camera-element' })
            };
        }
        if (cameraInView.length > 1) {
            return {
                view: makeRole('found', view, index),
                camera: makeRole('ambiguous', null, index, {
                    reason: 'Multiple camera elements inside ' + pathOf(index, view.id) + ': '
                        + cameraInView.map(node => node.name).join(', ')
                })
            };
        }

        if (view) {
            const namedCamera = collectSubtree(index, view.id, null, false)
                .map(id => index.byId[id])
                .filter(node => matches(node, 'camera'));
            if (namedCamera.length === 1) {
                const node = namedCamera[0];
                const kind = isGroupNode(node) ? 'camera-group' : 'camera-node';
                return { view: makeRole('found', view, index), camera: makeRole('found', node, index, { kind }) };
            }
            if (namedCamera.length > 1) {
                const picked = chooseNode(index, namedCamera.map(node => node.id),
                    (node, id) => [String(depthOf(index, id)).padStart(4, '0')]);
                if (!picked.ambiguous) {
                    const kind = isGroupNode(picked.node) ? 'camera-group' : 'camera-node';
                    return {
                        view: makeRole('found', view, index),
                        camera: makeRole('found', picked.node, index, { kind })
                    };
                }
                return {
                    view: makeRole('found', view, index),
                    camera: makeRole('ambiguous', null, index, {
                        reason: 'Multiple camera-named children inside ' + pathOf(index, view.id)
                    })
                };
            }
            return {
                view: makeRole('found', view, index),
                camera: makeRole('found', view, index, {
                    kind: 'view-group',
                    reason: 'No camera object is parented to this bone; its pivot and rotation define the axis.'
                })
            };
        }

        if (cameraElements.length === 1) {
            return {
                view: makeRole('missing', null, index, { reason: 'No view bone; using the camera element directly.' }),
                camera: makeRole('found', cameraElements[0], index, { kind: 'camera-element' })
            };
        }
        if (cameraElements.length > 1) {
            return {
                view: makeRole('missing', null, index, { reason: 'No view bone.' }),
                camera: makeRole('ambiguous', null, index, {
                    reason: 'Multiple camera elements in the model: '
                        + cameraElements.map(node => pathOf(index, node.id)).join(', ')
                })
            };
        }
        return {
            view: makeRole('missing', null, index, {
                reason: 'No bone or group named like a view/camera was found.'
            }),
            camera: makeRole('missing', null, index, {
                reason: 'No camera element, camera bone or view bone was found.'
            })
        };
    }

    /** Resolves the optic root: the group that owns the scope components. */
    function resolveOpticRoot(index, nodes, options) {
        const selected = (options && options.selectedIds || []).filter(id => index.byId[id]);
        const componentIds = nodes
            .filter(node => matches(node, 'overlay')
                || (matches(node, 'aperture') && !matches(node, 'ring'))
                || matches(node, 'ring'))
            .map(node => node.id);

        if (selected.length) {
            const selectionRoot = lowestCommonAncestor(index, selected);
            if (selectionRoot && (hasGeometryDescendant(index, selectionRoot) || componentIds.length === 0
                || componentIds.some(id => isInsideSubtree(index, id, selectionRoot)))) {
                return { id: selectionRoot, fromSelection: true };
            }
        }

        const parents = componentIds
            .map(id => index.byId[id] && typeof index.byId[id].parentId === 'string' ? index.byId[id].parentId : null)
            .filter(Boolean);
        if (parents.length) {
            const root = lowestCommonAncestor(index, parents);
            if (root) return { id: root, fromSelection: false };
        }
        if (componentIds.length) {
            const single = componentIds[0];
            const parentId = index.byId[single] && index.byId[single].parentId;
            return { id: typeof parentId === 'string' ? parentId : single, fromSelection: false };
        }

        const scopeGroups = nodes.filter(node => isGroupNode(node) && matches(node, 'scopeRoot'));
        if (scopeGroups.length === 1) return { id: scopeGroups[0].id, fromSelection: false };
        return { id: null, fromSelection: false };
    }

    function roleCandidates(index, nodes, scopeIds, predicate) {
        const ids = nodes
            .filter(node => scopeIds.includes(node.id))
            .filter(predicate)
            .map(node => node.id);
        // A node inside another candidate of the same role is part of that candidate, not a rival.
        return ids.filter(id => !ids.some(other => other !== id && isInsideSubtree(index, id, other)));
    }

    function isReticleOverlayName(node) {
        const name = String(node && node.name || '');
        return /overlay/i.test(name) && /reticle/i.test(name);
    }

    function resolveAlignmentRoles(snapshot, options) {
        const opts = options || {};
        const nodes = (snapshot && Array.isArray(snapshot.nodes)) ? snapshot.nodes : [];
        const index = createIndex(nodes);
        const cameraInfo = resolveCamera(index, nodes);
        const roles = { camera: cameraInfo.camera, view: cameraInfo.view };
        const warnings = [];
        const blocking = [];

        const root = resolveOpticRoot(index, nodes, { selectedIds: opts.selectedIds });
        let scopeIds = root.id ? collectSubtree(index, root.id, null, true) : Object.keys(index.byId);
        if (root.id && roles.view && roles.view.id) {
            // The view branch is the reference, never a scope component to move.
            scopeIds = scopeIds.filter(id => !isInsideSubtree(index, id, roles.view.id));
        }
        roles.root = root.id
            ? makeRole('found', index.byId[root.id], index, { fromSelection: root.fromSelection })
            : makeRole('found', null, index, { name: 'Whole model', path: '(model)' });

        function resolveSimple(key, predicate) {
            const ids = roleCandidates(index, nodes, scopeIds, predicate);
            if (!ids.length) {
                return makeRole('missing', null, index, { reason: 'No node name matches ' + key + '.' });
            }
            const picked = chooseNode(index, ids,
                key === 'overlay' || key === 'ring' ? rankContainer : rankElement);
            if (picked.ambiguous) {
                return makeRole('ambiguous', null, index, {
                    candidates: picked.candidates.map(id => pathOf(index, id)),
                    reason: 'More than one node matches ' + key + ': '
                        + picked.candidates.map(id => pathOf(index, id)).join(', ')
                });
            }
            return makeRole('found', picked.node, index, { candidateCount: picked.candidates.length });
        }

        roles.ring = resolveSimple('ring', node => matches(node, 'ring') && !matches(node, 'reticle'));
        roles.aperture = resolveSimple('aperture', node =>
            matches(node, 'aperture') && !matches(node, 'ring') && !matches(node, 'overlay'));
        roles.overlay = resolveSimple('overlay', node => matches(node, 'overlay'));

        const reticleIds = roleCandidates(index, nodes, scopeIds,
            node => matches(node, 'reticle') && !isReticleOverlayName(node));
        if (reticleIds.length === 1) {
            roles.reticle = makeRole('found', index.byId[reticleIds[0]], index, { via: 'dedicated' });
        } else if (reticleIds.length > 1) {
            const picked = chooseNode(index, reticleIds, rankElement);
            roles.reticle = picked.ambiguous
                ? makeRole('ambiguous', null, index, {
                    candidates: picked.candidates.map(id => pathOf(index, id)),
                    reason: 'More than one reticle candidate: '
                        + picked.candidates.map(id => pathOf(index, id)).join(', ')
                })
                : makeRole('found', picked.node, index, { via: 'dedicated' });
        } else if (roles.overlay.status === 'found') {
            const overlayNode = index.byId[roles.overlay.id];
            const overlayGeometry = collectSubtree(index, roles.overlay.id, null, !overlayNode.isGroup)
                .map(id => index.byId[id])
                .filter(node => node && !isGroupNode(node) && node.hasGeometry);
            if (overlayGeometry.length === 1) {
                const node = overlayGeometry[0];
                const isSelf = node.id === roles.overlay.id;
                roles.reticle = makeRole('found', node, index, {
                    via: isSelf ? 'overlay-itself' : 'overlay-geometry',
                    reason: isSelf
                        ? 'The overlay element is itself the reticle geometry.'
                        : 'The overlay owns exactly one geometry element, so it is both lens and reticle.'
                });
            } else if (overlayGeometry.length === 0) {
                roles.reticle = makeRole('missing', null, index, {
                    reason: 'The overlay has no child geometry to center.'
                });
            } else {
                roles.reticle = makeRole('ambiguous', null, index, {
                    reason: 'The overlay owns ' + overlayGeometry.length
                        + ' geometry elements and no reticle node, so the reticle cannot be identified'
                        + ' without guessing.'
                });
            }
        } else {
            roles.reticle = makeRole('missing', null, index, {
                reason: 'No reticle node and no overlay was found.'
            });
        }

        for (const key of ['camera', 'overlay', 'reticle']) {
            const role = roles[key];
            if (role.status === 'missing') {
                blocking.push(C.ROLE_LABELS[key] + ' was not found: ' + (role.reason || 'unknown reason'));
            }
            if (role.status === 'ambiguous') {
                blocking.push(C.ROLE_LABELS[key] + ' is ambiguous: ' + (role.reason || 'unknown reason'));
            }
        }
        for (const key of ['aperture', 'ring']) {
            const role = roles[key];
            if (role.status === 'ambiguous') {
                blocking.push(C.ROLE_LABELS[key] + ' is ambiguous: ' + (role.reason || 'unknown reason'));
            } else if (role.status === 'missing') {
                warnings.push(C.ROLE_LABELS[key] + ' was not found and will not be aligned.');
            }
        }
        if (roles.reticle.status === 'found' && roles.reticle.via === 'overlay-geometry') {
            warnings.push('The reticle is the overlay geometry; centering the overlay also centers the reticle.');
        }
        if (roles.camera.status === 'found' && roles.camera.kind === 'view-group') {
            warnings.push('The optical axis is derived from the ' + roles.view.name
                + ' bone pivot and rotation because it has no camera child.');
        }

        return {
            ok: blocking.length === 0,
            roles,
            rootId: root.id,
            scopeIds,
            blocking,
            warnings,
            axisAnchorId: roles.camera.status === 'found' ? roles.camera.id : null
        };
    }

    OAT.roles = Object.freeze({
        PATTERNS,
        PRIORITY,
        createIndex,
        ancestorChain,
        pathOf,
        depthOf,
        collectSubtree,
        isInsideSubtree,
        lowestCommonAncestor,
        resolveCamera,
        resolveOpticRoot,
        resolveAlignmentRoles
    });
})(typeof globalThis !== 'undefined' ? globalThis : this);

// ---- src/core/assignment.js ----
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

// ---- src/bench/scene.js ----
/*
 * Blockbench adapter: the only module that reads live application objects.
 *
 * Everything measured here uses Blockbench's own scene graph (THREE matrixWorld) and the real
 * geometry buffers that are rendered, so cube rotation, inflate, mesh vertices, group pivots and
 * arbitrary parent chains are all included by construction rather than re-derived.
 *
 * Verified API facts (Blockbench 5.2.2 / 5.2.4, see docs/API-RESEARCH.md):
 *   - elements expose `mesh` (THREE.Object3D/Mesh) whose matrixWorld is the final world transform
 *   - Cube geometry is rebuilt from from/to/origin/inflate in `preview_controller.updateGeometry`
 *   - Mesh geometry is rebuilt from `element.vertices`
 *   - a camera element (the Cameras plugin) stores its position in `position`; its forward is -Z
 *     (the plugin itself offsets the preview target by (0, 0, -16))
 */
(function (global) {
    'use strict';

    const OAT = global.OAT = global.OAT || {};
    const C = OAT.constants;
    const M = OAT.math3;

    function THREE() {
        const lib = global.THREE;
        if (!lib) throw new Error('THREE is not available in this Blockbench session.');
        return lib;
    }

    function isGroup(node) {
        const Group = global.Group;
        if (Group && node instanceof Group) return true;
        return Boolean(node && node.type === 'group' && Array.isArray(node.children));
    }

    /** A camera element is any element that behaves like the Cameras plugin's CameraElement. */
    function isCamera(node) {
        if (!node || isGroup(node)) return false;
        if (String(node.type).toLowerCase() === 'camera') return true;
        const CameraElement = global.CameraElement;
        if (CameraElement && node instanceof CameraElement) return true;
        return typeof node.fov === 'number' && typeof node.getWorldCenter === 'function';
    }

    function geometryAttribute(node) {
        const mesh = node && node.mesh;
        const attribute = mesh && mesh.geometry && mesh.geometry.attributes
            ? mesh.geometry.attributes.position
            : null;
        return attribute && attribute.count > 0 ? attribute : null;
    }

    function hasGeometry(node) {
        return Boolean(geometryAttribute(node));
    }

    function nodeName(node) {
        return String(node && (node.name || node.type) || '');
    }

    function childrenOf(node) {
        const children = node && node.children;
        return Array.isArray(children) ? children : [];
    }

    function rootNodes() {
        const Outliner = global.Outliner;
        if (!Outliner) return [];
        if (Array.isArray(Outliner.root)) return Outliner.root;
        return [];
    }

    /** Walks the outliner and returns the plain snapshot consumed by the pure resolver. */
    function buildSnapshot() {
        const nodes = [];
        const live = Object.create(null);
        const stack = rootNodes().slice();
        let guard = 0;
        while (stack.length && guard++ < 200000) {
            const node = stack.shift();
            if (!node || typeof node.uuid !== 'string') continue;
            const group = isGroup(node);
            const parent = node.parent && node.parent !== 'root' && typeof node.parent.uuid === 'string'
                ? node.parent
                : null;
            nodes.push({
                id: node.uuid,
                name: nodeName(node),
                type: String(node.type || (group ? 'group' : 'element')),
                parentId: parent ? parent.uuid : null,
                isGroup: group,
                hasGeometry: group ? false : hasGeometry(node),
                isCamera: isCamera(node),
                selected: Boolean(node.selected)
            });
            live[node.uuid] = node;
            for (const child of childrenOf(node)) stack.push(child);
        }
        return {
            nodes,
            live,
            projectUuid: global.Project ? global.Project.uuid : null,
            projectName: global.Project ? global.Project.name : null
        };
    }

    function selectedIds(snapshot) {
        const ids = [];
        const Outliner = global.Outliner;
        if (Outliner && Array.isArray(Outliner.selected)) {
            for (const element of Outliner.selected) {
                if (element && snapshot.live[element.uuid] && !ids.includes(element.uuid)) {
                    ids.push(element.uuid);
                }
            }
        }
        const Group = global.Group;
        if (Group && Array.isArray(Group.all)) {
            for (const group of Group.all) {
                if (group && group.selected && snapshot.live[group.uuid] && !ids.includes(group.uuid)) {
                    ids.push(group.uuid);
                }
            }
        }
        return ids;
    }

    function ensureWorldMatrix(mesh) {
        if (!mesh) return;
        if (typeof mesh.updateWorldMatrix === 'function') {
            mesh.updateWorldMatrix(true, false);
        }
    }

    /** World transform of a node's own object, decomposed from its real matrixWorld. */
    function worldTransform(node) {
        const mesh = node && node.mesh;
        if (!mesh) return null;
        ensureWorldMatrix(mesh);
        const T = THREE();
        const position = new T.Vector3();
        const quaternion = new T.Quaternion();
        const scale = new T.Vector3();
        mesh.matrixWorld.decompose(position, quaternion, scale);
        return {
            position: [position.x, position.y, position.z],
            quaternion: [quaternion.x, quaternion.y, quaternion.z, quaternion.w],
            scale: [Math.abs(scale.x) || 1e-7, Math.abs(scale.y) || 1e-7, Math.abs(scale.z) || 1e-7]
        };
    }

    function parentWorldTransform(node) {
        const parent = node && node.parent && node.parent !== 'root' ? node.parent : null;
        if (parent) {
            return worldTransform(parent) || { position: [0, 0, 0], quaternion: M.quatIdentity(), scale: [1, 1, 1] };
        }
        // A root-level element is parented to the model object; include its transform and scale.
        const model = global.Project && global.Project.model_3d;
        if (model && model.matrixWorld) {
            ensureWorldMatrix(model);
            const T = THREE();
            const position = new T.Vector3();
            const quaternion = new T.Quaternion();
            const scale = new T.Vector3();
            model.matrixWorld.decompose(position, quaternion, scale);
            return {
                position: [position.x, position.y, position.z],
                quaternion: [quaternion.x, quaternion.y, quaternion.z, quaternion.w],
                scale: [Math.abs(scale.x) || 1e-7, Math.abs(scale.y) || 1e-7, Math.abs(scale.z) || 1e-7]
            };
        }
        return { position: [0, 0, 0], quaternion: M.quatIdentity(), scale: [1, 1, 1] };
    }

    /** World-space vertices of one element, read from the rendered geometry buffer. */
    function elementWorldVertices(node) {
        const attribute = geometryAttribute(node);
        if (!attribute) return [];
        const mesh = node.mesh;
        ensureWorldMatrix(mesh);
        const T = THREE();
        const vector = new T.Vector3();
        const output = [];
        for (let index = 0; index < attribute.count; index++) {
            vector.fromBufferAttribute(attribute, index).applyMatrix4(mesh.matrixWorld);
            output.push([vector.x, vector.y, vector.z]);
        }
        return output;
    }

    /** All world vertices of a component (element or group subtree). */
    function componentWorldVertices(node) {
        const output = [];
        if (!node) return output;
        if (isGroup(node)) {
            for (const child of childrenOf(node)) output.push(...componentWorldVertices(child));
            return output;
        }
        output.push(...elementWorldVertices(node));
        return output;
    }

    function geometryElements(node) {
        const output = [];
        if (!node) return output;
        if (isGroup(node)) {
            for (const child of childrenOf(node)) output.push(...geometryElements(child));
            return output;
        }
        if (hasGeometry(node)) output.push(node);
        return output;
    }

    /** The optical axis from a camera-like anchor, using its real world transform. */
    function axisFor(node, forwardAxis) {
        const transform = worldTransform(node);
        if (!transform) return null;
        const forward = M.normalize(forwardAxis && forwardAxis.length === 3
            ? forwardAxis
            : C.DEFAULT_FORWARD_AXIS);
        if (M.isZero(forward)) return null;
        return OAT.geometry.makeAxis(transform.position, M.quatRotate(transform.quaternion, forward));
    }

    OAT.scene = Object.freeze({
        isGroup,
        isCamera,
        hasGeometry,
        geometryAttribute,
        nodeName,
        childrenOf,
        rootNodes,
        buildSnapshot,
        selectedIds,
        worldTransform,
        parentWorldTransform,
        elementWorldVertices,
        componentWorldVertices,
        geometryElements,
        axisFor
    });
})(typeof globalThis !== 'undefined' ? globalThis : this);

// ---- src/bench/preview.js ----
/*
 * Viewport preview: draws the optical axis, the camera anchor and every measured component centre.
 *
 * The helpers are plain THREE objects added to the Blockbench canvas scene under a single named
 * root. The root is removed and disposed on every update, on toggle-off and on plugin unload, so no
 * duplicate or stale geometry can accumulate. Preview objects are never part of the model outliner,
 * so they can never reach an export.
 */
(function (global) {
    'use strict';

    const OAT = global.OAT = global.OAT || {};
    const C = OAT.constants;
    const M = OAT.math3;
    const G = OAT.geometry;

    let root = null;

    function canvasScene() {
        const Canvas = global.Canvas;
        return Canvas && Canvas.scene ? Canvas.scene : null;
    }

    function disposeObject(object) {
        if (!object) return;
        object.traverse(child => {
            if (child.geometry && typeof child.geometry.dispose === 'function') child.geometry.dispose();
            if (child.material) {
                const materials = Array.isArray(child.material) ? child.material : [child.material];
                for (const material of materials) {
                    if (material && typeof material.dispose === 'function') material.dispose();
                }
            }
        });
        if (object.parent) object.parent.remove(object);
    }

    function clear() {
        if (root) {
            disposeObject(root);
            root = null;
        }
        const scene = canvasScene();
        if (!scene) return;
        const stale = scene.getObjectByName(C.PREVIEW_ROOT_NAME);
        if (stale) disposeObject(stale);
    }

    function ensureRoot() {
        const scene = canvasScene();
        const T = global.THREE;
        if (!scene || !T) return null;
        clear();
        root = new T.Group();
        root.name = C.PREVIEW_ROOT_NAME;
        root.no_export = true;
        root.frustumCulled = false;
        scene.add(root);
        return root;
    }

    function addLine(points, color, opacity, width) {
        const T = global.THREE;
        if (!T || !root || points.length < 2) return null;
        const positions = [];
        for (const point of points) positions.push(point[0], point[1], point[2]);
        const geometry = new T.BufferGeometry();
        geometry.setAttribute('position', new T.Float32BufferAttribute(positions, 3));
        const material = new T.LineBasicMaterial({
            color,
            transparent: true,
            opacity: opacity === undefined ? 0.9 : opacity,
            depthTest: false,
            linewidth: width || 1
        });
        const line = new T.Line(geometry, material);
        line.no_export = true;
        line.renderOrder = 999;
        line.frustumCulled = false;
        root.add(line);
        return line;
    }

    function addMarker(position, color, size, opacity) {
        const T = global.THREE;
        if (!T || !root) return null;
        const geometry = new T.SphereGeometry(size, 12, 8);
        const material = new T.MeshBasicMaterial({
            color,
            transparent: true,
            opacity: opacity === undefined ? 0.95 : opacity,
            depthTest: false
        });
        const mesh = new T.Mesh(geometry, material);
        mesh.position.set(position[0], position[1], position[2]);
        mesh.no_export = true;
        mesh.renderOrder = 1000;
        mesh.frustumCulled = false;
        root.add(mesh);
        return mesh;
    }

    /**
     * Rebuilds the preview from the current analysis.
     * @returns {{visible: boolean, objects: number}}
     */
    function update(report, enabled) {
        if (!enabled || !report || !report.axis) {
            clear();
            return { visible: false, objects: 0 };
        }
        if (!ensureRoot()) return { visible: false, objects: 0 };

        const axis = report.axis;
        const back = M.add(axis.origin, M.scale(axis.direction, -C.PREVIEW_AXIS_BACK));
        const forward = M.add(axis.origin, M.scale(axis.direction, C.PREVIEW_AXIS_FORWARD));
        addLine([back, forward], 0xff4d4d, 0.95);
        addMarker(axis.origin, 0x4dff88, 0.18);

        for (const component of report.components || []) {
            if (!component.center) continue;
            const projection = component.onAxis ? { onAxis: component.onAxis } : G.projectOnAxis(component.center, axis);
            const color = component.aligned ? 0x4dff88 : 0xffc44d;
            addMarker(component.center, color, 0.14);
            if (projection && projection.onAxis && M.distance(projection.onAxis, component.center) > 1e-6) {
                addLine([component.center, projection.onAxis], 0xffc44d, 0.6);
            }
        }
        return { visible: true, objects: root.children.length };
    }

    OAT.preview = Object.freeze({ update, clear, isVisible: () => Boolean(root) });
})(typeof globalThis !== 'undefined' ? globalThis : this);

// ---- src/bench/align.js ----
/*
 * Alignment workflow: analysis, guarded write, verification and revert.
 *
 * Measurement happens on the live scene (world space), planning happens in the pure modules, and a
 * world-space correction is converted back into each element's parent space before it is written.
 * Nothing is written until the whole plan validates; if the post-write verification fails the
 * change is rolled back through Blockbench's own undo system.
 */
(function (global) {
    'use strict';

    const OAT = global.OAT = global.OAT || {};
    const C = OAT.constants;
    const M = OAT.math3;
    const G = OAT.geometry;
    const S = OAT.scene;

    const APPLY_ORDER = Object.freeze(['reticle', 'overlay', 'aperture', 'ring']);

    /**
     * Blockbench elements expose coordinates through getters/setters backed by internal state
     * (Cube.from/to/origin live in `_static.properties`, Mesh.origin and camera `position` are data
     * properties). Reading the property and checking for an array covers every case; arrays are
     * mutated in place so the internal references stay valid.
     */
    function arrayField(element, key) {
        if (!element) return null;
        let value;
        try {
            value = element[key];
        } catch (error) {
            return null;
        }
        return Array.isArray(value) && value.length >= 3 ? value : null;
    }

    function captureElement(element) {
        const record = { uuid: element.uuid, name: S.nodeName(element), fields: {} };
        for (const key of ['from', 'to', 'origin', 'position']) {
            const value = arrayField(element, key);
            if (value) record.fields[key] = value.slice();
        }
        return record;
    }

    function canTranslate(element) {
        if (!element) return false;
        if (typeof element.getUndoCopy !== 'function') return false;
        return Boolean(arrayField(element, 'from') || arrayField(element, 'position') || arrayField(element, 'origin'));
    }

    /** Applies a parent-space delta using the fields the element type actually owns. */
    function translateElementFields(element, localDelta) {
        const from = arrayField(element, 'from');
        const to = arrayField(element, 'to');
        if (from && to) {
            const origin = arrayField(element, 'origin');
            for (let axis = 0; axis < 3; axis++) {
                from[axis] += localDelta[axis];
                to[axis] += localDelta[axis];
                if (origin) origin[axis] += localDelta[axis];
            }
            return 'box';
        }
        const position = arrayField(element, 'position');
        if (position) {
            for (let axis = 0; axis < 3; axis++) position[axis] += localDelta[axis];
            return 'position';
        }
        const origin = arrayField(element, 'origin');
        if (origin) {
            for (let axis = 0; axis < 3; axis++) origin[axis] += localDelta[axis];
            return 'origin';
        }
        return null;
    }

    function restoreElementFields(element, record) {
        for (const key of Object.keys(record.fields)) {
            const target = arrayField(element, key);
            const saved = record.fields[key];
            if (!target || !saved) continue;
            for (let axis = 0; axis < 3; axis++) target[axis] = saved[axis];
        }
    }

    function refresh(elements) {
        const Canvas = global.Canvas;
        if (Canvas && typeof Canvas.updateView === 'function') {
            Canvas.updateView({
                elements,
                element_aspects: { transform: true, geometry: true }
            });
            return;
        }
        for (const element of elements) {
            const controller = element.constructor && element.constructor.preview_controller;
            if (!controller) continue;
            if (typeof controller.updateTransform === 'function') controller.updateTransform(element);
            if (typeof controller.updateGeometry === 'function') controller.updateGeometry(element);
        }
    }

    function geometrySignature(element) {
        const from = arrayField(element, 'from');
        const to = arrayField(element, 'to');
        const mesh = element.mesh;
        const attribute = mesh && mesh.geometry && mesh.geometry.attributes
            ? mesh.geometry.attributes.position
            : null;
        const uv = mesh && mesh.geometry && mesh.geometry.attributes && mesh.geometry.attributes.uv
            ? Array.from(mesh.geometry.attributes.uv.array.slice(0, 24))
            : null;
        return {
            size: from && to ? [to[0] - from[0], to[1] - from[1], to[2] - from[2]] : null,
            vertexCount: attribute ? attribute.count : 0,
            faces: element.faces ? Object.keys(element.faces).sort().join(',') : null,
            uv
        };
    }

    function signaturesMatch(before, after) {
        if (before.vertexCount !== after.vertexCount) return 'vertex count changed';
        if (before.faces !== after.faces) return 'faces changed';
        if (JSON.stringify(before.uv) !== JSON.stringify(after.uv)) return 'UVs changed';
        if (before.size && after.size) {
            for (let axis = 0; axis < 3; axis++) {
                if (Math.abs(before.size[axis] - after.size[axis]) > 1e-9) return 'cube size changed';
            }
        }
        return null;
    }

    function emptyReport(kind, tone, message) {
        return {
            kind,
            tone,
            message,
            messages: message ? [message] : [],
            blocking: message ? [message] : [],
            warnings: [],
            components: [],
            canAlign: false,
            plan: null,
            axis: null,
            roles: null,
            ownership: null
        };
    }

    /**
     * Reads the current model and returns a full diagnostic report. Nothing is modified here.
     */
    function analyze(options) {
        const opts = options || {};
        const tolerance = Number.isFinite(opts.tolerance) ? opts.tolerance : C.DEFAULT_TOLERANCE;
        const forwardAxis = M.isVec(opts.forwardAxis) ? opts.forwardAxis : C.DEFAULT_FORWARD_AXIS;

        if (!global.Project || !global.Outliner) {
            return emptyReport('no_project', 'neutral', 'Open a Blockbench project to analyze an optic.');
        }

        const snapshot = S.buildSnapshot();
        if (!snapshot.nodes.length) {
            return emptyReport('empty', 'neutral', 'This project has no outliner nodes to analyze.');
        }

        const selection = S.selectedIds(snapshot);
        const resolution = OAT.roles.resolveAlignmentRoles(snapshot, { selectedIds: selection });
        const roles = resolution.roles;
        const report = {
            kind: 'blocked',
            tone: 'bad',
            message: '',
            project: { uuid: snapshot.projectUuid, name: snapshot.projectName },
            selectionUsed: selection.length > 0,
            roles,
            blocking: resolution.blocking.slice(),
            warnings: resolution.warnings.slice(),
            tolerance,
            forwardAxis: forwardAxis.slice(),
            axis: null,
            anchor: null,
            ownership: null,
            plan: null,
            components: [],
            canAlign: false
        };

        if (resolution.axisAnchorId) {
            const anchor = snapshot.live[resolution.axisAnchorId];
            report.anchor = {
                id: resolution.axisAnchorId,
                name: roles.camera.name,
                kind: roles.camera.kind || 'unknown'
            };
            if (anchor) {
                report.axis = S.axisFor(anchor, forwardAxis);
                if (!report.axis) {
                    report.blocking.push('The camera anchor has no usable world rotation.');
                }
            }
        }

        const ownership = OAT.ownership.assignGeometry(snapshot.nodes, roles);
        report.ownership = {
            reticle: ownership.ownership.reticle.slice(),
            overlay: ownership.ownership.overlay.slice(),
            aperture: ownership.ownership.aperture.slice(),
            ring: ownership.ownership.ring.slice(),
            conflicts: ownership.conflicts.slice()
        };
        const index = OAT.roles.createIndex(snapshot.nodes);
        const byRole = {};

        for (const role of APPLY_ORDER) {
            const entry = roles[role] || { status: 'missing' };
            const component = {
                role,
                label: C.ROLE_LABELS[role],
                status: entry.status,
                name: entry.name || null,
                path: entry.path || null,
                via: entry.via || null,
                reason: entry.reason || null,
                elementIds: (ownership.ownership[role] || []).slice(),
                center: null,
                size: null,
                vertexCount: 0,
                distance: null,
                aligned: false,
                sharedWith: null,
                note: null
            };
            if (component.elementIds.length) {
                const vertices = [];
                for (const id of component.elementIds) {
                    vertices.push(...S.componentWorldVertices(snapshot.live[id]));
                }
                const bounds = G.bounds(vertices);
                if (bounds) {
                    component.center = bounds.center;
                    component.size = bounds.size;
                    component.vertexCount = bounds.count;
                }
            }
            byRole[role] = component;
            report.components.push(component);
        }

        // Shared geometry: a role whose only geometry is owned by a higher-priority role.
        for (const role of APPLY_ORDER) {
            const component = byRole[role];
            const entry = roles[role];
            if (component.elementIds.length || !entry || entry.status !== 'found' || !entry.id) continue;
            const inside = Object.keys(ownership.ownerOf)
                .filter(id => OAT.roles.isInsideSubtree(index, id, entry.id));
            if (!inside.length) continue;
            const owner = ownership.ownerOf[inside[0]];
            const ownerComponent = byRole[owner];
            if (ownerComponent && ownerComponent.center) {
                component.sharedWith = owner;
                component.center = ownerComponent.center.slice();
                component.size = ownerComponent.size ? ownerComponent.size.slice() : null;
                component.vertexCount = ownerComponent.vertexCount;
                component.note = 'Shares the ' + C.ROLE_LABELS[owner].toLowerCase()
                    + ' geometry, so it moves with it.';
            }
        }

        if (report.axis) {
            const targets = APPLY_ORDER
                .filter(role => byRole[role].center && !byRole[role].sharedWith)
                .map(role => ({
                    role,
                    label: C.ROLE_LABELS[role],
                    center: byRole[role].center,
                    elementIds: byRole[role].elementIds.slice()
                }));
            report.plan = OAT.optics.planAlignment({ axis: report.axis, tolerance, targets });
            if (!report.plan.ok) report.blocking.push(report.plan.error);
            for (const target of report.plan.targets || []) {
                const component = byRole[target.role];
                if (!component) continue;
                component.distance = target.distance;
                component.aligned = target.aligned;
                component.correction = target.correction;
                component.along = target.along;
                component.onAxis = target.onAxis;
            }
            for (const role of APPLY_ORDER) {
                const component = byRole[role];
                if (!component.sharedWith) continue;
                const owner = byRole[component.sharedWith];
                component.distance = owner.distance;
                component.aligned = owner.aligned;
            }
        }

        for (const role of ['overlay', 'reticle']) {
            if (!byRole[role].center) {
                report.blocking.push(C.ROLE_LABELS[role] + ' has no measurable geometry to align.');
            }
        }

        report.canAlign = report.blocking.length === 0
            && Boolean(report.axis)
            && Boolean(report.plan && report.plan.ok);

        const measured = report.components.filter(component => Number.isFinite(component.distance));
        report.maxDistance = measured.reduce((value, component) => Math.max(value, component.distance), 0);
        report.kind = report.canAlign ? (report.plan.actionable ? 'ready' : 'aligned') : 'blocked';
        report.tone = report.canAlign ? (report.plan.actionable ? 'warn' : 'good') : 'bad';
        report.message = report.canAlign
            ? (report.plan.actionable
                ? 'Ready to align: ' + report.plan.targets.filter(target => target.actionable).length
                    + ' component(s) need a correction.'
                : 'All optical components are already aligned.')
            : (report.blocking[0] || 'The optic could not be resolved.');
        return report;
    }

    /**
     * Applies the planned corrections as a single undoable edit and verifies the result.
     * The function refuses to write anything when a component is missing, ambiguous or not
     * translatable, and rolls back through undo when the post-write verification fails.
     */
    function performAlignment(options) {
        const report = analyze(options);
        if (!report.canAlign) {
            return { ok: false, report, message: report.blocking[0] || 'Nothing can be aligned safely.' };
        }
        if (!report.plan.actionable) {
            return { ok: true, report, applied: 0, message: 'Everything is already aligned; nothing was changed.' };
        }

        const snapshot = S.buildSnapshot();
        const byRole = {};
        for (const component of report.components) byRole[component.role] = component;

        const work = [];
        for (const target of report.plan.targets) {
            if (!target.actionable) continue;
            const component = byRole[target.role];
            if (!component || component.sharedWith) continue;
            for (const id of component.elementIds) {
                const element = snapshot.live[id];
                if (!canTranslate(element)) {
                    const name = element ? S.nodeName(element) : id;
                    return {
                        ok: false,
                        report,
                        message: 'The element "' + name + '" cannot be translated safely, so nothing was changed.'
                    };
                }
                work.push({ role: target.role, element, correction: target.correction });
            }
        }
        if (!work.length) {
            return { ok: true, report, applied: 0, message: 'Nothing needed to move.' };
        }

        const captures = work.map(entry => captureElement(entry.element));
        const signatures = work.map(entry => geometrySignature(entry.element));
        const elements = work.map(entry => entry.element);
        const Undo = global.Undo;
        if (!Undo) {
            return { ok: false, report, message: 'The undo system is unavailable, so nothing was changed.' };
        }

        Undo.initEdit({ elements, outliner: false });
        try {
            for (const entry of work) {
                const parent = S.parentWorldTransform(entry.element);
                const rotationOnly = { position: [0, 0, 0], quaternion: parent.quaternion };
                const local = M.transformInverseVector(rotationOnly, entry.correction);
                const scaled = [
                    local[0] / parent.scale[0],
                    local[1] / parent.scale[1],
                    local[2] / parent.scale[2]
                ];
                translateElementFields(entry.element, scaled);
            }
            refresh(elements);
            Undo.finishEdit('Optic Alignment: align to camera axis');
        } catch (error) {
            try { Undo.cancelEdit(true); } catch (ignored) { /* already rolled back */ }
            try { refresh(elements); } catch (ignored) { /* nothing else to do */ }
            return {
                ok: false,
                report,
                message: 'Alignment failed and was rolled back: ' + (error && error.message || error)
            };
        }

        const after = analyze(options);
        const afterByRole = {};
        for (const component of after.components) afterByRole[component.role] = component;
        const problems = [];
        for (const role of APPLY_ORDER) {
            const component = afterByRole[role];
            if (!component || !Number.isFinite(component.distance)) continue;
            if (component.distance > Math.max(after.tolerance, 1e-6)) {
                problems.push(C.ROLE_LABELS[role] + ' is still ' + M.formatNumber(component.distance, 6)
                    + ' away from the axis');
            }
        }
        for (let index = 0; index < work.length; index++) {
            const issue = signaturesMatch(signatures[index], geometrySignature(work[index].element));
            if (issue) problems.push(S.nodeName(work[index].element) + ': ' + issue);
        }
        if (problems.length) {
            try { Undo.undo(); } catch (ignored) { /* best effort rollback */ }
            return {
                ok: false,
                report: after,
                rolledBack: true,
                message: 'Verification failed, so the changes were rolled back: ' + problems.join('; ')
            };
        }

        return {
            ok: true,
            report: after,
            applied: work.length,
            captures,
            projectUuid: snapshot.projectUuid,
            roles: work.map(entry => entry.role).filter((role, index, list) => list.indexOf(role) === index),
            message: 'Aligned ' + work.length + ' geometry element(s) to the camera axis.'
        };
    }

    /** Restores the element values captured before the last alignment, as one undoable edit. */
    function revertAlignment(state) {
        if (!state || !Array.isArray(state.captures) || !state.captures.length) {
            return { ok: false, message: 'There is no recorded alignment to revert.' };
        }
        const snapshot = S.buildSnapshot();
        if (state.projectUuid && snapshot.projectUuid && state.projectUuid !== snapshot.projectUuid) {
            return { ok: false, message: 'A different project is open; the recorded alignment was discarded.' };
        }
        const elements = [];
        const records = [];
        for (const capture of state.captures) {
            const element = snapshot.live[capture.uuid];
            if (!element) {
                return {
                    ok: false,
                    message: 'An aligned element no longer exists, so the revert was cancelled.'
                };
            }
            elements.push(element);
            records.push(capture);
        }
        const Undo = global.Undo;
        if (!Undo) return { ok: false, message: 'The undo system is unavailable.' };
        Undo.initEdit({ elements, outliner: false });
        try {
            records.forEach((record, index) => restoreElementFields(elements[index], record));
            refresh(elements);
            Undo.finishEdit('Optic Alignment: revert last alignment');
        } catch (error) {
            try { Undo.cancelEdit(true); } catch (ignored) { /* already rolled back */ }
            return { ok: false, message: 'Revert failed: ' + (error && error.message || error) };
        }
        return {
            ok: true,
            message: 'Restored the state before the last alignment (' + elements.length + ' element(s)).'
        };
    }

    OAT.align = Object.freeze({
        analyze,
        performAlignment,
        revertAlignment,
        captureElement,
        restoreElementFields,
        translateElementFields,
        canTranslate,
        geometrySignature
    });
})(typeof globalThis !== 'undefined' ? globalThis : this);

// ---- src/bench/runtime.js ----
/*
 * Plugin runtime: settings, event wiring, panel lifecycle and the public operation API.
 *
 * The runtime owns every side effect. The panel is presentation only and calls these functions;
 * the pure modules never see Blockbench state; the bench modules never build UI.
 */
(function (global) {
    'use strict';

    const OAT = global.OAT = global.OAT || {};
    const C = OAT.constants;
    const M = OAT.math3;

    const FORWARD_AXES = Object.freeze({
        neg_z: { label: '-Z (Minecraft camera forward)', value: [0, 0, -1] },
        pos_z: { label: '+Z', value: [0, 0, 1] },
        neg_x: { label: '-X', value: [-1, 0, 0] },
        pos_x: { label: '+X', value: [1, 0, 0] },
        neg_y: { label: '-Y', value: [0, -1, 0] },
        pos_y: { label: '+Y', value: [0, 1, 0] }
    });

    const state = {
        loaded: false,
        revision: 0,
        analysis: null,
        message: null,
        previewEnabled: false,
        lastAlignment: null,
        projectKey: null,
        listeners: [],
        panel: null,
        actions: [],
        settings: [],
        timer: null
    };

    function setting(id) {
        return global.settings ? global.settings[id] : null;
    }

    function tolerance() {
        const entry = setting('optic_alignment_tolerance');
        const value = entry ? Number(entry.value) : C.DEFAULT_TOLERANCE;
        return Number.isFinite(value) && value > 0 ? value : C.DEFAULT_TOLERANCE;
    }

    function forwardAxisKey() {
        const entry = setting('optic_alignment_forward_axis');
        const key = entry ? String(entry.value) : 'neg_z';
        return FORWARD_AXES[key] ? key : 'neg_z';
    }

    function forwardAxis() {
        return FORWARD_AXES[forwardAxisKey()].value.slice();
    }

    function analysisOptions() {
        return { tolerance: tolerance(), forwardAxis: forwardAxis() };
    }

    function setMessage(tone, text) {
        state.message = text ? { tone, text } : null;
    }

    function currentProjectKey() {
        return global.Project ? (global.Project.uuid || global.Project.name || null) : null;
    }

    function projectIsOpen() {
        return Boolean(global.Project && global.Outliner);
    }

    function refreshPreview() {
        try {
            OAT.preview.update(state.analysis, state.previewEnabled);
        } catch (error) {
            // A preview failure must never break editing.
            console.warn('[Optic Alignment Tool] preview update failed', error);
        }
    }

    function updatePanel() {
        const panel = state.panel;
        if (!panel) return;
        const apply = () => {
            try {
                if (panel.vue) {
                    panel.vue.revision = state.revision;
                    if (panel.vue.$forceUpdate) panel.vue.$forceUpdate();
                }
            } catch (ignored) { /* panel may be closing */ }
        };
        apply();
        if (typeof setTimeout === 'function') setTimeout(apply, 0);
    }

    /** Recomputes the analysis (and the preview) from the live model. */
    function refresh() {
        if (!state.loaded) return state.analysis;
        const key = currentProjectKey();
        if (state.projectKey !== key) {
            state.projectKey = key;
            state.lastAlignment = null;
            state.analysis = null;
        }
        try {
            state.analysis = OAT.align.analyze(analysisOptions());
        } catch (error) {
            state.analysis = null;
            setMessage('bad', 'Analysis failed: ' + (error && error.message || error));
            console.error('[Optic Alignment Tool] analysis failed', error);
        }
        refreshPreview();
        state.revision++;
        updatePanel();
        return state.analysis;
    }

    function scheduleRefresh() {
        if (!state.loaded) return;
        if (typeof setTimeout !== 'function') {
            refresh();
            return;
        }
        if (state.timer) clearTimeout(state.timer);
        state.timer = setTimeout(() => {
            state.timer = null;
            refresh();
        }, 120);
    }

    function analyzeNow() {
        const report = refresh();
        if (report) setMessage(report.tone, report.message);
        updatePanel();
        return report;
    }

    function alignNow() {
        let result;
        try {
            result = OAT.align.performAlignment(analysisOptions());
        } catch (error) {
            result = { ok: false, message: 'Alignment failed: ' + (error && error.message || error) };
            console.error('[Optic Alignment Tool] alignment failed', error);
        }
        if (result.ok && result.applied > 0 && result.captures) {
            state.lastAlignment = {
                projectUuid: result.projectUuid,
                captures: result.captures,
                roles: result.roles,
                applied: result.applied,
                time: Date.now()
            };
        }
        state.analysis = result.report || state.analysis;
        setMessage(result.ok ? (result.applied ? 'good' : 'neutral') : 'bad', result.message);
        refreshPreview();
        state.revision++;
        updatePanel();
        if (global.Blockbench && global.Blockbench.showQuickMessage) {
            global.Blockbench.showQuickMessage(result.message, result.ok && result.applied ? 2400 : 4200);
        }
        return result;
    }

    function revertNow() {
        if (!state.lastAlignment) {
            const message = 'There is no recorded alignment to revert.';
            setMessage('neutral', message);
            updatePanel();
            return { ok: false, message };
        }
        let result;
        try {
            result = OAT.align.revertAlignment(state.lastAlignment);
        } catch (error) {
            result = { ok: false, message: 'Revert failed: ' + (error && error.message || error) };
        }
        if (result.ok) state.lastAlignment = null;
        setMessage(result.ok ? 'good' : 'bad', result.message);
        refresh();
        if (global.Blockbench && global.Blockbench.showQuickMessage) {
            global.Blockbench.showQuickMessage(result.message, 3200);
        }
        return result;
    }

    function setPreview(enabled) {
        state.previewEnabled = Boolean(enabled);
        refreshPreview();
        state.revision++;
        updatePanel();
        return state.previewEnabled;
    }

    function togglePreview() {
        return setPreview(!state.previewEnabled);
    }

    function openPanel() {
        const panel = state.panel;
        if (!panel) return;
        try {
            if (panel.folded) panel.fold(false);
            if (typeof panel.selectTab === 'function') panel.selectTab();
            if (typeof panel.moveToFront === 'function') panel.moveToFront();
            if (typeof panel.update === 'function') panel.update(true);
        } catch (ignored) { /* panel may not be mounted yet */ }
        refresh();
    }

    function statusText(role) {
        if (!role) return 'Not found';
        if (role.status === 'found') return 'Found';
        if (role.status === 'ambiguous') return 'Ambiguous';
        return 'Not found';
    }

    /** Everything the panel needs, already computed from real measurements. */
    function getView() {
        const analysis = state.analysis;
        const view = {
            revision: state.revision,
            hasProject: projectIsOpen(),
            previewEnabled: state.previewEnabled,
            canAlign: false,
            tone: 'neutral',
            headline: 'Open a Bedrock project to inspect an optic.',
            message: state.message,
            blocking: [],
            warnings: [],
            components: [],
            rows: [],
            axisText: '',
            anchorText: '',
            toleranceText: M.formatNumber(tolerance(), 6),
            forwardAxisText: FORWARD_AXES[forwardAxisKey()].label,
            selectionUsed: false,
            hasLastAlignment: Boolean(state.lastAlignment),
            lastAlignmentText: state.lastAlignment
                ? state.lastAlignment.applied + ' element(s) aligned'
                : '',
            projectName: global.Project ? global.Project.name : ''
        };
        if (!analysis) return view;

        view.canAlign = analysis.canAlign;
        view.tone = analysis.tone;
        view.headline = analysis.message;
        view.blocking = analysis.blocking || [];
        view.warnings = analysis.warnings || [];
        view.selectionUsed = Boolean(analysis.selectionUsed);
        view.axisText = analysis.axis
            ? M.describe(analysis.axis.origin) + '  dir ' + M.describe(analysis.axis.direction)
            : 'not available';
        view.anchorText = analysis.anchor
            ? analysis.anchor.name + ' (' + analysis.anchor.kind + ')'
            : 'not found';

        const roles = analysis.roles || {};
        for (const entry of [['camera', 'Scope Camera'], ['overlay', 'Scope Overlay'],
            ['aperture', 'Aperture'], ['ring', 'Aperture Ring'], ['reticle', 'Reticle']]) {
            const role = roles[entry[0]];
            view.rows.push({
                key: entry[0],
                label: entry[1],
                status: statusText(role),
                ok: Boolean(role && role.status === 'found'),
                name: role && role.name ? role.name : '',
                detail: role && role.reason ? role.reason : ''
            });
        }

        view.components = (analysis.components || []).map(component => ({
            role: component.role,
            label: component.label,
            status: statusText({ status: component.status }),
            name: component.name || '',
            center: component.center ? M.describe(component.center) : '—',
            distance: Number.isFinite(component.distance) ? M.formatNumber(component.distance, 6) : '—',
            aligned: Boolean(component.aligned),
            note: component.note || '',
            sharedWith: component.sharedWith || null,
            vertexCount: component.vertexCount || 0
        }));
        return view;
    }

    // ---- lifecycle -------------------------------------------------------------------

    function registerSettings() {
        const Setting = global.Setting;
        if (!Setting) return;
        const definitions = [
            ['optic_alignment_tolerance', {
                name: 'Optic Alignment: snap tolerance',
                description: 'A component counts as aligned when its measured centre is within this distance of the optical axis (model units).',
                type: 'number',
                value: C.DEFAULT_TOLERANCE,
                min: 0.000001,
                max: 1,
                step: 0.0001,
                category: 'tools',
                onChange() { scheduleRefresh(); }
            }],
            ['optic_alignment_forward_axis', {
                name: 'Optic Alignment: camera forward axis',
                description: 'Local axis of the camera object that points through the scope. Minecraft cameras look along -Z.',
                type: 'select',
                value: 'neg_z',
                category: 'tools',
                options: {
                    neg_z: '-Z (Minecraft camera forward)',
                    pos_z: '+Z',
                    neg_x: '-X',
                    pos_x: '+X',
                    neg_y: '-Y',
                    pos_y: '+Y'
                },
                onChange() { scheduleRefresh(); }
            }],
            ['optic_alignment_preview_on_analysis', {
                name: 'Optic Alignment: show viewport preview',
                description: 'Draw the optical axis and the measured component centres in the viewport.',
                type: 'toggle',
                value: false,
                category: 'tools',
                onChange(value) { setPreview(Boolean(value)); }
            }]
        ];
        for (const [id, options] of definitions) {
            if (setting(id)) continue;
            try {
                state.settings.push(new Setting(id, options));
            } catch (error) {
                console.warn('[Optic Alignment Tool] could not register setting ' + id, error);
            }
        }
    }

    function subscribe() {
        const Blockbench = global.Blockbench;
        if (!Blockbench || typeof Blockbench.on !== 'function') return;
        const events = ['select_project', 'unselect_project', 'finished_edit', 'undo', 'redo',
            'update_selection', 'update_project_settings', 'select_mode'];
        for (const name of events) {
            const listener = Blockbench.on(name, () => scheduleRefresh());
            if (listener && typeof listener.delete === 'function') state.listeners.push(listener);
        }
    }

    function load() {
        if (state.loaded) return;
        state.loaded = true;
        registerSettings();
        const previewSetting = setting('optic_alignment_preview_on_analysis');
        state.previewEnabled = Boolean(previewSetting ? previewSetting.value : false);
        if (OAT.uiPanel && typeof OAT.uiPanel.createPanel === 'function') {
            try {
                state.panel = OAT.uiPanel.createPanel();
            } catch (error) {
                console.error('[Optic Alignment Tool] panel creation failed', error);
                state.panel = null;
            }
        }
        if (OAT.uiMenu && typeof OAT.uiMenu.register === 'function') {
            try {
                state.actions = OAT.uiMenu.register() || [];
            } catch (error) {
                console.error('[Optic Alignment Tool] menu registration failed', error);
                state.actions = [];
            }
        }
        subscribe();
        refresh();
    }

    function unload() {
        state.loaded = false;
        if (state.timer && typeof clearTimeout === 'function') clearTimeout(state.timer);
        state.timer = null;
        for (const listener of state.listeners) {
            try { listener.delete(); } catch (ignored) { /* already removed */ }
        }
        state.listeners = [];
        try { OAT.preview.clear(); } catch (ignored) { /* nothing to clear */ }
        for (const action of state.actions) {
            try { action.delete(); } catch (ignored) { /* already removed */ }
        }
        state.actions = [];
        try {
            if (state.panel) state.panel.delete();
        } catch (ignored) { /* panel already gone */ }
        state.panel = null;
        for (const entry of state.settings) {
            try { if (entry && typeof entry.delete === 'function') entry.delete(); } catch (ignored) { /* already removed */ }
        }
        state.settings = [];
        state.analysis = null;
        state.message = null;
        state.lastAlignment = null;
        state.projectKey = null;
        state.previewEnabled = false;
    }

    OAT.runtime = Object.freeze({
        load,
        unload,
        refresh,
        scheduleRefresh,
        analyzeNow,
        alignNow,
        revertNow,
        setPreview,
        togglePreview,
        openPanel,
        getView,
        analysisOptions,
        forwardAxisKey,
        FORWARD_AXES,
        tolerance,
        state
    });
})(typeof globalThis !== 'undefined' ? globalThis : this);

// ---- src/ui/styles.js ----
/*
 * Panel styling. Registered through Blockbench.addCSS so it is removed with the plugin.
 */
(function (global) {
    'use strict';

    const OAT = global.OAT = global.OAT || {};

    const CSS = `
.oat-panel {
    display: flex;
    flex-direction: column;
    gap: 8px;
    padding: 8px;
    font-size: 12px;
    height: 100%;
    overflow-y: auto;
    box-sizing: border-box;
}
.oat-panel .oat-title { font-weight: 600; font-size: 13px; }
.oat-panel .oat-subtle { opacity: 0.7; }
.oat-panel .oat-status {
    border-radius: 4px;
    padding: 6px 8px;
    background: var(--color-back);
    border-left: 3px solid var(--color-accent);
    line-height: 1.35;
}
.oat-panel .oat-status.good { border-left-color: #3fbf63; }
.oat-panel .oat-status.warn { border-left-color: #d9a13b; }
.oat-panel .oat-status.bad { border-left-color: #d9534f; }
.oat-panel .oat-status.neutral { border-left-color: #7a7a7a; }
.oat-panel .oat-status .oat-message { opacity: 0.8; margin-top: 2px; }
.oat-panel .oat-actions { display: flex; flex-wrap: wrap; gap: 4px; }
.oat-panel .oat-actions button { flex: 1 1 auto; min-width: 92px; }
.oat-panel .oat-section {
    font-weight: 600;
    text-transform: uppercase;
    font-size: 10px;
    letter-spacing: 0.06em;
    opacity: 0.75;
    margin-top: 4px;
}
.oat-panel table.oat-table { width: 100%; border-collapse: collapse; }
.oat-panel table.oat-table th {
    text-align: left;
    font-weight: 600;
    font-size: 10px;
    opacity: 0.7;
    padding: 2px 3px;
    border-bottom: 1px solid var(--color-border, #444);
}
.oat-panel table.oat-table td { padding: 2px 3px; vertical-align: top; }
.oat-panel .oat-mono {
    font-family: var(--font-monospace, monospace);
    font-size: 11px;
    word-break: break-word;
}
.oat-panel .oat-badge {
    display: inline-block;
    padding: 0 5px;
    border-radius: 8px;
    font-size: 10px;
    line-height: 16px;
    background: rgba(255, 255, 255, 0.08);
}
.oat-panel .oat-badge.good { background: rgba(63, 191, 99, 0.25); color: #7ee29a; }
.oat-panel .oat-badge.warn { background: rgba(217, 161, 59, 0.25); color: #f0c274; }
.oat-panel .oat-badge.bad { background: rgba(217, 83, 79, 0.25); color: #ff9b98; }
.oat-panel .oat-note { font-size: 11px; opacity: 0.75; line-height: 1.35; }
.oat-panel .oat-notes { font-size: 11px; opacity: 0.8; display: flex; flex-direction: column; gap: 2px; }
.oat-panel .oat-blocking {
    border-radius: 4px;
    padding: 6px 8px;
    background: rgba(217, 83, 79, 0.12);
    border: 1px solid rgba(217, 83, 79, 0.35);
    line-height: 1.35;
}
.oat-panel .oat-ok { color: #7ee29a; }
.oat-panel .oat-bad { color: #ff9b98; }
`;

    let style = null;

    function install() {
        if (style) return style;
        const Blockbench = global.Blockbench;
        if (!Blockbench || typeof Blockbench.addCSS !== 'function') return null;
        try {
            style = Blockbench.addCSS(CSS);
        } catch (error) {
            console.warn('[Optic Alignment Tool] could not register styles', error);
            style = null;
        }
        return style;
    }

    function remove() {
        if (!style) return;
        try {
            if (typeof style.delete === 'function') style.delete();
        } catch (ignored) { /* already removed */ }
        style = null;
    }

    OAT.uiStyles = Object.freeze({ install, remove, CSS });
})(typeof globalThis !== 'undefined' ? globalThis : this);

// ---- src/ui/panel.js ----
/*
 * The Optic Alignment Tool panel. Presentation only: every number shown comes from
 * OAT.runtime.getView(), which is computed from real measurements by the bench modules.
 */
(function (global) {
    'use strict';

    const OAT = global.OAT = global.OAT || {};
    const C = OAT.constants;

    function createComponent() {
        return {
            data() {
                return { revision: 0 };
            },
            computed: {
                view() {
                    this.revision;
                    return OAT.runtime.getView();
                },
                statusClass() {
                    return 'oat-status ' + (this.view.tone || 'neutral');
                },
                hasNotes() {
                    return this.view.warnings.length > 0
                        || this.view.components.some(component => component.note);
                }
            },
            methods: {
                analyze() {
                    OAT.runtime.analyzeNow();
                    this.revision = OAT.runtime.state.revision;
                },
                align() {
                    OAT.runtime.alignNow();
                    this.revision = OAT.runtime.state.revision;
                },
                revert() {
                    OAT.runtime.revertNow();
                    this.revision = OAT.runtime.state.revision;
                },
                togglePreview() {
                    OAT.runtime.togglePreview();
                    this.revision = OAT.runtime.state.revision;
                },
                refresh() {
                    OAT.runtime.refresh();
                    this.revision = OAT.runtime.state.revision;
                }
            },
            template: `
<div class="oat-panel">
  <div>
    <div class="oat-title">Optic Alignment Tool</div>
    <div class="oat-subtle">{{ view.projectName || 'No project open' }}</div>
  </div>

  <div :class="statusClass">
    <b>{{ view.headline }}</b>
    <div v-if="view.hasProject" class="oat-note">
      Camera axis: {{ view.forwardAxisText }} &middot; tolerance {{ view.toleranceText }}
      <span v-if="view.selectionUsed"> &middot; root limited to the current selection</span>
    </div>
  </div>

  <div class="oat-actions">
    <button @click="analyze" title="Inspect the current model and report alignment">Analyze Optic</button>
    <button @click="align" :disabled="!view.canAlign" title="Align the optical components to the camera axis">Auto Align</button>
    <button @click="togglePreview" :disabled="!view.hasProject" title="Draw the optical axis and component centres in the viewport">
      {{ view.previewEnabled ? 'Hide Preview' : 'Preview' }}
    </button>
    <button @click="revert" :disabled="!view.hasLastAlignment" title="Restore the values recorded before the last alignment">Reset / Revert</button>
  </div>

  <div class="oat-section">Components</div>
  <table class="oat-table">
    <tr v-for="row in view.rows" :key="row.key">
      <td>{{ row.label }}</td>
      <td><span class="oat-badge" :class="row.ok ? 'good' : 'bad'">{{ row.status }}</span></td>
      <td class="oat-note">{{ row.name }}</td>
    </tr>
  </table>

  <div class="oat-section">Alignment errors</div>
  <table class="oat-table" v-if="view.components.length">
    <tr>
      <th>Component</th>
      <th>Centre</th>
      <th>Distance</th>
      <th>State</th>
    </tr>
    <tr v-for="component in view.components" :key="component.role">
      <td>{{ component.label }}<div class="oat-note">{{ component.name }}</div></td>
      <td class="oat-mono">{{ component.center }}</td>
      <td class="oat-mono">{{ component.distance }}</td>
      <td><span class="oat-badge" :class="component.aligned ? 'good' : 'warn'">{{ component.aligned ? 'Aligned' : 'Off axis' }}</span></td>
    </tr>
  </table>
  <div v-else class="oat-note">No component geometry was measured.</div>

  <div class="oat-section">Optical axis</div>
  <div class="oat-mono">{{ view.axisText }}</div>
  <div class="oat-note">Anchor: {{ view.anchorText }}</div>

  <div v-if="view.blocking.length" class="oat-blocking">
    <div v-for="text in view.blocking" :key="text">{{ text }}</div>
  </div>

  <div v-if="hasNotes" class="oat-notes">
    <div v-for="text in view.warnings" :key="text">{{ text }}</div>
    <div v-for="component in view.components" :key="component.role + '-note'">
      <span v-if="component.note">{{ component.label }}: {{ component.note }}</span>
    </div>
  </div>

  <div class="oat-actions">
    <button @click="refresh">Refresh</button>
  </div>
  <div class="oat-note">
    Auto Align writes one undoable edit: Ctrl+Z reverts it. Reset / Revert restores the recorded
    pre-alignment values as a new edit. Geometry, UVs, cube sizes, mesh topology, materials and the
    camera are never modified; only positions/pivots are translated.
  </div>
</div>`
        };
    }

    function createPanel() {
        OAT.uiStyles.install();
        const Panel = global.Panel;
        if (!Panel) throw new Error('Blockbench Panel API is unavailable.');
        return new Panel(C.PANEL_ID, {
            name: C.PLUGIN_TITLE,
            icon: 'center_focus',
            optional: true,
            growable: true,
            resizable: true,
            min_height: 260,
            default_position: {
                slot: 'right_bar',
                height: 540
            },
            component: createComponent()
        });
    }

    OAT.uiPanel = Object.freeze({ createPanel, createComponent });
})(typeof globalThis !== 'undefined' ? globalThis : this);

// ---- src/ui/menu.js ----
/*
 * Menu entries. Blockbench removes plugin actions on unload automatically; the runtime also calls
 * delete() explicitly so a disabled/re-enabled plugin never shows duplicates.
 */
(function (global) {
    'use strict';

    const OAT = global.OAT = global.OAT || {};

    function register() {
        const Action = global.Action;
        const MenuBar = global.MenuBar;
        const actions = [];
        if (!Action || !MenuBar) return actions;

        const hasProject = () => Boolean(global.Project);

        function add(action, path) {
            actions.push(action);
            try {
                MenuBar.addAction(action, path);
            } catch (error) {
                console.warn('[Optic Alignment Tool] could not add menu action', error);
            }
            return action;
        }

        add(new Action('optic_alignment_open_panel', {
            name: 'Optic Alignment Tool',
            description: 'Open the Optic Alignment Tool panel',
            icon: 'center_focus',
            category: 'view',
            click() {
                OAT.runtime.openPanel();
            }
        }), 'view');

        add(new Action('optic_alignment_analyze', {
            name: 'Analyze Optic',
            description: 'Measure the optic components against the camera optical axis',
            icon: 'search',
            category: 'tools',
            condition: hasProject,
            click() {
                OAT.runtime.openPanel();
                OAT.runtime.analyzeNow();
            }
        }), 'tools');

        add(new Action('optic_alignment_align', {
            name: 'Auto Align Optic',
            description: 'Translate the optic components onto the camera optical axis (single undo step)',
            icon: 'align_horizontal_center',
            category: 'tools',
            condition: hasProject,
            click() {
                OAT.runtime.alignNow();
            }
        }), 'tools');

        return actions;
    }

    OAT.uiMenu = Object.freeze({ register });
})(typeof globalThis !== 'undefined' ? globalThis : this);

// ---- src/plugin-main.js ----
/*
 * Plugin entry point.
 *
 * Registration only. All behaviour lives in the modules above; onload starts the runtime and
 * onunload tears down every listener, panel, action, setting and preview object it created.
 */
(function (global) {
    'use strict';

    const OAT = global.OAT;
    if (!OAT) {
        console.error('[Optic Alignment Tool] modules were not loaded before the entry point.');
        return;
    }
    const C = OAT.constants;

    const plugin = global.Plugin || global.BBPlugin;
    if (!plugin || typeof plugin.register !== 'function') {
        console.error('[Optic Alignment Tool] Blockbench plugin API is unavailable.');
        return;
    }

    plugin.register(C.PLUGIN_ID, {
        title: C.PLUGIN_TITLE,
        author: 'ARG Studios',
        description: 'Aligns weapon optic components (camera, overlay, reticle, aperture, aperture ring) to '
            + 'the camera optical axis using measured world-space geometry, with a diagnostic panel and a '
            + 'non-destructive, single-step undo.',
        about: 'Measures the real world-space geometry of the scope camera, overlay, reticle, aperture and '
            + 'aperture ring, then translates the geometry so each measured centre lies on the camera '
            + 'optical axis. Only positions and their pivots are modified: UVs, cube sizes, mesh topology, '
            + 'materials and the camera itself are never touched. Every alignment is one undo step and can '
            + 'also be reverted from the panel.',
        icon: 'center_focus',
        tags: ['Minecraft: Bedrock Edition', 'Utility'],
        version: C.VERSION,
        variant: 'both',
        min_version: C.MIN_VERSION,
        creation_date: '2026-12-06',
        onload() {
            OAT.runtime.load();
        },
        onunload() {
            OAT.runtime.unload();
        },
        oninstall() {
            console.log('[Optic Alignment Tool] installed v' + C.VERSION);
        },
        onuninstall() {
            OAT.runtime.unload();
            console.log('[Optic Alignment Tool] uninstalled');
        }
    });

    if (!global.OpticAlignmentTool) {
        global.OpticAlignmentTool = OAT;
    }
})(typeof globalThis !== 'undefined' ? globalThis : this);
