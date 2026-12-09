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
