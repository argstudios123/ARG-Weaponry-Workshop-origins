/*
 * Pure test suite (no Blockbench, no DOM).
 *
 * Runs in Node (tools/run-pure-tests.js) and inside Blockbench through the live harness, so the
 * same assertions cover the shipped bundle in the real JavaScript engine.
 *
 * Every test returns a value that documents what was checked; failures throw.
 */
(function (global) {
    'use strict';

    const results = [];

    function test(name, fn) {
        try {
            const value = fn();
            results.push({ name, ok: true, value: value === undefined ? null : value });
        } catch (error) {
            results.push({ name, ok: false, error: String(error && error.stack || error) });
        }
    }

    function assert(condition, message) {
        if (!condition) throw new Error(message || 'Assertion failed');
    }

    function near(actual, expected, tolerance, message) {
        const limit = tolerance === undefined ? 1e-9 : tolerance;
        if (typeof actual !== 'number' || !Number.isFinite(actual) || Math.abs(actual - expected) > limit) {
            throw new Error((message || 'Number differs') + ': expected ~' + expected + ', got ' + actual);
        }
    }

    function vecNear(actual, expected, tolerance, message) {
        assert(Array.isArray(actual) && actual.length === 3, (message || 'Vector') + ': not a vector');
        near(actual[0], expected[0], tolerance, (message || 'Vector') + ' x');
        near(actual[1], expected[1], tolerance, (message || 'Vector') + ' y');
        near(actual[2], expected[2], tolerance, (message || 'Vector') + ' z');
    }

    function run(V) {
        const OAT = V.OAT;
        const M = OAT.math3;
        const G = OAT.geometry;
        const OPT = OAT.optics;
        const ROLES = OAT.roles;
        const OWN = OAT.ownership;
        const FIX = V.OAT_FIXTURES;
        const SIM = V.OAT_SIM;
        const C = OAT.constants;

        results.length = 0;

        // ---- math ---------------------------------------------------------------------
        test('quaternion rotation matches the right-handed convention', () => {
            const q = M.quatFromAxisAngle([0, 1, 0], Math.PI / 2);
            vecNear(M.quatRotate(q, [1, 0, 0]), [0, 0, -1], 1e-12, 'Y90 x');
            vecNear(M.quatRotate(q, [0, 0, -1]), [-1, 0, 0], 1e-12, 'Y90 -z');
            vecNear(M.quatRotate(M.quatConjugate(q), [0, 0, -1]), [1, 0, 0], 1e-12, 'inverse');
            const combined = M.quatMultiply(M.quatFromAxisAngle([0, 0, 1], Math.PI / 2),
                M.quatFromAxisAngle([1, 0, 0], Math.PI / 2));
            // (Rz90 * Rx90) applies Rx90 first: [0,1,0] -> [0,0,1]; Rz90 leaves +Z unchanged.
            vecNear(M.quatRotate(combined, [0, 1, 0]), [0, 0, 1], 1e-12, 'composed');
            return 'Y90 and composed rotations exact';
        });

        test('nested transform composition equals explicit application', () => {
            const parent = { position: [2, -3, 4], quaternion: M.quatFromAxisAngle([0, 1, 0], 0.7) };
            const child = { position: [1, 2, 3], quaternion: M.quatFromAxisAngle([1, 0, 0], -0.4) };
            const composed = M.transformCompose(parent, child);
            const manual = M.add(parent.position,
                M.quatRotate(parent.quaternion, M.add(child.position, M.quatRotate(child.quaternion, [5, 6, 7]))));
            vecNear(M.transformApply(composed, [5, 6, 7]), manual, 1e-12, 'composed point');
            vecNear(M.transformInverseVector(parent, M.quatRotate(parent.quaternion, [3, 4, 5])), [3, 4, 5],
                1e-12, 'inverse vector');
            return 'composition and inverse are consistent';
        });

        test('bounds and centroid use real vertices', () => {
            const points = [[0, 0, 0], [2, 4, 6], [1, 1, 1]];
            const bounds = G.bounds(points);
            vecNear(bounds.center, [1, 2, 3], 1e-12, 'bounds center');
            vecNear(bounds.size, [2, 4, 6], 1e-12, 'bounds size');
            near(bounds.count, 3, 0, 'count');
            assert(G.bounds([]) === null, 'empty bounds must be null');
            return 'centroid ' + M.describe(G.centroid(points));
        });

        test('axis projection keeps the axial component and removes the perpendicular one', () => {
            const axis = G.makeAxis([0, 0, 0], [0, 0, -1]);
            const projection = G.projectOnAxis([3, 4, 10], axis);
            near(projection.along, -10, 1e-12, 'along');
            near(projection.distance, 5, 1e-12, 'distance');
            vecNear(projection.perpendicular, [3, 4, 0], 1e-12, 'perpendicular');
            vecNear(projection.onAxis, [0, 0, 10], 1e-12, 'on axis');
            const tilted = G.makeAxis([1, 2, 3], [1, 1, 0]);
            near(M.length(tilted.direction), 1, 1e-12, 'axis normalized');
            return 'distance = 5 at [3,4,10]';
        });

        test('planner computes the exact perpendicular correction', () => {
            const axis = G.makeAxis([0, 0, 0], [0, 0, -1]);
            const plan = OPT.planTranslation([3, 4, 10], axis, C.DEFAULT_TOLERANCE);
            assert(plan.ok, 'plan must succeed');
            vecNear(plan.correction, [-3, -4, 0], 1e-12, 'correction');
            near(plan.distance, 5, 1e-12, 'distance');
            assert(plan.aligned === false, 'not aligned');
            assert(plan.actionable === true, 'actionable');
            const verify = OPT.verifyTranslation([3, 4, 10], plan.correction, plan.along, axis, 1e-9);
            assert(verify.ok, 'verification must pass');
            near(verify.axialDrift, 0, 1e-12, 'axial drift');
            return 'correction ' + M.describe(plan.correction);
        });

        test('planner reports an on-axis component as aligned and not actionable', () => {
            const axis = G.makeAxis([0, 1.5, -4], [0, 0, -1]);
            const plan = OPT.planTranslation([0, 1.5, 12], axis, C.DEFAULT_TOLERANCE);
            assert(plan.aligned, 'on-axis centre is aligned');
            assert(!plan.actionable, 'no movement is required');
            near(M.maxAbs(plan.correction), 0, 1e-12, 'zero correction');
            return 'aligned with zero correction';
        });

        // ---- simulated scene -------------------------------------------------------------
        function buildScopeScene() {
            const scene = SIM.createScene();
            const yaw = M.quatFromAxisAngle([0, 1, 0], 35 * Math.PI / 180);
            const tilt = M.quatFromAxisAngle([1, 0, 0], 20 * Math.PI / 180);
            SIM.addGroup(scene, 'root', null, [0, 0, 0], yaw);
            SIM.addGroup(scene, 'optic', 'root', [0, 6, 2], tilt);
            SIM.addCube(scene, 'overlay_cube', 'optic', {
                pivot: [2.5, 6.5, 4],
                from: [0.5, 5.5, 3.75],
                to: [2.5, 7.5, 4.25],
                rotation: M.quatFromAxisAngle([0, 0, 1], 45 * Math.PI / 180)
            });
            SIM.addMesh(scene, 'aperture', 'optic', {
                origin: [-1, 5.25, 7],
                vertices: [[-2, 4.5, 7.25], [0, 5.5, 7.25], [0, 4.5, 6.75], [-2, 5.5, 6.75]]
            });
            SIM.addGroup(scene, 'ring', 'optic', [1.4, 6.6, 6.2],
                M.quatFromAxisAngle([0, 1, 0], -90 * Math.PI / 180));
            SIM.addCube(scene, 'ring_a', 'ring', {
                pivot: [13, 6.5, 6.2],
                from: [0.9, 7.4, 5.8],
                to: [1.4, 7.6, 6.6],
                rotation: M.quatFromAxisAngle([1, 0, 0], -45 * Math.PI / 180)
            });
            SIM.addCube(scene, 'ring_b', 'ring', {
                pivot: [13, 6.5, 6.2],
                from: [0.9, 5.4, 5.8],
                to: [1.4, 5.6, 6.6],
                rotation: M.quatFromAxisAngle([1, 0, 0], 45 * Math.PI / 180)
            });
            SIM.addGroup(scene, 'views', 'root', [0, 0, 8], null);
            SIM.addGroup(scene, 'scope_view', 'views', [0, 6, 8], null);
            const view = SIM.worldTransform(scene, 'scope_view');
            const axis = G.makeAxis(view.position, M.quatRotate(view.quaternion, [0, 0, -1]));
            return { scene, axis };
        }

        function centreOf(scene, ids) {
            return SIM.componentCenter(scene, ids);
        }

        function sameScene(actual, expected, tolerance, label) {
            assert(actual.order.length === expected.order.length, label + ': node count');
            for (const id of expected.order) {
                const left = actual.nodes[id];
                const right = expected.nodes[id];
                assert(left && right, label + ': node ' + id);
                vecNear(left.position, right.position, tolerance, label + ' ' + id + ' position');
                assert(JSON.stringify(left.quaternion) === JSON.stringify(right.quaternion),
                    label + ' ' + id + ' rotation');
                assert(JSON.stringify(left.faces) === JSON.stringify(right.faces), label + ' ' + id + ' faces');
                if (right.kind === 'cube') {
                    vecNear(left.from, right.from, tolerance, label + ' ' + id + ' from');
                    vecNear(left.to, right.to, tolerance, label + ' ' + id + ' to');
                    vecNear(left.pivot, right.pivot, tolerance, label + ' ' + id + ' pivot');
                }
                if (right.kind === 'mesh') {
                    assert(left.vertices.length === right.vertices.length, label + ' ' + id + ' vertex count');
                    left.vertices.forEach((vertex, index) =>
                        vecNear(vertex, right.vertices[index], tolerance, label + ' ' + id + ' v' + index));
                }
            }
        }

        test('translation through a rotated parent chain lands on the axis', () => {
            const { scene, axis } = buildScopeScene();
            const before = {
                overlay: centreOf(scene, ['overlay_cube']),
                aperture: centreOf(scene, ['aperture']),
                ring: centreOf(scene, ['ring'])
            };
            const cubeBefore = SIM.clone(scene).nodes.overlay_cube;
            const meshBefore = SIM.clone(scene).nodes.aperture;
            const corrections = {};

            for (const id of ['overlay_cube', 'aperture', 'ring']) {
                const plan = OPT.planTranslation(centreOf(scene, [id]), axis, 1e-9);
                assert(plan.actionable, 'component ' + id + ' must need a correction');
                corrections[id] = plan.correction;
                SIM.translateElement(scene, id, plan.correction);
            }

            const after = {
                overlay: centreOf(scene, ['overlay_cube']),
                aperture: centreOf(scene, ['aperture']),
                ring: centreOf(scene, ['ring'])
            };
            for (const key of ['overlay', 'aperture', 'ring']) {
                near(G.axisDistance(after[key], axis), 0, 1e-9, key + ' residual');
                near(G.projectOnAxis(after[key], axis).along, G.projectOnAxis(before[key], axis).along,
                    1e-9, key + ' depth preserved');
            }

            // Rigid translation: the measured centre must move by exactly the planned delta.
            vecNear(after.aperture, M.add(before.aperture, corrections.aperture), 1e-9,
                'aperture moved rigidly');
            vecNear(after.overlay, M.add(before.overlay, corrections.overlay_cube), 1e-9,
                'overlay moved rigidly');

            const cubeAfter = scene.nodes.overlay_cube;
            vecNear(M.sub(cubeAfter.to, cubeAfter.from), M.sub(cubeBefore.to, cubeBefore.from),
                1e-12, 'cube dimensions preserved');
            near(M.distance(cubeAfter.from, cubeAfter.pivot), M.distance(cubeBefore.from, cubeBefore.pivot),
                1e-12, 'cube pivot offset preserved');
            assert(JSON.stringify(scene.nodes.aperture.vertices) === JSON.stringify(meshBefore.vertices),
                'mesh vertices must not change');
            return 'residual ' + M.formatNumber(G.axisDistance(after.ring, axis), 12)
                + ', depth and dimensions preserved';
        });

        test('repeated alignment is a no-op and never accumulates drift', () => {
            const { scene, axis } = buildScopeScene();
            const targets = ['overlay_cube', 'aperture', 'ring'];
            for (const id of targets) {
                const plan = OPT.planTranslation(centreOf(scene, [id]), axis, 1e-9);
                SIM.translateElement(scene, id, plan.correction);
            }
            const settled = SIM.clone(scene);
            const second = targets.map(id => OPT.planTranslation(centreOf(scene, [id]), axis, 1e-9));
            for (const plan of second) {
                assert(!plan.actionable, 'a second pass must not find work: ' + M.describe(plan.correction));
                assert(plan.aligned, 'a second pass must report aligned');
            }
            for (const id of targets) {
                assert(JSON.stringify(scene.nodes[id]) === JSON.stringify(settled.nodes[id]),
                    'second pass must not modify ' + id);
            }
            return 'second pass corrections are ' + M.describe(second[0].correction) + ' and no node changed';
        });

        test('cube rotation about a remote pivot is measured from rotated vertices', () => {
            const scene = SIM.createScene();
            SIM.addGroup(scene, 'g', null, [0, 0, 0], null);
            SIM.addCube(scene, 'c', 'g', {
                pivot: [10, 0, 0],
                from: [-1, 0, -1],
                to: [1, 2, 1],
                rotation: M.quatFromAxisAngle([1, 0, 0], Math.PI / 2)
            });
            const measured = SIM.componentCenter(scene, ['c']);
            // Analytic answer: pivot + Rx(90) * (box centre - pivot); box centre is [0, 1, 0].
            const expected = M.add([10, 0, 0], M.quatRotate(M.quatFromAxisAngle([1, 0, 0], Math.PI / 2),
                M.sub([0, 1, 0], [10, 0, 0])));
            vecNear(measured, expected, 1e-12, 'rotated box centre');
            vecNear(measured, [0, 0, 1], 1e-12, 'analytic centre');
            return 'remote-pivot rotated cube centre = ' + M.describe(measured);
        });

        test('alignment touches translations only, never UVs, faces or topology', () => {
            const { scene, axis } = buildScopeScene();
            const before = {
                cubeFaces: JSON.stringify(scene.nodes.overlay_cube.faces),
                cubeUv: JSON.stringify(scene.nodes.overlay_cube.uv),
                meshFaces: JSON.stringify(scene.nodes.aperture.faces),
                meshVertexCount: scene.nodes.aperture.vertices.length,
                ringFaces: JSON.stringify(scene.nodes.ring_a.faces)
            };
            for (const id of ['overlay_cube', 'aperture', 'ring']) {
                SIM.translateElement(scene, id, OPT.planTranslation(centreOf(scene, [id]), axis, 1e-9).correction);
            }
            assert(JSON.stringify(scene.nodes.overlay_cube.faces) === before.cubeFaces, 'cube faces unchanged');
            assert(JSON.stringify(scene.nodes.overlay_cube.uv) === before.cubeUv, 'cube uv unchanged');
            assert(JSON.stringify(scene.nodes.aperture.faces) === before.meshFaces, 'mesh faces unchanged');
            assert(scene.nodes.aperture.vertices.length === before.meshVertexCount, 'mesh topology unchanged');
            assert(JSON.stringify(scene.nodes.ring_a.faces) === before.ringFaces, 'ring faces unchanged');
            return 'faces, UVs and topology identical after alignment';
        });

        test('a recorded snapshot restores the exact pre-alignment state', () => {
            const { scene, axis } = buildScopeScene();
            const snapshot = SIM.clone(scene);
            const deltas = [];
            for (const id of ['overlay_cube', 'aperture', 'ring']) {
                const plan = OPT.planTranslation(centreOf(scene, [id]), axis, 1e-9);
                deltas.push([id, SIM.translateElement(scene, id, plan.correction)]);
            }
            for (const [id, delta] of deltas) {
                const node = scene.nodes[id];
                node.position = M.sub(node.position, delta);
                if (node.kind === 'cube') {
                    node.from = M.sub(node.from, delta);
                    node.to = M.sub(node.to, delta);
                    node.pivot = M.sub(node.pivot, delta);
                }
            }
            sameScene(scene, snapshot, 1e-12, 'revert');
            return 'all element fields restored within 1e-12';
        });

        // ---- role resolution -------------------------------------------------------------
        test('representative hierarchy: every role is found', () => {
            const fixture = FIX.representativeScope();
            const result = ROLES.resolveAlignmentRoles(fixture);
            assert(result.ok, 'alignment must be allowed: ' + result.blocking.join(' | '));
            assert(result.roles.camera.status === 'found', 'camera found');
            assert(result.roles.camera.kind === 'camera-element', 'camera element kind');
            assert(result.roles.view.name === 'scope_view', 'scope view resolved');
            assert(result.roles.overlay.name === 'scope_overlay', 'overlay resolved');
            assert(result.roles.aperture.name === 'scope_aperture', 'aperture resolved');
            assert(result.roles.ring.name === 'scope_aperture_ring', 'ring resolved');
            assert(result.roles.reticle.status === 'found', 'reticle found');
            assert(result.roles.reticle.via === 'overlay-geometry', 'reticle falls back to the overlay geometry');
            assert(result.roles.reticle.id === 'overlay_cube', 'reticle is the overlay cube');
            assert(result.roles.root.name === 'sassy_scope', 'optic root resolved');
            return 'root=' + result.roles.root.name + ', reticle via overlay-geometry';
        });

        test('view bone without a camera child defines the axis itself', () => {
            const result = ROLES.resolveAlignmentRoles(FIX.viewBoneOnly());
            assert(result.ok, 'alignment allowed: ' + result.blocking.join(' | '));
            assert(result.roles.camera.kind === 'view-group', 'camera kind is the view bone');
            assert(result.roles.camera.name === 'scope_view', 'axis anchor is scope_view');
            assert(result.warnings.some(text => text.includes('optical axis is derived')), 'warning is reported');
            return 'axis anchor = view bone';
        });

        test('a bone named camera is used as the camera anchor', () => {
            const result = ROLES.resolveAlignmentRoles(FIX.cameraBone());
            assert(result.ok, 'alignment allowed: ' + result.blocking.join(' | '));
            assert(result.roles.camera.kind === 'camera-group', 'camera kind = camera-group');
            assert(result.roles.camera.name === 'camera', 'camera bone resolved');
            assert(result.roles.reticle.via === 'overlay-geometry', 'reticle via overlay geometry');
            return 'camera bone resolved';
        });

        test('dedicated reticle geometry inside the overlay hierarchy is preferred', () => {
            const result = ROLES.resolveAlignmentRoles(FIX.dedicatedReticle());
            assert(result.ok, 'alignment allowed: ' + result.blocking.join(' | '));
            assert(result.roles.reticle.via === 'dedicated', 'dedicated reticle');
            assert(result.roles.reticle.name === 'scope_reticle', 'reticle bone resolved');
            assert(result.roles.overlay.name === 'scope_overlay', 'overlay still resolved separately');
            return 'dedicated reticle = ' + result.roles.reticle.name;
        });

        test('ambiguous reticle blocks the operation instead of guessing', () => {
            const result = ROLES.resolveAlignmentRoles(FIX.ambiguousReticle());
            assert(!result.ok, 'alignment must be blocked');
            assert(result.roles.reticle.status === 'ambiguous', 'reticle ambiguous');
            assert(result.blocking.some(text => text.includes('Reticle is ambiguous')), 'blocking message');
            return result.roles.reticle.reason;
        });

        test('duplicate overlay names make the role ambiguous', () => {
            const result = ROLES.resolveAlignmentRoles(FIX.duplicateOverlay());
            assert(!result.ok, 'alignment must be blocked');
            assert(result.roles.overlay.status === 'ambiguous', 'overlay ambiguous');
            return 'candidates: ' + (result.roles.overlay.candidates || []).join(', ');
        });

        test('a model without optics fails gracefully with reasons', () => {
            const result = ROLES.resolveAlignmentRoles(FIX.noOptic());
            assert(!result.ok, 'alignment must be blocked');
            assert(result.roles.camera.status === 'missing', 'camera missing');
            assert(result.roles.overlay.status === 'missing', 'overlay missing');
            assert(result.blocking.length >= 2, 'explains what was missing');
            return result.blocking[0];
        });

        test('a selection narrows the optic root to the selected scope', () => {
            const fixture = FIX.selectedOptic();
            const selectedIds = fixture.nodes.filter(entry => entry.selected).map(entry => entry.id);
            const result = ROLES.resolveAlignmentRoles(fixture, { selectedIds });
            assert(result.ok, 'alignment allowed: ' + result.blocking.join(' | '));
            assert(result.roles.root.name === 'sassy_scope', 'root is the selected scope');
            assert(result.roles.root.fromSelection === true, 'root came from the selection');
            assert(result.roles.overlay.name === 'scope_overlay', 'overlay still resolved');
            return 'root from selection = ' + result.roles.root.name;
        });

        // ---- geometry ownership ----------------------------------------------------------
        test('reticle geometry inside the overlay is owned once, by the reticle', () => {
            const fixture = FIX.dedicatedReticle();
            const result = ROLES.resolveAlignmentRoles(fixture);
            const ownership = OWN.assignGeometry(fixture.nodes, result.roles);
            assert(ownership.ownership.reticle.includes('reticle_geo'), 'reticle owns its geometry');
            assert(ownership.ownership.overlay.includes('lens'), 'overlay keeps the lens');
            assert(!ownership.ownership.overlay.includes('reticle_geo'), 'overlay excludes the reticle');
            const overlap = ownership.ownership.reticle.filter(id => ownership.ownership.overlay.includes(id));
            assert(overlap.length === 0, 'no element is owned twice');
            return 'reticle=' + ownership.ownership.reticle.join(',')
                + ' overlay=' + ownership.ownership.overlay.join(',');
        });

        test('overlay and reticle sharing one element are assigned to the reticle only', () => {
            const fixture = FIX.representativeScope();
            const result = ROLES.resolveAlignmentRoles(fixture);
            const ownership = OWN.assignGeometry(fixture.nodes, result.roles);
            assert(ownership.ownership.reticle.includes('overlay_cube'), 'reticle owns the shared cube');
            assert(ownership.ownership.overlay.length === 0, 'overlay has no exclusive geometry');
            assert(ownership.conflicts.length === 1, 'the shared element is reported as a conflict');
            assert(ownership.conflicts[0].owner === 'reticle', 'first owner wins');
            return 'shared element owned by reticle';
        });

        test('ownership validation reports roles without exclusive geometry', () => {
            const fixture = FIX.representativeScope();
            const result = ROLES.resolveAlignmentRoles(fixture);
            const ownership = OWN.assignGeometry(fixture.nodes, result.roles);
            const validation = OWN.validateOwnership(ownership.ownership, ['reticle', 'overlay']);
            assert(!validation.ok, 'overlay has no exclusive geometry here');
            assert(validation.missing.includes('overlay'), 'overlay reported missing');
            return 'missing: ' + validation.missing.join(',');
        });

        return results;
    }

    global.OAT_PURE_TESTS = { run };
})(typeof globalThis !== 'undefined' ? globalThis : this);
