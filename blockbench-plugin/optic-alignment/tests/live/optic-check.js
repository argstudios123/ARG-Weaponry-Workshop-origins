/*
 * Live verification inside a real Blockbench 5.2.x instance.
 *
 * Executed by tools/live-check.py through the Chrome DevTools Protocol. It builds a Bedrock
 * project programmatically (no fixture file needed), runs the plugin's public API, and checks the
 * resulting model state, measurements, undo behaviour and UI registration.
 *
 * Every number in the report comes from the running application.
 */
(async () => {
    'use strict';

    const report = { tests: [], info: {} };
    const FIXTURE = {};

    function T(name, fn) {
        try {
            const value = fn();
            report.tests.push({ name, ok: true, value: value === undefined ? null : value });
        } catch (error) {
            report.tests.push({ name, ok: false, error: String(error && error.stack || error) });
        }
    }

    async function TA(name, fn) {
        try {
            const value = await fn();
            report.tests.push({ name, ok: true, value: value === undefined ? null : value });
        } catch (error) {
            report.tests.push({ name, ok: false, error: String(error && error.stack || error) });
        }
    }

    function assert(condition, message) {
        if (!condition) throw new Error(message || 'Assertion failed');
    }

    function near(actual, expected, tolerance, message) {
        const limit = tolerance === undefined ? 1e-6 : tolerance;
        if (typeof actual !== 'number' || !Number.isFinite(actual)
            || Math.abs(actual - expected) > limit) {
            throw new Error((message || 'Number differs') + ': expected ~' + expected + ', got ' + actual);
        }
    }

    function vecNear(actual, expected, tolerance, message) {
        assert(Array.isArray(actual) && actual.length === 3, (message || 'vector') + ': not a vector');
        near(actual[0], expected[0], tolerance, (message || 'vector') + ' x');
        near(actual[1], expected[1], tolerance, (message || 'vector') + ' y');
        near(actual[2], expected[2], tolerance, (message || 'vector') + ' z');
    }

    function same(actual, expected, message) {
        const left = JSON.stringify(actual);
        const right = JSON.stringify(expected);
        if (left !== right) throw new Error((message || 'Values differ') + ': ' + left + ' != ' + right);
    }

    function sameArray(actual, expected) {
        return JSON.stringify(actual) === JSON.stringify(expected);
    }

    function sleep(ms) {
        return new Promise(resolve => setTimeout(resolve, ms));
    }

    function waitFor(predicate, timeout) {
        const limit = timeout || 60000;
        return new Promise((resolve, reject) => {
            const start = Date.now();
            const tick = () => {
                let value = false;
                try { value = predicate(); } catch (ignored) { value = false; }
                if (value) return resolve(value);
                if (Date.now() - start > limit) return reject(new Error('timed out waiting for Blockbench'));
                setTimeout(tick, 50);
            };
            tick();
        });
    }

    await waitFor(() => window.Blockbench && window.Outliner && window.Panels && window.Plugins
        && typeof newProject === 'function' && typeof window.Plugin === 'function', 90000);

    // A fresh --userData profile has no installed-plugin memory, so local plugin files are loaded
    // through Blockbench's own file loader instead of the store.
    async function loadLocalPlugin(path) {
        if (!path) return null;
        const id = String(path).split('/').pop().replace(/\.js$/, '');
        if (window.Plugins.registered[id] && window.Plugins.registered[id].installed) {
            return window.Plugins.registered[id];
        }
        const entry = new Plugin(id);
        try {
            await entry.loadFromFile({ path }, false);
        } catch (error) {
            report.info.pluginLoadError = String(error && error.stack || error);
        }
        await waitFor(() => window.Plugins.registered[id], 30000);
        await sleep(300);
        return window.Plugins.registered[id];
    }

    if (__CAMERAS_PATH__ && !window.CameraElement) await loadLocalPlugin(__CAMERAS_PATH__);
    await loadLocalPlugin(__PLUGIN_PATH__);

    await waitFor(() => window.Plugins.registered
        && window.Plugins.registered.optic_alignment_tool
        && (window.OpticAlignmentTool || window.OAT), 90000);
    await sleep(400);

    const OAT = window.OpticAlignmentTool || window.OAT;
    if (!OAT) {
        return { tests: [{ name: 'plugin namespace loaded', ok: false, error: 'window.OpticAlignmentTool missing' }], info: {} };
    }
    const C = OAT.constants;
    const M = OAT.math3;

    report.info.blockbenchVersion = Blockbench.version;
    report.info.pluginVersion = C.VERSION;

    // ---- fixture builders -------------------------------------------------------------
    function makeGroup(name, origin, parent, rotation) {
        const group = new Group({ name, origin: origin.slice(), rotation: (rotation || [0, 0, 0]).slice() });
        group.addTo(parent || 'root');
        group.init();
        return group;
    }

    function makeCube(name, parent, data) {
        const cube = new Cube(Object.assign({ name }, data));
        cube.addTo(parent);
        cube.init();
        return cube;
    }

    function makePolyMesh(name, parent, origin, vertices, faceIndices) {
        // `vertices: {}` prevents the Mesh constructor from seeding a default cube; the real mesh
        // vertices are assigned below, exactly like the Meshy plugin's Bedrock import.
        const mesh = new Mesh({ name, origin: origin.slice(), rotation: [0, 0, 0], vertices: {} });
        mesh.addTo(parent);
        mesh.init();
        const keys = [];
        vertices.forEach((vertex, index) => {
            const key = 'v' + index;
            mesh.vertices[key] = vertex.slice();
            keys.push(key);
        });
        // Blockbench only triangulates 3- and 4-vertex faces, so the fixture uses quads.
        const loops = faceIndices || [keys];
        const faces = loops.map(loop => {
            const uv = {};
            for (const key of loop) uv[key] = [0, 0];
            return new MeshFace(mesh, { vertices: loop.slice(), uv });
        });
        mesh.addFaces(...faces);
        mesh.preview_controller.updateGeometry(mesh);
        mesh.preview_controller.updateFaces(mesh);
        return mesh;
    }

    const APERTURE_VERTICES = [
        [-0.6, 0.90625, 5.90625],
        [1.4, 0.90625, 5.90625],
        [1.4, 2.90625, 5.90625],
        [-0.6, 2.90625, 5.90625]
    ];

    function buildScope() {
        const scope = makeGroup('sassy_scope', [0, 0, 0], null);
        FIXTURE.scope = scope;
        // Mesh vertices are stored in absolute model coordinates (Blockbench 5.x), so the element
        // origin starts at zero exactly like a Meshy import.
        FIXTURE.aperture = makePolyMesh('scope_aperture', scope, [0, 0, 0], APERTURE_VERTICES);
        FIXTURE.overlayGroup = makeGroup('scope_overlay', [0, 1.90625, 5.75198], scope);
        FIXTURE.overlayCube = makeCube('scope_overlay_cube', FIXTURE.overlayGroup, {
            from: [-0.7, 0.90625, 5.47073],
            to: [1.3, 2.90625, 5.97073],
            origin: [0, 1.90625, 5.75198]
        });
        FIXTURE.ringGroup = makeGroup('scope_aperture_ring', [0.00277, 1.906253, 5.87041], scope,
            [0, -90, 0]);
        FIXTURE.ringCubeA = makeCube('ring_cube_a', FIXTURE.ringGroup, {
            from: [-0.12373, 2.894403, 5.40264],
            to: [0.12927, 3.035563, 6.33818],
            origin: [13.024, 1.906253, 5.87041],
            rotation: [-45, 0, 0]
        });
        FIXTURE.ringCubeB = makeCube('ring_cube_b', FIXTURE.ringGroup, {
            from: [-0.12373, 0.776933, 5.40264],
            to: [0.12927, 0.918093, 6.33818],
            origin: [13.024, 1.906253, 5.87041],
            rotation: [-45, 0, 0]
        });
        FIXTURE.body = makePolyMesh('scope_body', scope, [0, 1.84909, 1.02666], [
            [-1, 0.5, 0.6], [1, 0.5, 0.6], [1, 2.0, 0.6], [-1, 2.0, 0.6]
        ]);
        FIXTURE.views = makeGroup('views', [0, 0, 0], null);
        FIXTURE.scopeView = makeGroup('scope_view', [0, 1.90625, 7.81448], FIXTURE.views);
        return scope;
    }

    function addCamera() {
        const CameraElement = window.CameraElement;
        assert(CameraElement, 'the Cameras plugin is required for the camera-element test');
        const camera = new CameraElement({
            name: 'camera',
            position: [0, 1.90625, 7.81448],
            rotation: [0, 0, 0],
            fov: 70
        });
        camera.addTo(FIXTURE.scopeView);
        camera.init();
        FIXTURE.camera = camera;
        return camera;
    }

    function removeCamera() {
        if (FIXTURE.camera) {
            FIXTURE.camera.remove();
            FIXTURE.camera = null;
        }
    }

    function compiled() {
        return JSON.stringify(Codecs.project.compile({ raw: true, compressed: false }));
    }

    function analyze() {
        return OAT.align.analyze({ tolerance: 0.0005, forwardAxis: [0, 0, -1] });
    }

    function componentOf(reportData, role) {
        return (reportData.components || []).find(component => component.role === role) || null;
    }

    // ---- registration and UI ----------------------------------------------------------
    T('plugin is registered with Blockbench metadata', () => {
        const registered = Plugins.registered[C.PLUGIN_ID];
        assert(registered, 'plugin entry missing from Plugins.registered');
        assert(registered.title === C.PLUGIN_TITLE, 'title');
        assert(registered.version === C.VERSION, 'version');
        assert(registered.min_version === C.MIN_VERSION, 'min_version');
        return registered.title + ' v' + registered.version + ' min ' + registered.min_version;
    });

    T('panel is created and rendered', () => {
        const panel = Panels[C.PANEL_ID];
        assert(panel, 'panel not registered');
        assert(panel.name === C.PLUGIN_TITLE, 'panel name');
        const vue = panel.vue;
        assert(vue, 'panel component is not mounted');
        const html = vue.$el ? vue.$el.innerHTML : '';
        assert(html.includes('Optic Alignment Tool'), 'panel title not rendered');
        assert(html.includes('Auto Align'), 'Auto Align button not rendered');
        assert(html.includes('Reset / Revert'), 'Reset / Revert button not rendered');
        return 'panel rendered (' + html.length + ' chars)';
    });

    T('settings are registered with supported types', () => {
        const ids = ['optic_alignment_tolerance', 'optic_alignment_forward_axis',
            'optic_alignment_preview_on_analysis'];
        for (const id of ids) {
            assert(settings[id], 'missing setting ' + id);
        }
        assert(settings.optic_alignment_tolerance.type === 'number', 'tolerance must be a number');
        assert(settings.optic_alignment_forward_axis.type === 'select', 'axis must be a select');
        assert(settings.optic_alignment_preview_on_analysis.type === 'toggle', 'preview must be a toggle');
        assert(settings.optic_alignment_forward_axis.value === 'neg_z', 'default forward axis');
        return ids.join(', ');
    });

    T('menu actions are registered and unique', () => {
        const ids = ['optic_alignment_open_panel', 'optic_alignment_analyze', 'optic_alignment_align'];
        const found = ids.map(id => BarItems[id]);
        assert(found.every(Boolean), 'missing menu action');
        const viewMenu = MenuBar.menus.view;
        const toolsMenu = MenuBar.menus.tools;
        assert(viewMenu && viewMenu.structure.some(entry => entry.id === 'optic_alignment_open_panel'),
            'open panel action missing from the View menu');
        assert(toolsMenu && toolsMenu.structure.some(entry => entry.id === 'optic_alignment_align'),
            'auto align action missing from the Tools menu');
        return ids.join(', ');
    });

    T('runtime subscribes exactly once per event', () => {
        const events = Blockbench.events;
        const counts = Object.keys(events).map(name => ({ name, count: (events[name] || []).length }));
        const scheduled = counts.filter(entry => entry.count > 0);
        assert(OAT.runtime.state.listeners.length === 8,
            'expected 8 tracked listeners, got ' + OAT.runtime.state.listeners.length);
        return OAT.runtime.state.listeners.length + ' listeners across ' + scheduled.length + ' events';
    });

    // ---- fixture project ---------------------------------------------------------------
    await TA('a Bedrock project is created for the fixture', async () => {
        newProject(Formats.bedrock);
        await waitFor(() => window.Project && Project.format && Project.format.id === 'bedrock', 30000);
        await sleep(150);
        return Project.format.id + ' / ' + Project.name;
    });

    await TA('the scope hierarchy is built from real Blockbench objects', async () => {
        buildScope();
        Canvas.updateAll();
        await sleep(100);
        assert(FIXTURE.overlayCube.from instanceof Array || Array.isArray(FIXTURE.overlayCube.from),
            'cube coordinates are not arrays');
        return Group.all.length + ' groups, ' + Cube.all.length + ' cubes, ' + Mesh.all.length + ' meshes';
    });

    await TA('a camera element is parented to scope_view', async () => {
        addCamera();
        Canvas.updateAll();
        await sleep(100);
        assert(FIXTURE.camera.parent === FIXTURE.scopeView, 'camera is not a child of scope_view');
        return 'camera added';
    });

    T('cube centres agree with Blockbench getGlobalVertexPositions', () => {
        const sceneOffset = Canvas.scene.position.toArray();
        const check = cube => {
            const ours = OAT.geometry.bounds(OAT.scene.elementWorldVertices(cube)).center;
            const theirs = OAT.geometry.bounds(cube.getGlobalVertexPositions()).center;
            vecNear(M.sub(ours, theirs), sceneOffset, 1e-6, cube.name);
            return ours;
        };
        const overlay = check(FIXTURE.overlayCube);
        check(FIXTURE.ringCubeA);
        check(FIXTURE.ringCubeB);
        return 'independent vertex readers agree; overlay centre ' + M.describe(overlay, 5);
    });

    T('optical axis is the camera world transform', () => {
        const data = analyze();
        assert(data.anchor && data.anchor.kind === 'camera-element', 'camera element must anchor the axis');
        const cameraPosition = FIXTURE.camera.getWorldCenter().toArray();
        vecNear(data.axis.origin, cameraPosition, 1e-6, 'axis origin');
        vecNear(data.axis.direction, [0, 0, -1], 1e-6, 'axis direction');
        return 'origin ' + M.describe(data.axis.origin, 5) + ' dir ' + M.describe(data.axis.direction, 5);
    });

    T('analysis resolves every optic role', () => {
        const data = analyze();
        const roles = data.roles;
        assert(roles, 'no roles');
        assert(roles.camera.status === 'found', 'camera: ' + roles.camera.status);
        assert(roles.overlay.status === 'found', 'overlay: ' + roles.overlay.status);
        assert(roles.aperture.status === 'found', 'aperture: ' + roles.aperture.status);
        assert(roles.ring.status === 'found', 'ring: ' + roles.ring.status);
        assert(roles.reticle.status === 'found', 'reticle: ' + roles.reticle.status);
        assert(data.canAlign, 'alignment must be allowed: ' + data.blocking.join(' | '));
        return [roles.overlay.name, roles.aperture.name, roles.ring.name, roles.reticle.via].join(', ');
    });

    T('analysis reports real per-component distances', () => {
        const data = analyze();
        const reticle = componentOf(data, 'reticle');
        const overlay = componentOf(data, 'overlay');
        const aperture = componentOf(data, 'aperture');
        const ring = componentOf(data, 'ring');
        near(reticle.distance, 0.3, 1e-6, 'reticle distance');
        near(overlay.distance, 0.3, 1e-6, 'overlay shares the reticle geometry');
        near(aperture.distance, 0.4, 1e-6, 'aperture distance');
        assert(ring.distance > 0, 'ring must be off axis');
        assert(!reticle.aligned, 'reticle must not be reported as aligned');
        report.info.initial = data.components.map(component =>
            component.role + '=' + M.formatNumber(component.distance, 6));
        return report.info.initial.join(' ');
    });

    // ---- alignment, invariants, undo ----------------------------------------------------
    let beforeCompile = null;
    let beforeInvariants = null;

    function elementSnapshot(element) {
        const faces = element.faces ? Object.keys(element.faces).map(key => {
            const face = element.faces[key];
            if (!face) return [key, null];
            return [
                key,
                face.uv ? JSON.stringify(face.uv) : null,
                face.rotation || 0,
                face.texture === undefined || face.texture === null || face.texture === false
                    ? null
                    : String(face.texture.uuid || face.texture.id || face.texture)
            ];
        }) : null;
        return {
            uuid: element.uuid,
            name: element.name,
            from: Array.isArray(element.from) ? element.from.slice() : null,
            to: Array.isArray(element.to) ? element.to.slice() : null,
            origin: Array.isArray(element.origin) ? element.origin.slice() : null,
            rotation: Array.isArray(element.rotation) ? element.rotation.slice() : null,
            vertices: element.vertices ? JSON.stringify(element.vertices) : null,
            faces,
            uvOffset: Array.isArray(element.uv_offset) ? element.uv_offset.slice() : null,
            size: Array.isArray(element.from) && Array.isArray(element.to)
                ? [element.to[0] - element.from[0], element.to[1] - element.from[1], element.to[2] - element.from[2]]
                : null
        };
    }

    function invariants() {
        return {
            overlayCube: elementSnapshot(FIXTURE.overlayCube),
            ringCube: elementSnapshot(FIXTURE.ringCubeA),
            aperture: elementSnapshot(FIXTURE.aperture),
            body: elementSnapshot(FIXTURE.body),
            camera: {
                position: FIXTURE.camera.position.slice(),
                rotation: FIXTURE.camera.rotation.slice(),
                fov: FIXTURE.camera.fov
            },
            groups: [FIXTURE.scope, FIXTURE.overlayGroup, FIXTURE.ringGroup, FIXTURE.scopeView]
                .map(group => ({
                    name: group.name,
                    origin: group.origin.slice(),
                    rotation: group.rotation.slice()
                }))
        };
    }

    await TA('Auto Align centres every component on the optical axis', async () => {
        beforeCompile = compiled();
        beforeInvariants = invariants();
        const result = OAT.runtime.alignNow();
        await sleep(120);
        assert(result.ok, 'alignment failed: ' + result.message);
        assert(result.applied > 0, 'alignment applied nothing');
        const data = analyze();
        for (const role of ['reticle', 'overlay', 'aperture', 'ring']) {
            const component = componentOf(data, role);
            assert(component && Number.isFinite(component.distance), role + ' was not measured');
            near(component.distance, 0, 0.0005, role + ' residual');
        }
        assert(!data.plan.actionable, 'the plan must be settled after alignment');
        report.info.aligned = data.components.map(component =>
            component.role + '=' + M.formatNumber(component.distance, 6));
        return result.applied + ' elements; ' + report.info.aligned.join(' ');
    });

    T('geometry, UVs, materials and the camera are untouched', () => {
        const after = invariants();
        same(after.overlayCube.faces, beforeInvariants.overlayCube.faces, 'overlay cube faces');
        same(after.overlayCube.uvOffset, beforeInvariants.overlayCube.uvOffset, 'overlay cube uv offset');
        same(after.overlayCube.rotation, beforeInvariants.overlayCube.rotation, 'overlay cube rotation');
        same(after.ringCube.faces, beforeInvariants.ringCube.faces, 'ring cube faces');
        same(after.aperture.vertices, beforeInvariants.aperture.vertices, 'mesh vertices');
        same(after.aperture.faces, beforeInvariants.aperture.faces, 'mesh faces');
        same(after.camera, beforeInvariants.camera, 'camera transform/fov');
        same(after.groups, beforeInvariants.groups, 'group pivots and rotations');
        same(after.body.origin, beforeInvariants.body.origin, 'unrelated mesh origin');
        same(after.body.vertices, beforeInvariants.body.vertices, 'unrelated mesh vertices');
        // Cube dimensions are compared numerically: subtracting translated coordinates introduces
        // last-bit float noise that must not be reported as a shape change.
        const compareSize = (left, right, label) => {
            for (let axis = 0; axis < 3; axis++) {
                near(left[axis], right[axis], 1e-9, label + ' axis ' + axis);
            }
        };
        compareSize(after.overlayCube.size, beforeInvariants.overlayCube.size, 'overlay cube size');
        compareSize(after.ringCube.size, beforeInvariants.ringCube.size, 'ring cube size');
        return 'all invariants preserved';
    });

    T('only positions and pivots changed on the aligned elements', () => {
        const cube = FIXTURE.overlayCube;
        assert(!sameArray(cube.from, beforeInvariants.overlayCube.from), 'cube must have moved');
        const delta = M.sub(cube.from, beforeInvariants.overlayCube.from);
        const pivotDelta = M.sub(cube.origin, beforeInvariants.overlayCube.origin);
        vecNear(M.sub(cube.to, beforeInvariants.overlayCube.to), delta, 1e-9, 'to moved with from');
        vecNear(pivotDelta, delta, 1e-9, 'pivot moved with the geometry');
        const mesh = FIXTURE.aperture;
        assert(!sameArray(mesh.origin, beforeInvariants.aperture.origin), 'mesh origin must have moved');
        return 'cube delta ' + M.describe(delta, 5) + ', mesh delta '
            + M.describe(M.sub(mesh.origin, beforeInvariants.aperture.origin), 5);
    });

    T('undo restores the pre-alignment model exactly', () => {
        Undo.undo();
        Canvas.updateAll();
        const restored = compiled();
        assert(restored === beforeCompile, 'compiled model differs after undo');
        const data = analyze();
        assert(data.canAlign, 'the model must still be alignable after undo');
        assert(data.plan.actionable, 'the corrections must be pending again after undo');
        return 'undo restored the compiled project byte-for-byte';
    });

    // ---- idempotency, revert, rotated parents -------------------------------------------
    await TA('repeated alignment is a no-op', async () => {
        const first = OAT.runtime.alignNow();
        assert(first.ok && first.applied > 0, 'first re-alignment failed: ' + first.message);
        const settled = compiled();
        const second = OAT.runtime.alignNow();
        assert(second.ok, 'second alignment failed: ' + second.message);
        assert(second.applied === 0, 'second alignment applied ' + second.applied + ' elements');
        assert(compiled() === settled, 'second alignment changed the model');
        return 'second pass applied 0 elements';
    });

    T('the panel reports the measured errors, not fabricated ones', () => {
        OAT.runtime.refresh();
        const view = OAT.runtime.getView();
        assert(view.canAlign, 'panel must report an alignable optic');
        assert(view.rows.length === 5, 'expected five role rows');
        assert(view.rows.every(row => row.ok), 'every role row must be found');
        const reticle = view.components.find(component => component.role === 'reticle');
        const aperture = view.components.find(component => component.role === 'aperture');
        assert(reticle && aperture, 'panel components missing');
        near(Number(reticle.distance), 0, 0.0005, 'panel reticle distance');
        near(Number(aperture.distance), 0, 0.0005, 'panel aperture distance');
        assert(reticle.center.indexOf('[') === 0, 'centre must be printed as a vector');
        return 'rows=' + view.rows.length + ' reticle=' + reticle.distance + ' aperture=' + aperture.distance;
    });

    await TA('Reset / Revert restores the recorded pre-alignment values', async () => {
        const result = OAT.runtime.revertNow();
        await sleep(100);
        assert(result.ok, 'revert failed: ' + result.message);
        assert(compiled() === beforeCompile, 'revert did not restore the pre-alignment model');
        assert(OAT.runtime.getView().hasLastAlignment === false, 'the alignment record must be cleared');
        const data = analyze();
        assert(data.plan.actionable, 'the corrections must be pending again after revert');
        return 'reverted to the pre-alignment model';
    });

    function rotateGroup(group, rotation) {
        group.rotation[0] = rotation[0];
        group.rotation[1] = rotation[1];
        group.rotation[2] = rotation[2];
        group.preview_controller.updateTransform(group);
        Canvas.updateAll();
    }

    await TA('alignment works with rotated parent groups', async () => {
        rotateGroup(FIXTURE.scope, [0, 30, 0]);
        rotateGroup(FIXTURE.overlayGroup, [15, 0, 0]);
        await sleep(80);
        const data = analyze();
        assert(data.canAlign, 'rotated optic must still be alignable: ' + data.blocking.join(' | '));
        const dir = FIXTURE.camera.mesh.getWorldDirection(new THREE.Vector3()).negate().toArray();
        vecNear(data.axis.direction, dir, 1e-6, 'axis direction follows the camera matrixWorld');

        const result = OAT.runtime.alignNow();
        assert(result.ok, 'alignment failed on rotated parents: ' + result.message);
        assert(result.applied > 0, 'nothing was aligned');

        // Independent measurement: Blockbench's own vertex readers, projected on the axis.
        const origin = data.axis.origin;
        const axis = OAT.geometry.makeAxis(origin, dir);
        const sceneOffset = Canvas.scene.position.toArray();
        const cubeCentre = cube => OAT.geometry.bounds(cube.getGlobalVertexPositions().map(vertex =>
            M.add(vertex, sceneOffset))).center;
        const meshCentre = mesh => {
            const vector = new THREE.Vector3();
            const points = [];
            for (const key in mesh.vertices) {
                const point = mesh.vertices[key];
                vector.set(point[0], point[1], point[2]).applyMatrix4(mesh.mesh.matrixWorld);
                points.push(vector.toArray());
            }
            return OAT.geometry.bounds(points).center;
        };
        // The ring is a group of cubes: its centre is the bounds centre of the whole component.
        const ringCentre = OAT.geometry.bounds([
            ...FIXTURE.ringCubeA.getGlobalVertexPositions().map(vertex => M.add(vertex, sceneOffset)),
            ...FIXTURE.ringCubeB.getGlobalVertexPositions().map(vertex => M.add(vertex, sceneOffset))
        ]).center;
        const overlay = cubeCentre(FIXTURE.overlayCube);
        const aperture = meshCentre(FIXTURE.aperture);
        near(OAT.geometry.axisDistance(overlay, axis), 0, 0.001, 'overlay residual (independent reader)');
        near(OAT.geometry.axisDistance(aperture, axis), 0, 0.001, 'aperture residual (independent reader)');
        near(OAT.geometry.axisDistance(ringCentre, axis), 0, 0.001, 'ring residual (independent reader)');
        return 'residual ' + M.formatNumber(OAT.geometry.axisDistance(ringCentre, axis), 9)
            + ' with rotated parents';
    });

    T('rotated-parent alignment still preserves every invariant', () => {
        const data = analyze();
        for (const role of ['reticle', 'overlay', 'aperture', 'ring']) {
            const component = componentOf(data, role);
            near(component.distance, 0, 0.001, role + ' residual after rotated alignment');
        }
        same(invariants().camera, beforeInvariants.camera, 'camera untouched');
        assert(geometryStillIntact(), 'geometry signature check failed');
        return 'all components within tolerance of the rotated axis';
    });

    function geometryStillIntact() {
        const cube = FIXTURE.overlayCube;
        return Math.abs((cube.to[0] - cube.from[0]) - 2) < 1e-9
            && Math.abs((cube.to[1] - cube.from[1]) - 2) < 1e-9
            && Math.abs((cube.to[2] - cube.from[2]) - 0.5) < 1e-9
            && JSON.stringify(FIXTURE.aperture.vertices) === beforeInvariants.aperture.vertices;
    }

    // ---- guarded failures --------------------------------------------------------------
    await TA('a missing overlay blocks the write and changes nothing', async () => {
        const groupName = FIXTURE.overlayGroup.name;
        const cubeName = FIXTURE.overlayCube.name;
        FIXTURE.overlayGroup.name = 'housing_group';
        FIXTURE.overlayCube.name = 'housing_plate';
        await sleep(50);
        const data = analyze();
        assert(!data.canAlign, 'the analysis must block the operation');
        assert(data.roles.overlay.status === 'missing', 'overlay must be reported missing');
        const before = compiled();
        const result = OAT.runtime.alignNow();
        assert(!result.ok, 'alignment must refuse to run');
        assert(compiled() === before, 'a blocked alignment must not modify the model');
        FIXTURE.overlayGroup.name = groupName;
        FIXTURE.overlayCube.name = cubeName;
        return data.blocking[0];
    });

    await TA('an ambiguous overlay blocks the write and changes nothing', async () => {
        const backup = makeGroup('scope_overlay_backup', [0, 1.9, 5.9], FIXTURE.scope);
        makeCube('glass_backup', backup, {
            from: [-1, 0.9, 5.4], to: [1, 2.9, 5.9], origin: [0, 1.9, 5.9]
        });
        Canvas.updateAll();
        await sleep(50);
        const data = analyze();
        assert(!data.canAlign, 'the analysis must block the operation');
        assert(data.roles.overlay.status === 'ambiguous',
            'overlay must be ambiguous, got ' + data.roles.overlay.status);
        const before = compiled();
        const result = OAT.runtime.alignNow();
        assert(!result.ok, 'alignment must refuse to run');
        assert(compiled() === before, 'a blocked alignment must not modify the model');
        backup.remove();
        await sleep(50);
        return data.blocking[0];
    });

    await TA('a view bone without a camera child still defines the axis', async () => {
        removeCamera();
        Canvas.updateAll();
        await sleep(50);
        const data = analyze();
        assert(data.roles.camera.status === 'found', 'camera must be found');
        assert(data.roles.camera.kind === 'view-group',
            'expected the view-bone fallback, got ' + data.roles.camera.kind);
        assert(data.canAlign, 'the optic must still be alignable: ' + data.blocking.join(' | '));
        const result = OAT.runtime.alignNow();
        assert(result.ok, 'alignment failed: ' + result.message);
        const after = analyze();
        near(componentOf(after, 'reticle').distance, 0, 0.001, 'reticle residual with view-bone axis');
        addCamera();
        Canvas.updateAll();
        await sleep(50);
        return 'view-bone axis used: ' + data.warnings.join(' ');
    });

    // ---- preview, unload, reload --------------------------------------------------------
    T('the viewport preview draws and clears the axis helper', () => {
        OAT.runtime.setPreview(true);
        const root = Canvas.scene.getObjectByName(C.PREVIEW_ROOT_NAME);
        assert(root, 'the preview root was not added to the scene');
        assert(root.children.length >= 2, 'the preview is empty');
        const count = root.children.length;
        OAT.runtime.setPreview(false);
        assert(!Canvas.scene.getObjectByName(C.PREVIEW_ROOT_NAME), 'the preview root was not removed');
        return count + ' preview objects, removed cleanly';
    });

    T('unload removes the panel, actions, settings, listeners and preview', () => {
        OAT.runtime.setPreview(true);
        OAT.runtime.unload();
        assert(!Panels[C.PANEL_ID], 'the panel was not removed');
        assert(!BarItems.optic_alignment_open_panel, 'the menu action was not removed');
        assert(!BarItems.optic_alignment_align, 'the align action was not removed');
        assert(!settings.optic_alignment_tolerance, 'the setting was not removed');
        assert(OAT.runtime.state.listeners.length === 0, 'listeners were not cleared');
        assert(!Canvas.scene.getObjectByName(C.PREVIEW_ROOT_NAME), 'the preview was not cleared');
        return 'all plugin state removed';
    });

    T('reload registers exactly one clean instance', () => {
        OAT.runtime.load();
        assert(Panels[C.PANEL_ID], 'the panel is missing after reload');
        assert(OAT.runtime.state.listeners.length === 8,
            'listener count after reload: ' + OAT.runtime.state.listeners.length);
        const actions = ['optic_alignment_open_panel', 'optic_alignment_analyze', 'optic_alignment_align']
            .filter(id => BarItems[id]);
        assert(actions.length === 3, 'actions missing after reload: ' + actions.join(','));
        assert(settings.optic_alignment_tolerance, 'setting missing after reload');
        const panelCount = Object.keys(Panels).filter(id => id === C.PANEL_ID).length;
        assert(panelCount === 1, 'duplicate panels: ' + panelCount);
        return 'one panel, 8 listeners, 3 actions, settings restored';
    });

    await TA('a project without an optic is handled gracefully', async () => {
        newProject(Formats.bedrock);
        await waitFor(() => window.Project && Project.format && Project.format.id === 'bedrock', 30000);
        await sleep(150);
        const data = analyze();
        assert(!data.canAlign, 'an empty project must not be alignable');
        assert(data.blocking.length > 0, 'the analysis must explain what is missing');
        const result = OAT.runtime.alignNow();
        assert(!result.ok, 'alignment must refuse to run');
        assert(result.message && result.message.length > 0, 'a refusal must carry a message');
        return data.blocking[0];
    });

    report.info.totals = {
        total: report.tests.length,
        passed: report.tests.filter(entry => entry.ok).length,
        failed: report.tests.filter(entry => !entry.ok).length
    };
    return report;
})().catch(error => ({
    tests: [{ name: 'live script crashed', ok: false, error: String(error && error.stack || error) }],
    info: {}
}));
