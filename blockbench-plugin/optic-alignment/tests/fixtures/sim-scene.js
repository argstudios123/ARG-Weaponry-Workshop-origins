/*
 * Pure scene simulator used by the geometry tests.
 *
 * It reproduces the two properties of Blockbench's 5.2.x transform model that the alignment
 * depends on (both verified in the application source, see docs/API-RESEARCH.md):
 *
 *   1. Coordinates and pivots are absolute model coordinates; each node stores a local position
 *      that already has its parent pivot subtracted, so the world position of a node is the
 *      composition of the parent chain.
 *   2. A rigid translation of an element is `position += delta` with its local geometry untouched
 *      (a Cube shifts from/to/origin together, a Mesh shifts origin only), which yields exactly
 *      `world += parentWorldRotation * delta` regardless of the element's own rotation.
 */
(function (global) {
    'use strict';

    const OAT = global.OAT;
    const M = OAT.math3;

    function createScene() {
        return { nodes: Object.create(null), order: [] };
    }

    function addGroup(scene, id, parentId, position, quaternion) {
        scene.nodes[id] = {
            id,
            parentId: parentId || null,
            isGroup: true,
            position: position || [0, 0, 0],
            quaternion: quaternion || M.quatIdentity()
        };
        scene.order.push(id);
        return scene.nodes[id];
    }

    /** Cube: `pivot` is the element origin, `rotation` its own quaternion, from/to the box. */
    function addCube(scene, id, parentId, options) {
        const opts = options || {};
        scene.nodes[id] = {
            id,
            parentId: parentId || null,
            isGroup: false,
            kind: 'cube',
            position: (opts.pivot || [0, 0, 0]).slice(),
            quaternion: opts.rotation || M.quatIdentity(),
            from: (opts.from || [0, 0, 0]).slice(),
            to: (opts.to || [0, 0, 0]).slice(),
            pivot: (opts.pivot || [0, 0, 0]).slice(),
            faces: opts.faces || { north: { uv: [0, 0, 1, 1] } },
            uv: opts.uv || [0, 0]
        };
        scene.order.push(id);
        return scene.nodes[id];
    }

    /** Mesh: vertices are stored relative to the element origin, like Blockbench meshes. */
    function addMesh(scene, id, parentId, options) {
        const opts = options || {};
        scene.nodes[id] = {
            id,
            parentId: parentId || null,
            isGroup: false,
            kind: 'mesh',
            position: (opts.origin || [0, 0, 0]).slice(),
            quaternion: opts.rotation || M.quatIdentity(),
            vertices: (opts.vertices || []).map(vertex => vertex.slice()),
            faces: opts.faces || [{ vertices: [0, 1, 2] }]
        };
        scene.order.push(id);
        return scene.nodes[id];
    }

    function worldTransform(scene, id) {
        const node = scene.nodes[id];
        if (!node) return M.transformIdentity();
        const local = { position: node.position, quaternion: node.quaternion };
        return node.parentId && scene.nodes[node.parentId]
            ? M.transformCompose(worldTransform(scene, node.parentId), local)
            : local;
    }

    function parentWorldTransform(scene, id) {
        const node = scene.nodes[id];
        if (!node || !node.parentId || !scene.nodes[node.parentId]) return M.transformIdentity();
        return worldTransform(scene, node.parentId);
    }

    function descendants(scene, id, includeSelf) {
        const result = includeSelf ? [id] : [];
        for (const key of scene.order) {
            let parent = scene.nodes[key].parentId;
            while (parent) {
                if (parent === id) {
                    if (key !== id) result.push(key);
                    break;
                }
                parent = scene.nodes[parent] ? scene.nodes[parent].parentId : null;
            }
        }
        return result;
    }

    function localVertices(node) {
        if (node.kind === 'cube') {
            const from = node.from;
            const to = node.to;
            const pivot = node.pivot;
            const corners = [
                [to[0], to[1], to[2]], [to[0], to[1], from[2]], [to[0], from[1], to[2]],
                [to[0], from[1], from[2]], [from[0], to[1], from[2]], [from[0], to[1], to[2]],
                [from[0], from[1], from[2]], [from[0], from[1], to[2]]
            ];
            return corners.map(corner => M.sub(corner, pivot));
        }
        return node.vertices.map(vertex => vertex.slice());
    }

    function worldVertices(scene, id) {
        const node = scene.nodes[id];
        if (!node || node.isGroup) return [];
        const world = worldTransform(scene, id);
        return localVertices(node).map(vertex => M.transformApply(world, vertex));
    }

    function componentWorldVertices(scene, ids) {
        const output = [];
        for (const id of ids) {
            const node = scene.nodes[id];
            if (!node) continue;
            if (node.isGroup) {
                for (const childId of descendants(scene, id, false)) {
                    output.push(...worldVertices(scene, childId));
                }
            } else {
                output.push(...worldVertices(scene, id));
            }
        }
        return output;
    }

    function componentCenter(scene, ids) {
        const bounds = OAT.geometry.bounds(componentWorldVertices(scene, ids));
        return bounds ? bounds.center : null;
    }

    /** Applies a world-space delta exactly like src/bench/align.js does. */
    function translateElement(scene, id, worldDelta) {
        const node = scene.nodes[id];
        const parentWorld = parentWorldTransform(scene, id);
        const localDelta = M.transformInverseVector(parentWorld, worldDelta);
        node.position = M.add(node.position, localDelta);
        if (node.kind === 'cube') {
            node.from = M.add(node.from, localDelta);
            node.to = M.add(node.to, localDelta);
            node.pivot = M.add(node.pivot, localDelta);
        }
        return localDelta;
    }

    function shift(scene, id, offset) {
        const node = scene.nodes[id];
        node.position = M.add(node.position, offset);
        if (node.kind === 'cube') {
            node.from = M.add(node.from, offset);
            node.to = M.add(node.to, offset);
            node.pivot = M.add(node.pivot, offset);
        }
    }

    function clone(scene) {
        return JSON.parse(JSON.stringify(scene));
    }

    global.OAT_SIM = {
        createScene, addGroup, addCube, addMesh,
        worldTransform, parentWorldTransform, descendants,
        localVertices, worldVertices, componentWorldVertices, componentCenter,
        translateElement, shift, clone
    };
})(typeof globalThis !== 'undefined' ? globalThis : this);
