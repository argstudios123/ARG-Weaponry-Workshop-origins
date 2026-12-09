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
