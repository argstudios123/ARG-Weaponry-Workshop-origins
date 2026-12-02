/*
 * Dependency-free contract tests. Loaded by tests/test.html and run in headless Chromium.
 * These exercise only pure modules; Blockbench-specific UI construction is verified by loading
 * plugin.js in Blockbench 5.2.2.
 */
(function (global) {
    'use strict';

    const results = [];
    function test(name, fn) {
        try {
            fn();
            results.push({ name, ok: true, error: '' });
        } catch (error) {
            results.push({ name, ok: false, error: error && error.stack || String(error) });
        }
    }
    function assert(condition, message) {
        if (!condition) throw new Error(message || 'Assertion failed');
    }
    function equal(actual, expected, message) {
        if (actual !== expected) {
            throw new Error((message || 'Values differ') + ': expected ' + JSON.stringify(expected)
                + ', got ' + JSON.stringify(actual));
        }
    }
    function includes(list, value, message) {
        if (!Array.isArray(list) || !list.includes(value)) {
            throw new Error((message || 'Missing value') + ': ' + value);
        }
    }
    function near(actual, expected, message) {
        if (typeof actual !== 'number' || Math.abs(actual - expected) > 1e-6) {
            throw new Error((message || 'Number differs') + ': expected ~' + expected + ', got ' + actual);
        }
    }
    function same(actual, expected, message) {
        equal(JSON.stringify(actual), JSON.stringify(expected), message);
    }

    const ARGWO = global.ARGWO;
    test('all foundation modules were loaded', () => {
        assert(ARGWO, 'ARGWO namespace');
        assert(ARGWO.compatibility, 'compatibility');
        assert(ARGWO.display, 'display');
        assert(ARGWO.ads, 'ads');
        assert(ARGWO.animation, 'animation');
        assert(ARGWO.exporter, 'exporter');
        assert(ARGWO.settings, 'settings');
        assert(ARGWO.displayNative, 'native display bridge');
        assert(ARGWO.displayNativeSync, 'native display sync bridge');
        assert(ARGWO.displayProjectProperty, 'project property');
        assert(ARGWO.argProject, 'ARG project identity');
        assert(ARGWO.projectConversion, 'project conversion');
        assert(ARGWO.displayToolbar, 'ARG Display toolbar workspace');
        assert(ARGWO.meshy, 'optional Meshy integration');
        assert(ARGWO.createDisplayEditor, 'display editor factory');
    });

    test('ARG project identity is explicit and never based on bones or geometry', () => {
        const identity = ARGWO.argProject;
        const bonesOnly = {
            formatId: 'bedrock',
            geometry_name: 'ordinary',
            name: 'ordinary',
            groups: ['base', 'ads_offset', 'default_view', 'aiming_view', 'camera'],
            meshes: 26,
            arg_weaponry_display: {}
        };
        equal(identity.isArgProject(bonesOnly), false, 'bones and mesh counts are not identity');
        equal(identity.isArgProject({ arg_weaponry_project: true }), true, 'explicit marker');
        equal(identity.isArgProject({ arg_weaponry_display: { display_views: { gui: { scale: [1, 1, 1] } } } }), true,
            'persisted ARG display data');
        equal(identity.isArgProject({ arg_weaponry_display: { model: 'arg_pack:weapons/rifle' } }), true,
            'persisted ARG resource identifiers');
        equal(identity.isArgProject({ arg_weaponry_display: {} }), false, 'empty default data is not identity');
        equal(identity.isArgProject({ geometry_name: 'arg_weapon' }), true,
            'legacy ARG Animated Model identifier');
        equal(identity.isArgProject({ name: 'arg_animated_model' }), true,
            'legacy ARG Animated Model name');
        equal(identity.hasArgDisplayData({ arg_weaponry_display: { display_views: {} } }), false,
            'empty display views are not data');

        const project = { saved: true };
        assert(identity.mark(project), 'mark succeeds');
        equal(project.arg_weaponry_project, true);
        equal(project.saved, false, 'marking participates in save state');
        identity.mark(project);
        equal(project.saved, false, 'mark is idempotent');
        equal(identity.status(project).marker, true);
    });

    test('the ARG project marker is copied only when explicitly true', () => {
        const saved = { ModelProject: global.ModelProject, Property: global.Property };
        let registered = null;
        try {
            global.ModelProject = { properties: {} };
            global.Property = function (target, type, name, options) {
                this.class = target;
                this.type = type;
                this.name = name;
                this.options = options;
                target.properties[name] = this;
                registered = this;
                this.delete = function () { delete target.properties[name]; };
            };
            ARGWO.argProject.unregister();
            ARGWO.argProject.register();
            assert(registered, 'marker property registered');
            equal(registered.name, 'arg_weaponry_project');
            equal(registered.type, 'boolean');
            equal(registered.options.exposed, false);
            const ordinaryTarget = {};
            registered.copy({ arg_weaponry_project: false }, ordinaryTarget);
            equal(ordinaryTarget.arg_weaponry_project, undefined, 'false is never written');
            const argTarget = {};
            registered.copy({ arg_weaponry_project: true }, argTarget);
            equal(argTarget.arg_weaponry_project, true, 'true marker is persisted');
        } finally {
            ARGWO.argProject.unregister();
            global.ModelProject = saved.ModelProject;
            global.Property = saved.Property;
        }
    });

    test('Meshy is optional and detected without replacing native format flags', () => {
        const saved = { Plugins: global.Plugins, Formats: global.Formats };
        try {
            global.Plugins = {
                all: [{ id: 'meshy', installed: true, disabled: false }],
                installed: [{ id: 'meshy' }],
                registered: {}
            };
            global.Formats = {
                bedrock: { meshes: true, texture_meshes: true },
                bedrock_old: { meshes: false }
            };
            let state = ARGWO.meshy.status({ elements: [{ type: 'mesh' }, { type: 'cube' }] });
            equal(state.pluginId, 'meshy');
            equal(state.dependencyOption, 'dependencies');
            equal(state.active, true);
            equal(state.bedrockMeshes, true);
            equal(state.polygonMeshCount, 1);
            assert(ARGWO.meshy.guidance().includes('polygon'), 'guidance mentions polygon meshes');
            equal(global.Formats.bedrock.meshes, true, 'detection does not mutate Format.meshes');

            global.Plugins.all[0].disabled = true;
            state = ARGWO.meshy.status({});
            equal(state.active, false, 'disabled Meshy is not active');
            equal(state.installed, true);

            global.Plugins.all[0].disabled = false;
            global.Formats.bedrock.meshes = false;
            state = ARGWO.meshy.status({});
            equal(state.active, false, 'Format.meshes remains the native capability flag');
            equal(state.nativeTextureMeshes, true, 'native texture_meshes is separate');
        } finally {
            global.Plugins = saved.Plugins;
            global.Formats = saved.Formats;
        }
    });

    test('mod constants match the inspected source', () => {
        equal(ARGWO.MOD.id, 'arg_weaponry');
        equal(ARGWO.MOD.packRoot, 'assets/arg_weaponry/weapon_packs');
        equal(ARGWO.PATHS.weaponRegistry, 'weapons_registry/weapons');
        equal(ARGWO.BONES.base, 'base');
        equal(ARGWO.BONES.adsOffset, 'ads_offset');
        equal(ARGWO.BONES.defaultView, 'default_view');
        equal(ARGWO.BONES.aimingView, 'aiming_view');
    });

    const snapshot = (groups, formatId) => ({
        hasProject: true,
        projectName: 'Test Rifle',
        formatId: formatId || 'bedrock',
        formatName: 'Bedrock Model',
        groupNames: groups,
        animationNames: ['anim.model.idle'],
        textureCount: 1
    });

    test('no project is reported without throwing', () => {
        const analysis = ARGWO.compatibility.analyze({ hasProject: false });
        equal(analysis.id, 'NO_PROJECT');
        equal(analysis.readyForArgWeapons, false);
    });

    test('non-Bedrock projects are rejected', () => {
        const analysis = ARGWO.compatibility.analyze(snapshot(['base', 'ads_offset'], 'java_block'));
        equal(analysis.id, 'UNSUPPORTED_FORMAT');
        assert(analysis.warnings.length === 1, 'one format warning');
    });

    test('a complete ARG bone contract is ready', () => {
        const analysis = ARGWO.compatibility.analyze(snapshot(['base', 'ads_offset', 'default_view', 'aiming_view', 'camera']));
        equal(analysis.id, 'BEDROCK_READY');
        equal(analysis.readyForArgWeapons, true);
        equal(analysis.contract.hasBase, true);
        equal(analysis.contract.hasAdsOffset, true);
        equal(analysis.contract.hasDefaultView, true);
        equal(analysis.contract.hasAimingView, true);
        equal(analysis.contract.hasCamera, true);
    });

    test('missing ads_offset is an incomplete ARG contract', () => {
        const analysis = ARGWO.compatibility.analyze(snapshot(['base', 'default_view']));
        equal(analysis.id, 'BEDROCK_INCOMPLETE');
        includes(analysis.missing, 'ads_offset');
        equal(analysis.readyForArgWeapons, false);
    });

    test('requireBase=false can treat the root as optional', () => {
        const analysis = ARGWO.compatibility.analyze(snapshot(['ads_offset']), { requireBase: false });
        equal(analysis.id, 'BEDROCK_READY');
        equal(analysis.contract.requireBase, false);
    });

    test('duplicate bone names are removed from the report', () => {
        const analysis = ARGWO.compatibility.analyze(snapshot(['base', 'base', 'ads_offset']));
        equal(analysis.bones.length, 2);
    });

    test('compatibility report contains the contract', () => {
        const data = snapshot(['base', 'ads_offset']);
        const analysis = ARGWO.compatibility.analyze(data);
        const report = ARGWO.compatibility.reportText(data, analysis);
        assert(report.includes('base=true'), 'base contract');
        assert(report.includes('ads_offset=true'), 'ads contract');
        assert(report.includes('Test Rifle'), 'project name');
    });

    test('the mod display contexts are complete and the seven editor contexts are marked', () => {
        equal(ARGWO.display.CONTEXTS.length, 10);
        equal(ARGWO.display.EDITABLE_CONTEXT_IDS.length, 7);
        for (const id of ['thirdperson_righthand', 'thirdperson_lefthand', 'gui', 'ground', 'head', 'fixed', 'on_shelf']) {
            includes(ARGWO.display.EDITABLE_CONTEXT_IDS, id);
        }
        equal(ARGWO.display.byId('gui').renderMode, 'vanilla');
        equal(ARGWO.display.byId('firstperson_righthand').renderMode, 'animated');
        assert(ARGWO.display.emptyTransform().scale.every(value => value === 1), 'unit scale');
    });

    test('all seven editable ARG display contexts are exact and ordered', () => {
        same(ARGWO.displayConfig.CONTEXTS,
            ['thirdperson_righthand', 'thirdperson_lefthand', 'gui', 'ground', 'head', 'fixed', 'on_shelf']);
        for (const context of ARGWO.displayConfig.CONTEXTS) {
            includes(ARGWO.display.EDITABLE_CONTEXT_IDS, context);
        }
    });

    test('display transforms use T * Rz * Ry * Rx * S and 1/16 translation', () => {
        const transform = { translation: [16, 0, 0], rotation: [0, 0, 0], scale: [1, 1, 1] };
        const block = ARGWO.displayTransform.composeForArg(transform);
        const viewport = ARGWO.displayTransform.composeForViewport(transform);
        near(ARGWO.displayTransform.apply(block, [0, 0, 0])[0], 1, 'ARG translation is /16');
        near(ARGWO.displayTransform.apply(viewport, [0, 0, 0])[0], 16, 'viewport uses model units');
    });

    test('rotation is composed Z then Y then X', () => {
        const matrix = ARGWO.displayTransform.composeForArg({
            translation: [0, 0, 0], rotation: [90, 90, 0], scale: [1, 1, 1]
        });
        const point = ARGWO.displayTransform.apply(matrix, [0, 1, 0]);
        near(point[0], 1, 'X after Ry * Rx');
        near(point[1], 0, 'Y after Ry * Rx');
        near(point[2], 0, 'Z after Ry * Rx');
    });

    test('the static item matrix aligns the block centre with the item origin', () => {
        const transform = ARGWO.displayTransform;
        same(transform.MODEL_ORIGIN, [0, 8, 0], 'the item origin is the block centre');
        const identity = { translation: [0, 0, 0], rotation: [0, 0, 0], scale: [1, 1, 1] };
        const centre = [0, transform.MODEL_ORIGIN[1] / transform.UNITS_PER_BLOCK, 0];
        const mapped = transform.apply(transform.composeForStaticItem(identity), centre);
        near(mapped[0], 0, 'block centre X lands on the item origin');
        near(mapped[1], 0, 'block centre Y lands on the item origin');
        near(mapped[2], 0, 'block centre Z lands on the item origin');

        // The Bedrock pivot (0, 0, 0) is half a block below the origin, like Blockbench's model group.
        const pivot = transform.apply(transform.composeForStaticItem(identity), [0, 0, 0]);
        near(pivot[1], -0.5, 'the model pivot sits half a block below the item origin');
    });

    test('the origin alignment is scaled and rotated by the authored transform', () => {
        const transform = ARGWO.displayTransform;
        // The M100 DMR's thirdperson_righthand: translation [0, -2.5, -4.25], scale 0.6.
        const authored = { translation: [0, -2.5, -4.25], rotation: [0, 0, 0], scale: [0.6, 0.6, 0.6] };
        const matrix = transform.composeForStaticItem(authored);
        // The block centre is the item origin, so the origin moves by the authored translation only, exactly once.
        const origin = transform.apply(matrix, [0, transform.MODEL_ORIGIN[1] / transform.UNITS_PER_BLOCK, 0]);
        near(origin[1], -2.5 / 16, 'translation Y is 1/16 block and converted once');
        near(origin[2], -4.25 / 16, 'translation Z is 1/16 block and converted once');
        // A point one block above the origin moves by 0.6 block: the scale is applied once, on top of the alignment.
        const above = transform.apply(matrix, [0, transform.MODEL_ORIGIN[1] / transform.UNITS_PER_BLOCK + 1, 0]);
        near(above[1] - origin[1], 0.6, 'the authored scale is applied exactly once');
        // Without the alignment, the origin would sit 8 * 0.6 model units too high.
        const without = transform.apply(transform.composeForArg(authored),
            [0, transform.MODEL_ORIGIN[1] / transform.UNITS_PER_BLOCK, 0]);
        near(without[1] - origin[1], 0.3, 'a missing alignment is worth 0.3 block at this scale');
    });

    test('scale is applied after rotation and zero scale collapses', () => {
        const matrix = ARGWO.displayTransform.composeForArg({
            translation: [0, 0, 0], rotation: [0, 0, 90], scale: [2, 1, 1]
        });
        const point = ARGWO.displayTransform.apply(matrix, [1, 0, 0]);
        near(point[0], 0, 'scaled X rotated to Z');
        near(point[1], 2, 'scale applied before rotation');
        equal(ARGWO.displayTransform.isCollapsed(matrix), false);
        equal(ARGWO.displayTransform.isCollapsed(ARGWO.displayTransform.composeForArg({
            translation: [0, 0, 0], rotation: [0, 0, 0], scale: [1, 0, 1]
        })), true);
    });

    test('contexts have independent transforms and copy/reset stay scoped', () => {
        let config = ARGWO.displayConfig.emptyConfig();
        config = ARGWO.displayConfig.setAxis(config, 'gui', 'translation', 1, -1.75);
        config = ARGWO.displayConfig.setAxis(config, 'thirdperson_righthand', 'scale', 0, 0.3);
        near(ARGWO.displayConfig.value(config, 'gui', 'translation', 1), -1.75);
        near(ARGWO.displayConfig.value(config, 'thirdperson_righthand', 'translation', 1), 0, 'other context unchanged');
        const copied = ARGWO.displayConfig.copyContext(config, 'gui', 'head');
        near(ARGWO.displayConfig.value(copied, 'head', 'translation', 1), -1.75);
        const reset = ARGWO.displayConfig.resetContext(copied, 'head');
        equal(ARGWO.displayConfig.hasTransform(reset, 'head'), false);
        near(ARGWO.displayConfig.value(reset, 'gui', 'translation', 1), -1.75);
    });

    test('all seven contexts keep independent transform values', () => {
        let config = ARGWO.displayConfig.emptyConfig();
        ARGWO.displayConfig.CONTEXTS.forEach((context, index) => {
            config = ARGWO.displayConfig.setAxis(config, context, 'translation', 0, index + 1);
            config = ARGWO.displayConfig.setAxis(config, context, 'scale', 1, 0.5 + index / 10);
        });
        ARGWO.displayConfig.CONTEXTS.forEach((context, index) => {
            near(ARGWO.displayConfig.value(config, context, 'translation', 0), index + 1, context + ' translation');
            near(ARGWO.displayConfig.value(config, context, 'scale', 1), 0.5 + index / 10, context + ' scale');
        });
        equal(ARGWO.displayConfig.configuredContexts(config).length, 7);
    });

    test('legacy display key imports as display_views', () => {
        const result = ARGWO.displayConfig.importJson(JSON.stringify({
            model: 'arg_pack:weapons/test',
            display: { gui: { scale: [0.5, 0.5, 0.5] } }
        }));
        assert(result.ok, 'legacy document imports');
        same(result.config.display_views.gui, { scale: [0.5, 0.5, 0.5] });
        assert(result.warnings.some(line => line.includes('legacy display')), 'legacy alias warning');
        same(Object.keys(ARGWO.displayConfig.exportDocument(result.config).display_views), ['gui']);
    });

    const exampleDisplay = JSON.stringify({
        animations: 'arg_pack:weapons/assault_rifles/ak74m/ak74m',
        model: 'arg_pack:weapons/assault_rifles/ak74m/ak74m',
        texture: 'arg_pack:weapons/assault_rifles/ak74m/ak74m',
        slot: 'arg_pack:gui/hud/slots/ak74m',
        display_views: {
            thirdperson_righthand: { translation: [0, -2.75, -2.5], scale: [0.3, 0.3, 0.3] },
            thirdperson_lefthand: { translation: [0, -2.75, -2.5], scale: [0.3, 0.3, 0.3] },
            gui: { rotation: [-160.55, 25.38, 179.66], translation: [1.25, -1.75, 0], scale: [0.3, 0.3, 0.3] }
        }
    });

    test('display JSON import preserves identifiers and omitted properties', () => {
        const result = ARGWO.displayConfig.importJson(exampleDisplay);
        assert(result.ok, 'import succeeds');
        equal(result.config.animations, 'arg_pack:weapons/assault_rifles/ak74m/ak74m');
        equal(result.config.slot, 'arg_pack:gui/hud/slots/ak74m');
        same(result.config.display_views.gui.rotation, [-160.55, 25.38, 179.66]);
        equal('rotation' in result.config.display_views.thirdperson_righthand, false, 'omitted rotation stays omitted');
        const exported = ARGWO.displayConfig.exportDocument(result.config);
        equal(exported.animations, result.config.animations);
        same(exported.display_views.gui.translation, [1.25, -1.75, 0]);
        equal('rotation' in exported.display_views.thirdperson_righthand, false);
    });

    test('display JSON export emits only ARG transform properties', () => {
        const parsed = ARGWO.displayConfig.importJson(exampleDisplay);
        const exported = ARGWO.displayConfig.exportDocument(parsed.config);
        same(Object.keys(exported), ['animations', 'model', 'texture', 'slot', 'display_views']);
        same(Object.keys(exported.display_views.thirdperson_righthand).sort(), ['scale', 'translation']);
        same(Object.keys(exported.display_views.gui).sort(), ['rotation', 'scale', 'translation']);
        assert(!JSON.stringify(exported).includes('rotation_pivot'), 'no rotation_pivot');
        assert(!JSON.stringify(exported).includes('scale_pivot'), 'no scale_pivot');
        assert(!JSON.stringify(exported).includes('mirror'), 'no mirror');
    });

    test('display JSON import handles malformed and unsupported values', () => {
        const broken = ARGWO.displayConfig.importJson('{"display_views":');
        equal(broken.ok, false);
        assert(broken.error.includes('Invalid JSON'), 'useful parse error');
        const invalid = ARGWO.displayConfig.importJson(JSON.stringify({
            model: 4,
            display_views: {
                gui: { translation: [1, 2], scale: [0.5, 0.5, 0.5], mirror: [true, false, false] },
                unknown: { scale: [1, 1, 1] }
            }
        }));
        assert(invalid.ok, 'document still imports');
        assert(invalid.warnings.length >= 3, 'warnings for bad values and unsupported keys');
        equal(invalid.config.model, null, 'invalid identifier ignored');
        same(invalid.config.display_views.gui, { scale: [0.5, 0.5, 0.5] });
        equal('unknown' in invalid.config.display_views, false);
    });

    /* ---------- native Display bridge ---------- */

    function makeSlot(id) {
        return {
            slot_id: id,
            translation: [0, 0, 0],
            rotation: [0, 0, 0],
            scale: [1, 1, 1],
            rotation_pivot: [0, 0, 0],
            scale_pivot: [0, 0, 0],
            mirror: [false, false, false],
            fit_to_frame: false,
            updateCount: 0,
            update() {
                this.updateCount++;
                if (global.DisplayMode && global.DisplayMode.display_slot === id
                    && typeof global.DisplayMode.updateDisplayBase === 'function') {
                    global.DisplayMode.updateDisplayBase();
                }
                return this;
            }
        };
    }

    function nativeProject() {
        return {
            uuid: 'test-project',
            display_settings: {},
            shelf_align_bottom: true,
            model_3d: { name: 'model_3d' }
        };
    }

    function withFakeDisplay(project, callback) {
        const saved = {
            DisplaySlot: global.DisplaySlot,
            DisplayMode: global.DisplayMode,
            Modes: global.Modes,
            Project: global.Project,
            Format: global.Format
        };
        const calls = [];
        global.DisplaySlot = function TestDisplaySlot(id) { Object.assign(this, makeSlot(id)); };
        global.DisplayMode = {
            display_slot: 'thirdperson_righthand',
            display_base: { rotation: { order: 'XYZ' } },
            updateDisplayBase() { calls.push(this.display_slot); }
        };
        global.Modes = { display: true };
        global.Project = project;
        global.Format = { id: 'bedrock' };
        try {
            return callback(calls);
        } finally {
            global.DisplaySlot = saved.DisplaySlot;
            global.DisplayMode = saved.DisplayMode;
            global.Modes = saved.Modes;
            global.Project = saved.Project;
            global.Format = saved.Format;
        }
    }

    test('the seven ARG contexts map one-to-one and native-only contexts never map', () => {
        const native = ARGWO.displayNative;
        same(native.ARG_CONTEXTS, ARGWO.displayConfig.CONTEXTS);
        equal(native.CONTEXT_MAP.length, 7);
        native.CONTEXT_MAP.forEach(mapping => {
            equal(native.nativeSlotFor(mapping.arg), mapping.native, mapping.arg + ' native slot');
            equal(native.argContextFor(mapping.native), mapping.arg, mapping.native + ' ARG slot');
        });
        equal(native.argContextFor('firstperson_righthand'), null);
        equal(native.argContextFor('firstperson_lefthand'), null);
        equal(native.argContextFor('embedded'), null);
        equal(native.isNativeOnly('embedded'), true);
        assert(!native.NATIVE_ONLY_CONTEXTS.includes('on_shelf'), 'on_shelf is an ARG context');
    });

    test('translation numbers are shared between native model units and ARG 1/16 units', () => {
        const arg = { translation: [16, -2.75, 0.5], rotation: [10, 20, 30], scale: [0.3, 0.3, 0.3] };
        const native = ARGWO.displayNative.nativeTransformFromArg(arg);
        same(native.translation, [16, -2.75, 0.5], 'no division on the way into native');
        same(ARGWO.displayNative.argTransformFromNative(native), arg, 'no multiplication on the way back');
        const viewport = ARGWO.displayTransform.composeForViewport(
            ARGWO.displayNative.argTransformFromNative(native));
        const block = ARGWO.displayTransform.composeForArg(arg);
        near(ARGWO.displayTransform.apply(viewport, [0, 0, 0])[0], 16, 'native scene moves 16 model units');
        near(ARGWO.displayTransform.apply(block, [0, 0, 0])[0], 1, 'ARG moves 1 block');
    });

    test('native mirror flags fold into the ARG scale sign without exporting mirror metadata', () => {
        const slot = makeSlot('gui');
        slot.scale = [0.5, 0.25, 1];
        slot.mirror = [false, true, false];
        const arg = ARGWO.displayNative.argTransformFromNative(ARGWO.displayNative.readTransform(slot));
        same(arg.scale, [0.5, -0.25, 1], 'mirrored axis is a negative ARG scale');
        const written = makeSlot('gui');
        ARGWO.displayNative.writeTransform(written, arg, { update: false });
        same(written.scale, [0.5, 0.25, 1], 'native scale stays positive');
        same(written.mirror, [false, true, false], 'native mirror restored');
        assert(!JSON.stringify(ARGWO.displayConfig.exportDocument({
            display_views: { gui: { scale: arg.scale } }
        })).includes('mirror'), 'ARG export has no mirror field');
    });

    test('native hydration writes declared contexts, defaults omitted fields and clears pivots', () => {
        const project = nativeProject();
        project.display_settings.gui = makeSlot('gui');
        project.display_settings.gui.rotation_pivot = [4, 0, 0];
        project.display_settings.fixed = makeSlot('fixed');
        project.display_settings.fixed.translation = [9, 9, 9];
        project.display_settings.firstperson_righthand = makeSlot('firstperson_righthand');
        project.display_settings.firstperson_righthand.translation = [1, 2, 3];
        const config = ARGWO.displayConfig.importJson(exampleDisplay).config;
        withFakeDisplay(project, () => {
            const report = ARGWO.displayNative.projectToNative(project, config, { update: false });
            same(project.display_settings.gui.translation, [1.25, -1.75, 0]);
            same(project.display_settings.gui.rotation, [-160.55, 25.38, 179.66]);
            same(project.display_settings.gui.rotation_pivot, [0, 0, 0], 'unsupported pivot cleared');
            same(project.display_settings.thirdperson_righthand.rotation, [0, 0, 0], 'omitted rotation defaulted');
            same(project.display_settings.thirdperson_righthand.translation, [0, -2.75, -2.5]);
            assert(!report.written.includes('head'), 'undeclared context not written');
            same(project.display_settings.fixed.translation, [9, 9, 9], 'undeclared native context untouched');
            same(project.display_settings.firstperson_righthand.translation, [1, 2, 3],
                'native-only context untouched');
            const cleared = ARGWO.displayNative.projectToNative(project, config,
                { clearUndeclared: true, update: false });
            includes(cleared.cleared, 'fixed');
            same(project.display_settings.fixed.translation, [0, 0, 0], 'import clears stale context');
            same(project.display_settings.firstperson_righthand.translation, [1, 2, 3],
                'first-person is never touched even on import');
        });
    });

    test('native edits synchronize only declared or actually changed fields', () => {
        const project = nativeProject();
        project.display_settings.gui = makeSlot('gui');
        project.display_settings.thirdperson_righthand = makeSlot('thirdperson_righthand');
        let config = ARGWO.displayConfig.emptyConfig();
        config = ARGWO.displayConfig.setVector(config, 'gui', 'translation', [1.25, -1.75, 0]);
        withFakeDisplay(project, () => {
            ARGWO.displayNative.projectToNative(project, config, { update: false });
            const baseline = ARGWO.displayNative.nativeSnapshot(project);
            project.display_settings.gui.translation[0] = 5;
            let result = ARGWO.displayNative.readIntoConfig(config, project,
                { contexts: ['gui'], baseline });
            assert(result.changed, 'declared translation synchronized');
            same(result.config.display_views.gui.translation, [5, -1.75, 0]);
            equal('rotation' in result.config.display_views.gui, false, 'undeclared rotation stays omitted');
            config = result.config;

            project.display_settings.gui.rotation[1] = 15;
            result = ARGWO.displayNative.readIntoConfig(config, project, { contexts: ['gui'], baseline });
            assert(result.changed, 'changed undeclared rotation materialized');
            same(result.config.display_views.gui.rotation, [0, 15, 0]);
            config = result.config;

            project.display_settings.thirdperson_righthand.translation[2] = 7;
            result = ARGWO.displayNative.readIntoConfig(config, project,
                { contexts: ['gui'], baseline });
            equal(result.changed, false, 'another context is not read');
            result = ARGWO.displayNative.readIntoConfig(config, project,
                { contexts: ['thirdperson_righthand'], baseline });
            assert(result.changed, 'the edited context is read');
            same(result.config.display_views.thirdperson_righthand.translation, [0, 0, 7]);
            same(result.config.display_views.gui.translation, [5, -1.75, 0], 'gui untouched');

            project.display_settings.gui.rotation[1] = 0;
            result = ARGWO.displayNative.readIntoConfig(result.config, project,
                { contexts: ['gui'], baseline });
            assert(result.changed, 'declared value reset to default remains declared');
            same(result.config.display_views.gui.rotation, [0, 0, 0]);
        });
    });

    test('native Display edits update the ARG document one context at a time', () => {
        const project = nativeProject();
        project.arg_weaponry_display = ARGWO.displayConfig.exportDocument(
            ARGWO.displayConfig.importJson(exampleDisplay).config);
        const refreshCount = { value: 0 };
        const editor = ARGWO.createDisplayEditor({ refresh() { refreshCount.value++; } });
        withFakeDisplay(project, () => {
            editor.projectChanged(true);
            editor.onDisplayModeEntered();
            assert(ARGWO.displayNativeSync.isInstalled(), 'observer installed');
            equal(global.DisplayMode.display_base.rotation.order, 'ZYX', 'ARG rotation order applied');
            same(project.display_settings.gui.translation, [1.25, -1.75, 0], 'projected before editing');

            global.DisplayMode.display_slot = 'gui';
            project.display_settings.gui.translation[1] = -4.5;
            global.DisplayMode.updateDisplayBase();
            same(project.arg_weaponry_display.display_views.gui.translation, [1.25, -4.5, 0]);
            same(project.arg_weaponry_display.display_views.thirdperson_righthand.translation,
                [0, -2.75, -2.5], 'other context untouched');

            global.DisplayMode.display_slot = 'thirdperson_righthand';
            project.display_settings.thirdperson_righthand.scale[0] = 0.6;
            global.DisplayMode.updateDisplayBase();
            same(project.arg_weaponry_display.display_views.thirdperson_righthand.scale, [0.6, 0.3, 0.3]);
            same(project.arg_weaponry_display.display_views.gui.translation, [1.25, -4.5, 0],
                'gui keeps its own value after switching');

            global.DisplayMode.display_slot = 'firstperson_righthand';
            project.display_settings.firstperson_righthand = makeSlot('firstperson_righthand');
            project.display_settings.firstperson_righthand.translation = [9, 9, 9];
            global.DisplayMode.updateDisplayBase();
            equal(project.arg_weaponry_display.display_views.firstperson_righthand, undefined,
                'first-person never becomes ARG data');

            editor.onDisplayModeExited();
            assert(!ARGWO.displayNativeSync.isInstalled(), 'observer removed');
            equal(global.DisplayMode.display_base.rotation.order, 'XYZ', 'native rotation order restored');
            assert(refreshCount.value > 0, 'panel refresh happened');
        });
    test('left-hand viewport math is a view-space X mirror, not an ARG value change', () => {
        const transform = { translation: [3, 4, 5], rotation: [10, 20, 30], scale: [0.5, 0.6, 0.7] };
        const view = ARGWO.displayTransform;
        const native = ARGWO.displayNative.nativeTransformFromArg(transform);
        function nativeMatrix(slotId) {
            const left = slotId.includes('lefthand');
            const t = [left ? -native.translation[0] : native.translation[0],
                native.translation[1], native.translation[2]];
            const r = [native.rotation[0],
                left ? -native.rotation[1] : native.rotation[1],
                left ? -native.rotation[2] : native.rotation[2]];
            let matrix = view.multiply(view.translation(t[0], t[1], t[2]), view.rotationZ(r[2]));
            matrix = view.multiply(matrix, view.rotationY(r[1]));
            matrix = view.multiply(matrix, view.rotationX(r[0]));
            matrix = view.multiply(matrix, view.scaling(native.scale[0], native.scale[1], native.scale[2]));
            return matrix;
        }
        const right = nativeMatrix('thirdperson_righthand');
        const argMatrix = view.composeForViewport(ARGWO.displayNative.argTransformFromNative(native));
        for (let index = 0; index < 16; index++) near(right[index], argMatrix[index], 'right-hand element ' + index);

        const left = nativeMatrix('thirdperson_lefthand');
        const mirror = [-1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1];
        const mirrored = view.multiply(view.multiply(mirror, argMatrix), mirror);
        for (let index = 0; index < 16; index++) near(left[index], mirrored[index], 'left-hand mirror element ' + index);
        same(ARGWO.displayNative.argTransformFromNative(native), transform,
            'authored ARG values are untouched by the native view mirror');
    });

    test('zero ARG scale stays zero in the document and collapses the matrix', () => {
        const project = nativeProject();
        const config = ARGWO.displayConfig.importJson(JSON.stringify({
            display_views: { head: { scale: [0, 0, 0] } }
        })).config;
        withFakeDisplay(project, () => {
            ARGWO.displayNative.projectToNative(project, config, { update: false });
            same(project.display_settings.head.scale, [0, 0, 0], 'native slot stores the authored zero');
            same(ARGWO.displayNative.readTransform(project.display_settings.head).scale, [0, 0, 0],
                'native read keeps zero, not the viewport 0.001 fallback');
            const exported = ARGWO.displayConfig.exportDocument(config);
            same(exported.display_views.head.scale, [0, 0, 0], 'export keeps zero scale');
            equal(ARGWO.displayTransform.isCollapsed(ARGWO.displayTransform.composeForArg(
                ARGWO.displayConfig.transformForPreview(config, 'head'))), true);
        });
    });

    test('the native bridge never touches geometry, cubes, bones or textures', () => {
        const project = nativeProject();
        project.elements = [{ type: 'mesh', vertices: { a: [0, 0, 0], b: [1, 1, 1] } }];
        project.outliner = [{ name: 'base', children: [] }];
        project.textures = [{ name: 'ak74m' }];
        project.animations = [{ name: 'anim.model.idle' }];
        const before = JSON.stringify({
            model_3d: project.model_3d,
            elements: project.elements,
            outliner: project.outliner,
            textures: project.textures,
            animations: project.animations
        });
        const config = ARGWO.displayConfig.importJson(exampleDisplay).config;
        withFakeDisplay(project, () => {
            ARGWO.displayNative.projectToNative(project, config, { update: false });
            const editor = ARGWO.createDisplayEditor({ refresh() {} });
            editor.projectChanged(true);
            editor.onDisplayModeEntered();
            global.DisplayMode.updateDisplayBase();
            editor.onDisplayModeExited();
        });
        equal(JSON.stringify({
            model_3d: project.model_3d,
            elements: project.elements,
            outliner: project.outliner,
            textures: project.textures,
            animations: project.animations
        }), before, 'geometry, hierarchy, textures and animations unchanged');
    });


    });


    test('the observer wrapper is transparent, muted during native writes and restorable', () => {
        const saved = { DisplayMode: global.DisplayMode };
        const calls = [];
        const original = function (arg) { calls.push(['original', arg]); return 'native'; };
        global.DisplayMode = {
            display_slot: 'gui',
            display_base: { rotation: { order: 'XYZ' } },
            updateDisplayBase: original
        };
        const seen = [];
        try {
            assert(ARGWO.displayNativeSync.install({ onChanged: id => seen.push(id) }), 'installed');
            equal(global.DisplayMode.updateDisplayBase('x'), 'native', 'return value forwarded');
            same(calls, [['original', 'x']], 'original called with the same arguments');
            same(seen, ['gui'], 'slot id observed');
            ARGWO.displayNativeSync.mute(() => global.DisplayMode.updateDisplayBase('y'));
            same(calls.length, 2, 'original still called while muted');
            same(seen, ['gui'], 'muted call not observed');
            ARGWO.displayNativeSync.applyRotationOrder();
            equal(global.DisplayMode.display_base.rotation.order, 'ZYX');
            equal(ARGWO.displayNativeSync.rotationOrderApplied(), true);
            ARGWO.displayNativeSync.uninstall();
            equal(global.DisplayMode.updateDisplayBase, original, 'original function restored');
            global.DisplayMode.updateDisplayBase('z');
            same(seen, ['gui'], 'no callback after uninstall');
            ARGWO.displayNativeSync.restoreRotationOrder();
            equal(global.DisplayMode.display_base.rotation.order, 'XYZ', 'native order restored');
        } finally {
            ARGWO.displayNativeSync.uninstall();
            ARGWO.displayNativeSync.restoreRotationOrder();
            global.DisplayMode = saved.DisplayMode;
        }
    });

    test('ARG display JSON import populates native settings and export stays canonical', () => {
        const project = nativeProject();
        const legacy = JSON.stringify({
            animations: 'arg_pack:weapons/ak74m',
            model: 'arg_pack:weapons/ak74m',
            texture: 'arg_pack:weapons/ak74m',
            slot: 'arg_pack:gui/hud/slots/ak74m',
            display: {
                gui: { translation: [1, 2, 3] },
                head: { scale: [0, 0, 0] },
                on_shelf: { rotation: [0, 90, 0], scale: [0.4, 0.4, 0.4] }
            }
        });
        const editor = ARGWO.createDisplayEditor({ refresh() {} });
        withFakeDisplay(project, () => {
            const result = editor.importJsonText(legacy, 'ak74m.json');
            assert(result.ok, 'legacy import succeeds');
            same(project.display_settings.gui.translation, [1, 2, 3], 'native populated from import');
            same(project.display_settings.gui.rotation, [0, 0, 0], 'omitted native field defaulted');
            same(project.display_settings.head.scale, [0, 0, 0], 'zero scale populated');
            same(project.display_settings.on_shelf.rotation, [0, 90, 0], 'on_shelf native slot populated');
            const exported = editor.exportText();
            const document = JSON.parse(exported);
            same(Object.keys(document), ['animations', 'model', 'texture', 'slot', 'display_views']);
            same(Object.keys(document.display_views).sort(),
                ['gui', 'head', 'on_shelf'], 'only imported contexts exported');
            same(Object.keys(document.display_views.gui), ['translation'], 'omitted rotation stays omitted');
            assert(!exported.includes('rotation_pivot'), 'no pivot metadata');
            assert(!exported.includes('scale_pivot'), 'no scale pivot metadata');
            assert(!exported.includes('mirror'), 'no mirror metadata');
            assert(!exported.includes('firstperson'), 'no first-person contexts');
        });
    });

    test('project storage keeps arg_weaponry_display registered as a copyable object property', () => {
        const saved = { ModelProject: global.ModelProject, Property: global.Property };
        let registered = null;
        try {
            global.ModelProject = { properties: {} };
            global.Property = function (target, type, name, options) {
                this.class = target;
                this.type = type;
                this.name = name;
                this.options = options;
                target.properties[name] = this;
                registered = this;
                this.delete = function () { delete target.properties[name]; };
            };
            ARGWO.displayProjectProperty.register();
            assert(ARGWO.displayProjectProperty.isRegistered(), 'property registered');
            equal(registered.name, 'arg_weaponry_display');
            equal(registered.type, 'object');
            equal(registered.options.exposed, false, 'no editor UI, but kept in the project');
            const ordinary = { display_settings: {} };
            equal(ARGWO.displayProjectProperty.ensure(ordinary), null, 'ordinary projects are not initialized');
            equal(ordinary.arg_weaponry_display, undefined, 'ordinary projects gain no ARG data');
            const project = { display_settings: {}, arg_weaponry_project: true };
            ARGWO.displayProjectProperty.ensure(project);
            assert(project.arg_weaponry_display && typeof project.arg_weaponry_display === 'object',
                'ARG project has the ARG document');
            const target = {};
            registered.copy(project, target);
            assert(target.arg_weaponry_display, 'ARG document is copied on save');
            const ordinaryTarget = {};
            registered.copy(ordinary, ordinaryTarget);
            assert(!ordinaryTarget.arg_weaponry_display, 'empty ordinary data is not copied on save');
        } finally {
            ARGWO.displayProjectProperty.unregister();
            global.ModelProject = saved.ModelProject;
            global.Property = saved.Property;
        }
    });


    test('the ARG panel has no duplicate transform editor', () => {
        const template = ARGWO.displayPanelTemplate;
        assert(template && template.length > 0, 'template loaded');
        assert(!template.includes('type="range"'), 'no transform sliders');
        assert(!template.includes('argwo-range'), 'no slider styling');
        assert(!template.includes('argwo-number'), 'no numeric transform inputs');
        assert(!template.includes('argwo-transform-group'), 'no transform groups');
        assert(!template.includes('Reset context'), 'no context reset control');
        assert(!template.includes('Link scale'), 'no linked scale control');
        assert(template.includes("resource('animations')"), 'resource identifiers kept');
        assert(template.includes('Import JSON') && template.includes('Export JSON'), 'import/export kept');
        assert(template.includes('ARG Display') && !template.includes('Open Display mode'),
            'the ARG Display toolbar tab is the single workspace entry point');
    });

    test('ordinary Bedrock projects never receive ARG native display work', () => {
        const project = nativeProject();
        project.display_settings = {};
        const editor = ARGWO.createDisplayEditor({ refresh() {} });
        withFakeDisplay(project, () => {
            editor.projectChanged(true);
            editor.onDisplayModeEntered();
            equal(ARGWO.displayNativeSync.isInstalled(), false, 'no ARG observer on ordinary project');
            equal(global.DisplayMode.display_base.rotation.order, 'XYZ', 'no ARG rotation order');
            equal(project.arg_weaponry_display, undefined, 'no ARG document created');
            equal(project.arg_weaponry_project, undefined, 'no ARG marker created');
            equal(Object.keys(project.display_settings).length, 0, 'native display settings untouched');
            ARGWO.displayConfig.writeProject(project, ARGWO.displayConfig.emptyConfig());
            equal(project.arg_weaponry_display, undefined, 'writeProject refuses ordinary projects');
        });
    });

    test('projectLoaded re-reads the durable ARG document after the codec parses a project', () => {
        const project = nativeProject();
        const editor = ARGWO.createDisplayEditor({ refresh() {} });
        withFakeDisplay(project, () => {
            // select_project fires before properties are merged, so the config starts empty.
            editor.projectChanged(true);
            equal(Object.keys(editor.config.display_views).length, 0, 'early select has no data');
            // parsed fires after ModelProject properties are merged.
            project.arg_weaponry_display = ARGWO.displayConfig.exportDocument(
                ARGWO.displayConfig.importJson(exampleDisplay).config);
            editor.projectLoaded();
            same(editor.config.display_views.gui.translation, [1.25, -1.75, 0]);
            same(Project.display_settings.gui.translation, [1.25, -1.75, 0], 'native hydrated after parse');
        });
    });

    /* ---------- ADS constraint / placement math ---------- */

    test('ADS retention follows AdsConstraint exactly', () => {
        const math = ARGWO.adsMath;
        near(math.retention(-0.4), 0.4, 'abs value');
        near(math.retention(1.7), 1, 'clamped high');
        near(math.retention(-2), 1, 'clamped low magnitude');
        equal(math.retention(NaN), 0);
        same(math.rotationRetention([2, -4, 0], [1, 2, 30]), [1, 1, 1], 'authored plus animated');
        same(math.rotationRetention([2, -0.4, 0], null), [1, 0.4, 0], 'missing animated channel is zero');
        same(math.positionRetention([-2, 0.5, 3]), [1, 0.5, 1], 'position retention');
        same(math.positionRetention(null), [0, 0, 0], 'missing position channel is zero');
        near(math.correctValue(10, 0.2, 0.5), 6, 'correct formula');
        near(math.correctValue(10, 1, 0.5), 10, 'retention 1 untouched');
        near(math.correctValue(10, 0.2, 0), 10, 'progress 0 untouched');
    });

    test('AdsConstraint corrects base and camera but never ads_offset or scale', () => {
        const math = ARGWO.adsMath;
        const pose = {
            bones: {
                base: { rotation: [10, -10, 0], position: [2, -2, 0], scale: [2, 2, 2] },
                ads_offset: { rotation: [0.2, 0.4, 0], position: [0.5, 0, 0], scale: [9, 9, 9] },
                camera: { rotation: [4, 4, 0], position: [1, 0, 0], scale: null },
                other: { rotation: [1, 2, 3], position: null, scale: null }
            }
        };
        const model = { hasBase: true, hasAdsOffset: true, adsOffsetAuthoredRotation: [0, 0, 0] };
        const result = math.applyConstraint(pose, model, {
            progress: 0.5, cameraEnabled: true, cameraRetention: 'ads_offset'
        });
        assert(result.changed, 'constraint changed the pose');
        same(result.rotationRetention, [0.2, 0.4, 0], 'rotation retention');
        same(result.positionRetention, [0.5, 0, 0], 'position retention');
        same(result.bones.base.rotation, [6, -7, 0]);
        same(result.bones.base.position, [1.5, -1, 0]);
        same(result.bones.base.scale, [2, 2, 2], 'scale is not a retention channel');
        same(result.bones.ads_offset, pose.bones.ads_offset, 'ads_offset itself is untouched');
        same(result.bones.camera.rotation, [2.4, 2.8, 0]);
        same(result.bones.other, pose.bones.other, 'unrelated bones untouched');

        const modifier = math.applyConstraint(pose, model, {
            progress: 1, cameraEnabled: true, cameraRetention: 0.5
        });
        same(modifier.bones.camera.rotation, [2, 2, 0], 'camera_constraint_modifier applies to all six axes');
        equal(modifier.cameraRetention, 0.5);

        const noOffset = math.applyConstraint(pose,
            { hasBase: true, hasAdsOffset: false, adsOffsetAuthoredRotation: [0, 0, 0] },
            { progress: 1, cameraEnabled: false });
        equal(noOffset.changed, false, 'a model without ads_offset is not corrected');
        same(noOffset.bones.base, pose.bones.base);

        const override = math.applyConstraint(pose, model, {
            progress: 1, cameraEnabled: false,
            offsetOverride: { rotation: [0.1, 0.1, 0.1], position: [0, 0, 0] }
        });
        same(override.rotationRetention, [0.1, 0.1, 0.1], 'explicit ADS retention override');

        const fallback = math.applyConstraint({
            bones: { base: { rotation: [10, 0, 0], position: null, scale: null } }
        }, { hasBase: true, hasAdsOffset: true, adsOffsetAuthoredRotation: [0, 0, 0] }, {
            progress: 1, cameraEnabled: false,
            offsetOverride: { rotation: [0.25, 0.5, 0], position: [0, 0, 0], scale: [9, 9, 9] }
        });
        assert(fallback.offsetOverlaid, 'fallback offset is overlaid like preserveAdsRetention');
        same(fallback.bones.ads_offset.rotation, [0.25, 0.5, 0], 'fallback rotation');
        equal(fallback.bones.ads_offset.scale, null, 'overlay never takes scale');

        const unchanged = math.applyConstraint({
            bones: {
                base: { rotation: [10, 0, 0], position: null, scale: null },
                ads_offset: { rotation: [1, 0, 0], position: null, scale: null }
            }
        }, { hasBase: true, hasAdsOffset: true, adsOffsetAuthoredRotation: [0, 0, 0] },
        { progress: 1, cameraEnabled: false });
        equal(unchanged.changed, false, 'retention 1 reports no change');
        equal(unchanged.baseChanged, false, 'retention 1 does not mark base changed');
        same(unchanged.bones.base, { rotation: [10, 0, 0], position: null, scale: null });
    });

    test('anchor placement matches ViewBoneTransform in Blockbench space', () => {
        const math = ARGWO.adsMath;
        const empty = math.anchorPlacement([]);
        equal(empty.loaded, false);
        near(empty.scale, 0.42);
        same(empty.translation, [0, 0, 0]);

        const simple = math.anchorPlacement([{ origin: [8, 0, 0], rotation: [0, 0, 0] }]);
        same(simple.pivot, [8, 0, 0]);
        near(simple.translation[0], -8 * 0.42, 'pivot moved to the view origin');
        near(simple.translation[1], 0);
        near(simple.translation[2], 0);
        same(simple.quaternion, [0, 0, 0, 1]);

        const rotated = math.anchorPlacement([{ origin: [8, 0, 0], rotation: [0, 0, 90] }]);
        near(rotated.translation[0], 0, 'Z rotation maps the pivot');
        near(rotated.translation[1], 8 * 0.42, 'Z rotation maps the pivot');
        const expected = math.quatFromEulerZYX([0, 0, -90]);
        for (let index = 0; index < 4; index++) near(rotated.quaternion[index], expected[index]);

        const parented = math.anchorPlacement([
            { origin: [0, 0, 0], rotation: [0, 90, 0] },
            { origin: [8, 0, 0], rotation: [0, 0, 0] }
        ]);
        near(parented.pivot[0], 0, 'parent rotation moves the anchor pivot');
        near(parented.pivot[2], -8, 'parent rotation moves the anchor pivot');
    });

    test('placement blend interpolates translation, quaternion and scale exactly', () => {
        const math = ARGWO.adsMath;
        const hip = math.anchorPlacement([{ origin: [0, 0, 0], rotation: [0, 0, 0] }]);
        const aiming = math.anchorPlacement([{ origin: [8, 4, 0], rotation: [0, 90, 0] }]);
        same(math.blendPlacements(hip, aiming, 0), hip);
        same(math.blendPlacements(hip, aiming, 1), aiming);
        const mid = math.blendPlacements(hip, aiming, 0.5);
        near(mid.translation[0], (hip.translation[0] + aiming.translation[0]) / 2);
        near(mid.translation[1], (hip.translation[1] + aiming.translation[1]) / 2);
        near(mid.scale, 0.42);
        near(Math.hypot(...mid.quaternion), 1, 'unit quaternion');
    });

    test('the ARG Animated Model entry delegates to the native Bedrock format', () => {
        const saved = {
            ModelFormat: global.ModelFormat,
            Formats: global.Formats,
            newProject: global.newProject,
            Project: global.Project,
            Format: global.Format,
            Group: global.Group,
            Modes: global.Modes,
            Blockbench: global.Blockbench,
            StartScreen: global.StartScreen,
            property: ARGWO.displayProjectProperty
        };
        const fakeProject = { name: '', geometry_name: '', saved: true, display_settings: {} };
        let createdWith = null;
        let editSelected = false;
        let setCalled = false;
        let deleteCalled = false;
        let openPanelCount = 0;
        let refreshCount = 0;
        try {
            global.Formats = {};
            global.ModelFormat = function FakeFormat(id, data) {
                Object.assign(this, data);
                this.id = id;
                this.type = 'format';
                this.delete = () => { delete global.Formats[id]; deleteCalled = true; };
                global.Formats[id] = this;
            };
            global.newProject = id => { createdWith = id; global.Project = fakeProject; return true; };
            global.Group = function FakeGroup(data) { Object.assign(this, data); };
            global.Group.all = [];
            global.Group.prototype.init = function () { global.Group.all.push(this); return this; };
            global.Group.prototype.getTypeBehavior = () => true;
            global.Group.prototype.createUniqueName = function () { return this; };
            global.Modes = { options: { edit: { select() { editSelected = true; } } } };
            global.Blockbench = { showQuickMessage() {}, showMessageBox() {} };
            global.StartScreen = {
                vue: {
                    selected_format_id: '',
                    $set() { setCalled = true; },
                    $delete() {}
                }
            };
            ARGWO.displayProjectProperty = {
                register() {},
                ensure(project) { project.arg_weaponry_display = {}; }
            };

            const runtime = {
                openPanel() { openPanelCount++; },
                refresh() { refreshCount++; }
            };
            const format = ARGWO.newProjectEntry.register(runtime);
            assert(format, 'format returned');
            equal(format.id, ARGWO.ARG_FORMAT_ID);
            equal(format.category, 'minecraft', 'Minecraft section');
            equal(format.show_on_start_screen, true);
            assert(String(format.icon).startsWith('data:image/svg'), 'ARG icon');
            assert(setCalled, 'start screen reactivity updated');
            assert(typeof format.convertTo === 'function', 'native conversion destination method');

            // The native dialog options loop is: Formats[id] where id !== Format.id && can_convert_to.
            global.Project = fakeProject;
            global.Format = { id: 'bedrock' };
            const destinations = {};
            for (const id in global.Formats) {
                const candidate = global.Formats[id];
                if (id !== global.Format.id && candidate.can_convert_to) destinations[id] = candidate.name;
            }
            equal(destinations[ARGWO.ARG_FORMAT_ID], 'ARG Animated Model',
                'ARG Animated Model is offered by the native Convert Project dialog for Bedrock Entity');

            global.Format = { id: 'bedrock_block' };
            const blockDestinations = {};
            for (const id in global.Formats) {
                const candidate = global.Formats[id];
                if (id !== global.Format.id && candidate.can_convert_to) blockDestinations[id] = candidate.name;
            }
            equal(blockDestinations[ARGWO.ARG_FORMAT_ID], 'ARG Animated Model',
                'ARG Animated Model is offered for a hybrid Bedrock Block source');

            global.Format = { id: 'java_block' };
            equal(format.can_convert_to, false, 'not offered for an unsupported source format');
            global.Format = { id: 'free' };
            equal(format.can_convert_to, true, 'offered for a Generic Model source');
            global.Format = { id: 'bedrock' };
            equal(format.can_convert_to, true, 'offered again for Bedrock Entity');

            assert(format.new(), 'create returned true');
            equal(createdWith, 'bedrock', 'delegates to the real Bedrock format');
            assert(fakeProject.arg_weaponry_display, 'ARG property initialized');
            equal(fakeProject.geometry_name, 'arg_weapon');
            equal(global.Group.all.length, 0, 'a new ARG project does not invent a base bone');
            assert(editSelected, 'opened in Edit mode');

            // The native destination must invoke the same conversion implementation as the menu.
            delete fakeProject.arg_weaponry_project;
            fakeProject.geometry_name = 'rifle';
            fakeProject.name = 'rifle';
            fakeProject.saved = true;
            const converted = format.convertTo();
            equal(Boolean(converted && converted.ok), true, 'native destination converted through the shared command');
            equal(fakeProject.arg_weaponry_project, true, 'persistent ARG marker applied by the shared conversion');
            assert(openPanelCount > 0 && refreshCount > 0, 'shared conversion refreshed the ARG UI');

            ARGWO.newProjectEntry.unregister();
            assert(deleteCalled, 'format deleted on unload');
            assert(!global.Formats[ARGWO.ARG_FORMAT_ID], 'format removed');
        } finally {
            ARGWO.newProjectEntry.unregister();
            global.ModelFormat = saved.ModelFormat;
            global.Formats = saved.Formats;
            global.newProject = saved.newProject;
            global.Project = saved.Project;
            global.Format = saved.Format;
            global.Group = saved.Group;
            global.Modes = saved.Modes;
            global.Blockbench = saved.Blockbench;
            global.StartScreen = saved.StartScreen;
            ARGWO.displayProjectProperty = saved.property;
        }
    });


    test('Meshy-dependent geometry is detected and the native destination covers hybrid sources', () => {
        const conversion = ARGWO.projectConversion;
        const savedMeshy = ARGWO.meshy;
        const saved = { Project: global.Project, Format: global.Format };
        const project = {
            name: 'Meshy weapon',
            format: { id: 'bedrock' },
            elements: [{ type: 'mesh' }, { type: 'cube' }, { type: 'mesh' }]
        };
        const counts = { bones: 2, animations: 1, textures: 1, elements: 3 };
        const meshCounter = p => (p && p.elements ? p.elements.filter(e => e.type === 'mesh').length : 0);
        try {
            ARGWO.meshy = { polygonMeshCount: meshCounter, active: () => false };
            const missing = conversion.inspect(project, { id: 'bedrock' }, counts);
            equal(missing.meshy.required, true);
            equal(missing.meshy.active, false);
            equal(missing.meshy.meshCount, 2);
            assert(missing.meshy.warning.includes('polygon mesh'), 'clear Meshy warning');
            assert(missing.warnings.some(w => w.includes('Meshy')), 'warning is part of the conversion report');
            assert(missing.preserved.geometry, 'mesh data remains preserved');

            ARGWO.meshy = { polygonMeshCount: meshCounter, active: () => true };
            const present = conversion.inspect(project, { id: 'bedrock' }, counts);
            equal(present.meshy.warning, null, 'no warning when Meshy is active');

            global.Project = project;
            global.Format = { id: 'bedrock' };
            equal(conversion.nativeDestinationAvailable(), true,
                'native destination available for Bedrock Entity with Meshy data');
            global.Format = { id: 'free' };
            equal(conversion.nativeDestinationAvailable(), true,
                'native destination available for Generic Model sources');
            global.Format = { id: 'bedrock_block' };
            equal(conversion.nativeDestinationAvailable(), true,
                'native destination available for Bedrock Block sources');
            global.Format = { id: 'java_block' };
            equal(conversion.nativeDestinationAvailable(), false, 'native destination hidden for Java Block');
            global.Project = null;
            equal(conversion.nativeDestinationAvailable(), false, 'native destination hidden without a project');
        } finally {
            ARGWO.meshy = savedMeshy;
            global.Project = saved.Project;
            global.Format = saved.Format;
        }
    });

    test('camera orientation reproduces CameraBoneAnimation in Blockbench space', () => {
        const math = ARGWO.adsMath;
        const chain = [{ name: 'root', rotation: [0, 0, 0] }, { name: 'camera', rotation: [0, 0, 0] }];
        const pose = { bones: { camera: { rotation: [0, 0, 10], position: [1, 2, 3], scale: null } } };
        const result = math.cameraOrientation(chain, pose);
        const animated = math.quatFromEulerZYX([0, 0, 10]);
        for (let index = 0; index < 4; index++) near(result.orientationChange[index], animated[index]);
        const inverse = math.quatInverse(animated);
        for (let index = 0; index < 4; index++) near(result.viewRotation[index], inverse[index]);
        near(result.viewRotation[2], -Math.sin(5 * Math.PI / 180));
        near(result.viewRotation[3], Math.cos(5 * Math.PI / 180));
        const position = math.cameraPosition(pose.bones.camera);
        same(position.model, [1, 2, 3]);
        near(position.blocks[0], 1 * 0.42 / 16);

        const parent = math.quatFromEulerZYX([0, 90, 0]);
        const child = math.quatFromEulerZYX([0, 0, 10]);
        const expectedD = math.quatMultiply(math.quatMultiply(parent, child), math.quatInverse(parent));
        const parented = math.cameraOrientation([
            { name: 'root', rotation: [0, 90, 0] },
            { name: 'camera', rotation: [0, 0, 0] }
        ], { bones: { camera: { rotation: [0, 0, 10], position: null, scale: null } } });
        for (let index = 0; index < 4; index++) near(parented.orientationChange[index], expectedD[index]);
    });

    test('clip classification keeps reload and action retention rules separate', () => {
        const math = ARGWO.adsMath;
        equal(math.clipKind('anim.model.reload'), 'reload');
        equal(math.clipKind('anim.model.reload_empty'), 'reload');
        equal(math.clipKind('anim.model.fire'), 'action');
        equal(math.clipKind('anim.model.inspect'), 'action');
        equal(math.clipKind('anim.model.idle'), 'ads');
        equal(math.clipKind('anim.model.walk_aiming'), 'ads');
        equal(math.clipKind('anim.model.static'), 'other');
    });

    test('the ADS panel exposes controls and read-only inspection without duplicating model transforms', () => {
        const template = ARGWO.adsPanelTemplate;
        assert(template && template.length > 0, 'ADS template loaded');
        assert(template.includes('Hip-fire') && template.includes('>ADS<'), 'hip/ADS controls');
        assert(template.includes('Reset preview') && template.includes('Default pose'), 'reset controls');
        assert(template.includes('Refresh preview'), 'refresh control');
        assert(template.includes('Animation'), 'animation selector');
        assert(template.includes('Play') && template.includes('Pause') && template.includes('Restart'),
            'native playback controls');
        assert(template.includes('cameraLink') && template.includes('Link Camera to Preview'),
            'Cameras-plugin link status/integration');
        assert(template.includes('base') && template.includes('ads_offset') && template.includes('camera'), 'bone inspection');
        assert(template.includes('default_view') && template.includes('aiming_view'), 'placement anchors');
        assert(template.includes('Camera constraint'), 'camera correction section');
        assert(!template.includes('Set base') && !template.includes('Edit bone'), 'no model transform editor');
    });


    test('ADS research records the exact contract', () => {
        const ads = ARGWO.ads.ADS;
        equal(ads.bones.master, 'base');
        equal(ads.bones.retention, 'ads_offset');
        equal(ads.sustainedRecoil.independent, true);
        assert(ads.correction.formula.includes('animated * (retention - 1) * adsProgress'), 'correction formula');
        assert(ads.renderOrder.length >= 8, 'render order stages');
        assert(ads.reloadRule.summary.includes('owns its authored ads_offset'), 'reload authority');
    });

    test('animation research records interpolation and reload groups', () => {
        const animation = ARGWO.animation.ANIMATION;
        includes(animation.channelKinds, 'rotation');
        includes(animation.channelKinds, 'position');
        includes(animation.channelKinds, 'scale');
        assert(animation.interpolation.catmullRom.includes('either endpoint'), 'Catmull-Rom rule');
        assert(animation.reload.retention.includes('ads_offset'), 'reload retention');
    });

    test('complete weapon export plan remains explicitly blocked', () => {
        equal(ARGWO.exporter.EXPORT.blocked, true);
        equal(ARGWO.exporter.EXPORT.individual.length, 4);
        assert(ARGWO.exporter.EXPORT.safety.some(line => line.includes('Never overwrite')), 'overwrite safety');
    });

    test('plugin settings are unique and use supported Blockbench types', () => {
        const descriptors = ARGWO.settings.DESCRIPTORS;
        assert(descriptors.length >= 5, 'settings count');
        const ids = new Set();
        for (const descriptor of descriptors) {
            assert(!ids.has(descriptor.id), 'duplicate setting id ' + descriptor.id);
            ids.add(descriptor.id);
            assert(['toggle', 'text', 'number', 'select'].includes(descriptor.type), 'supported type');
            equal(descriptor.category, 'export');
        }
        equal(ARGWO.settings.descriptor('arg_weaponry_default_namespace').value, 'arg_pack');
    });

    test('project conversion supports Bedrock Entity and reports incompatible formats', () => {
        const conversion = ARGWO.projectConversion;
        const project = { name: 'My Rifle', format: { id: 'bedrock' } };
        const supported = conversion.inspect(project, { id: 'bedrock' },
            { bones: 4, animations: 2, textures: 1, elements: 12 });
        equal(supported.supported, true);
        equal(supported.canConvert, true);
        equal(supported.destructive, false, 'Bedrock Entity conversion does not change the format');
        same(supported.counts, { bones: 4, animations: 2, textures: 1, elements: 12 });
        equal(supported.preserved.geometry, true);
        equal(supported.preserved.animations, true);
        equal(supported.limitations.length, 0);
        equal(supported.warnings.length, 0);

        const generic = conversion.inspect({ name: 'Gun', elements: [{ type: 'cube' }] }, { id: 'free' },
            { bones: 3, animations: 1, textures: 1, elements: 1 });
        equal(generic.supported, true);
        equal(generic.canConvert, true, 'a cube-only Generic Model is convertible');
        equal(generic.destructive, true);
        equal(generic.formatChange, true);
        equal(generic.geometry.cubes, 1);
        equal(generic.geometry.meshes, 0);
        equal(generic.limitations.length, 0);

        const block = conversion.inspect({
            name: 'Block',
            elements: [{ type: 'cube' }, { type: 'mesh' }, { type: 'mesh' }]
        }, { id: 'bedrock_block' }, { bones: 4, animations: 0, textures: 1, elements: 3 });
        equal(block.supported, true);
        equal(block.canConvert, true, 'Bedrock Block meshes survive the native Block -> Entity migration');
        equal(block.geometry.cubes, 1);
        equal(block.geometry.meshes, 2);
        equal(block.geometry.mixed, true);
        equal(block.limitations.length, 0);

        const java = conversion.inspect({ name: 'Java' }, { id: 'java_block' });
        equal(java.supported, false);
        equal(java.canConvert, false);
        assert(java.limitations[0].includes('Java block'), 'Java limitation is reported');

        const missing = conversion.inspect(null, { id: 'bedrock' });
        equal(missing.hasProject, false);
        equal(missing.supported, false);
        equal(missing.projectName, '');
    });

    test('conversion marks ARG identity without rewriting geometry, bones or display data', () => {
        const conversion = ARGWO.projectConversion;
        const views = { gui: { translation: [1.25, -1.75, 0] } };
        const project = {
            name: 'M100 DMR',
            geometry_name: 'm100',
            saved: true,
            arg_weaponry_display: { display_views: views },
            groups: [{ name: 'base' }, { name: 'ads_offset' }],


            animations: [{ name: 'anim.model.idle' }]
        };
        const bonesBefore = JSON.stringify(project.groups);
        const animationsBefore = JSON.stringify(project.animations);
        const displayBefore = JSON.stringify(project.arg_weaponry_display);

        const result = conversion.apply(project);
        equal(result.ok, true);
        equal(project.arg_weaponry_project, true, 'persistent marker applied');
        equal(ARGWO.argProject.isArgProject(project), true);
        equal(JSON.stringify(project.arg_weaponry_display), displayBefore, 'existing display document kept');
        equal(project.name, 'M100 DMR', 'project name untouched');
        equal(project.geometry_name, 'm100', 'geometry identifier untouched');
        equal(JSON.stringify(project.groups), bonesBefore, 'bones untouched');
        equal(JSON.stringify(project.animations), animationsBefore, 'animations untouched');
        equal(project.saved, false, 'the marker is dirty so it will be saved');

        const fresh = { name: 'Fresh', saved: true };
        const created = conversion.apply(fresh);
        equal(created.createdDisplay, true);
        assert(fresh.arg_weaponry_display && typeof fresh.arg_weaponry_display === 'object', 'display storage created');
        equal(ARGWO.argProject.isArgProject(fresh), true);
    });



    test('hybrid projects use native Bedrock migration and unsafe sources are blocked before changes', () => {
        const conversion = ARGWO.projectConversion;
        const saved = {
            Project: global.Project,
            Format: global.Format,
            Formats: global.Formats,
            Blockbench: global.Blockbench,
            Texture: global.Texture,
            Group: global.Group,
            meshy: ARGWO.meshy
        };
        let nativeCalls = 0;
        const meshCounter = project => (project && project.elements
            ? project.elements.filter(element => element.type === 'mesh').length : 0);
        try {
            global.Blockbench = { showMessageBox() {}, showQuickMessage() {} };
            global.Formats = {
                bedrock: {
                    id: 'bedrock',
                    convertTo() {
                        nativeCalls++;
                        global.Format = { id: 'bedrock' };
                    }
                }
            };
            ARGWO.meshy = { polygonMeshCount: meshCounter, active: () => false };

            const hybrid = {
                name: 'AK74M',
                saved: true,
                elements: [{ type: 'cube' }, { type: 'mesh' }, { type: 'mesh' }]
            };
            global.Project = hybrid;
            global.Format = { id: 'bedrock_block' };
            global.Group = { all: [{ children: [{ type: 'cube' }, { type: 'mesh' }] }] };
            const analysis = conversion.inspect(hybrid, { id: 'bedrock_block' });
            equal(analysis.canConvert, true, 'Bedrock Block hybrid conversion is safe');
            equal(analysis.geometry.cubes, 1);
            equal(analysis.geometry.meshes, 2);
            equal(analysis.geometry.mixed, true);
            equal(analysis.geometry.bonesWithBoth, 1, 'a bone can carry both kinds');

            const converted = conversion.convert(null, { skipConfirmation: true });
            equal(converted.ok, true);
            equal(converted.convertedFrom, 'Bedrock Block Model');
            equal(nativeCalls, 1, 'the native Bedrock conversion ran exactly once');
            equal(global.Format.id, 'bedrock');
            equal(hybrid.arg_weaponry_project, true, 'ARG marker applied after migration');

            const generic = {
                name: 'Generic Hybrid',
                saved: true,
                elements: [{ type: 'cube' }, { type: 'mesh' }]
            };
            global.Project = generic;
            global.Format = { id: 'free' };
            const blocked = conversion.convert(null, { skipConfirmation: true });
            equal(blocked.ok, false);
            equal(blocked.reason, 'blocked');
            equal(nativeCalls, 1, 'the blocked Generic Model was not migrated');
            assert(blocked.analysis.blocking.some(reason => reason.includes('Meshy')),
                'the Meshy blocker explains the missing plugin');

            ARGWO.meshy = { polygonMeshCount: meshCounter, active: () => true };
            const allowed = conversion.convert(null, { skipConfirmation: true });
            equal(allowed.ok, true, 'Generic Model meshes convert when Meshy is active');
            equal(nativeCalls, 2);

            const multiTexture = {
                name: 'Multi texture',
                saved: true,
                elements: [{ type: 'cube' }]
            };
            global.Project = multiTexture;
            global.Format = { id: 'free' };
            global.Texture = { all: [{ width: 16, height: 16 }, { width: 16, height: 16 }] };
            const textureBlocked = conversion.inspect(multiTexture, { id: 'free' });
            equal(textureBlocked.canConvert, false);
            assert(textureBlocked.blocking.some(reason => reason.includes('2 textures')),
                'multiple textures are reported instead of merged silently');

            const bedrockMulti = conversion.inspect(multiTexture, { id: 'bedrock' });
            equal(bedrockMulti.canConvert, true,
                'an existing Bedrock Entity project can still be marked without a format change');
            assert(bedrockMulti.warnings.some(reason => reason.includes('2 textures')),
                'multiple textures are still reported for the mark-only path');

            const unsupported = {
                name: 'Spline',
                saved: true,
                elements: [{ type: 'cube' }, { type: 'spline' }]
            };
            const unsupportedReport = conversion.inspect(unsupported, { id: 'free' });
            equal(unsupportedReport.canConvert, false);
            assert(unsupportedReport.blocking.some(reason => reason.includes('spline')),
                'unsupported element types are reported before conversion');
        } finally {
            global.Project = saved.Project;
            global.Format = saved.Format;
            global.Formats = saved.Formats;
            global.Blockbench = saved.Blockbench;
            global.Texture = saved.Texture;
            global.Group = saved.Group;
            ARGWO.meshy = saved.meshy;
        }
    });


    test('camera elements are editor metadata, not unsupported weapon geometry', () => {
        const conversion = ARGWO.projectConversion;
        const saved = { Format: global.Format, Texture: global.Texture };
        try {
            global.Format = { id: 'bedrock' };
            global.Texture = undefined;
            const project = {
                name: 'Camera hybrid',
                elements: [
                    { type: 'cube', uuid: 'cube' },
                    { type: 'mesh', uuid: 'mesh' },
                    { type: 'camera', uuid: 'camera', name: 'shot_camera', parent: null }
                ]
            };
            const analysis = conversion.inspect(project, { id: 'bedrock' },
                { bones: 3, animations: 1, textures: 1, elements: 3 });
            equal(analysis.canConvert, true, 'camera data does not reject the project');
            equal(analysis.blocking.length, 0);
            equal(analysis.geometry.cameras.length, 1);
            equal(analysis.geometry.unsupportedTypes.length, 0);
            equal(analysis.preserved.cameras, true);
            assert(analysis.warnings.some(warning => warning.includes('camera element')),
                'camera preservation/export exclusion is reported');
            equal(analysis.integrations.cameras.elements, 1);

            const unknown = {
                name: 'Unknown plugin data',
                elements: [{ type: 'cube' }, { type: 'plugin_thing' }]
            };
            const unknownAnalysis = conversion.inspect(unknown, { id: 'free' });
            equal(unknownAnalysis.canConvert, false, 'unknown plugin element data is not silently ignored');
            assert(unknownAnalysis.blocking.some(reason => reason.includes('plugin_thing')));
        } finally {
            global.Format = saved.Format;
            global.Texture = saved.Texture;
        }
    });


    test('stitched atlas UV spaces are repaired and rescaled without touching pixels', () => {
        const conversion = ARGWO.projectConversion;
        const saved = { Format: global.Format, Texture: global.Texture, UVSizeUtil: global.UVSizeUtil };
        try {
            const texture = {
                uuid: 'atlas',
                name: 'stiched_texture',
                width: 1026,
                height: 1283,
                uv_width: 1026,
                uv_height: 1283,
                frameCount: 1,
                wrap_mode: 'limited',
                source: 'data:image/png;base64,AAAA'
            };
            global.Texture = { all: [texture] };
            global.Format = { id: 'bedrock', per_texture_uv_size: false };
            const repaired = {
                texture_width: 16,
                texture_height: 16,
                elements: [{ type: 'cube', box_uv: false, faces: { north: { uv: [0, 0, 1026, 1283] } } }]
            };
            const repair = conversion.normalizeTextureSpace(repaired);
            equal(repair.repaired, true, 'UV extents larger than the project resolution repair the UV space');
            equal(repaired.texture_width, 1026);
            equal(repaired.texture_height, 1283);
            equal(texture.width, 1026, 'atlas pixel width is untouched');
            equal(texture.source, 'data:image/png;base64,AAAA', 'atlas pixels are untouched');

            const compact = {
                texture_width: 16,
                texture_height: 16,
                elements: [{ type: 'cube', box_uv: false, faces: { north: { uv: [0, 0, 9.9, 15.1] } } }]
            };
            const compactResult = conversion.normalizeTextureSpace(compact);
            equal(compactResult.repaired, false, 'UVs authored in the existing 16-unit space are not inflated');
            equal(compact.texture_width, 16);
            equal(compact.texture_height, 16);

            global.Format = { id: 'free', per_texture_uv_size: true };
            global.UVSizeUtil = {
                calls: 0,
                adjustProjectResolution(width, height, scale) {
                    this.calls++;
                    equal(scale, true, 'UVs are rescaled explicitly');
                    scalable.texture_width = width;
                    scalable.texture_height = height;
                    texture.uv_width = width;
                    texture.uv_height = height;
                }
            };
            const scalable = {
                texture_width: 16,
                texture_height: 16,
                elements: [{ type: 'mesh', faces: { f: { uv: { 0: [0, 0], 1: [16, 16] } } } }]
            };
            texture.uv_width = 16;
            texture.uv_height = 16;
            const scale = conversion.normalizeTextureSpace(scalable);
            equal(scale.scaled, true, 'a per-texture UV atlas with a different image resolution is rescaled');
            equal(global.UVSizeUtil.calls, 1);
            equal(scalable.texture_width, 1026);
            equal(scalable.texture_height, 1283);
            equal(texture.source, 'data:image/png;base64,AAAA', 'rescaling never regenerates atlas pixels');
        } finally {
            global.Format = saved.Format;
            global.Texture = saved.Texture;
            if (saved.UVSizeUtil === undefined) delete global.UVSizeUtil;
            else global.UVSizeUtil = saved.UVSizeUtil;
        }
    });


    test('native migration guard restores cameras, atlas metadata and plugin root fields', () => {
        const conversion = ARGWO.projectConversion;
        const saved = {
            Project: global.Project,
            Format: global.Format,
            Formats: global.Formats,
            Texture: global.Texture,
            Animation: global.Animation,
            Canvas: global.Canvas,
            Blockbench: global.Blockbench,
            Group: global.Group,
            meshy: ARGWO.meshy
        };
        const makeElement = (type, data) => Object.assign({
            type,
            getSaveCopy() { return Object.assign({ type: this.type }, data); },
            extend(values) { Object.assign(this, values); }
        }, data);
        try {
            const cube = makeElement('cube', { uuid: 'cube', from: [0, 0, 0], to: [1, 1, 1], faces: { north: { uv: [0, 0, 9.9, 15.1] } } });
            const mesh = makeElement('mesh', { uuid: 'mesh', vertices: {}, faces: {} });
            const camera = makeElement('camera', {
                uuid: 'camera', name: 'shot_camera', position: [1, 2, 3], rotation: [4, 5, 6],
                fov: 70, aspect_ratio: [16, 9], linked_preview: 'preview', camera_linked: true, visibility: true
            });
            const texture = {
                uuid: 'atlas', name: 'stiched_texture', width: 1026, height: 1283,
                uv_width: 1026, uv_height: 1283, frameCount: 1, wrap_mode: 'limited',
                source: 'data:image/png;base64,AAAA'
            };
            const project = {
                name: 'Camera atlas hybrid',
                texture_width: 16,
                texture_height: 16,
                elements: [cube, mesh, camera],
                unhandled_root_fields: { third_party: { keep: true } }
            };
            global.Project = project;
            global.Format = { id: 'free', per_texture_uv_size: true };
            global.Texture = { all: [texture] };
            global.Animation = { all: [] };
            global.Group = { all: [] };
            global.Canvas = { updateAllUVs() {} };
            global.Blockbench = { showMessageBox() {}, showQuickMessage() {} };
            ARGWO.meshy = { polygonMeshCount: () => 1, active: () => true };
            global.Formats = {
                bedrock: {
                    id: 'bedrock',
                    convertTo() {
                        camera.fov = 1;
                        camera.visibility = false;
                        texture.uv_width = 16;
                        texture.uv_height = 16;
                        project.texture_width = 1026;
                        project.texture_height = 1283;
                        project.unhandled_root_fields = {};
                        global.Format = { id: 'bedrock' };
                    }
                }
            };
            const result = conversion.convert(null, { skipConfirmation: true });
            equal(result.ok, true);
            equal(camera.fov, 70, 'camera FOV restored');
            equal(camera.visibility, true, 'camera visibility restored');
            equal(camera.position[2], 3, 'camera position preserved');
            equal(texture.uv_width, 1026, 'atlas UV metadata restored');
            equal(texture.source, 'data:image/png;base64,AAAA', 'atlas pixels untouched');
            equal(project.texture_width, 16, 'project UV resolution remains the authored 16-unit space');
            equal(project.unhandled_root_fields.third_party.keep, true, 'unknown root plugin data preserved');
            equal(result.restoration.restoredCameras, 1);
            equal(result.restoration.changedTextures.length, 0);
        } finally {
            global.Project = saved.Project;
            global.Format = saved.Format;
            global.Formats = saved.Formats;
            global.Texture = saved.Texture;
            global.Animation = saved.Animation;
            global.Canvas = saved.Canvas;
            global.Blockbench = saved.Blockbench;
            global.Group = saved.Group;
            ARGWO.meshy = saved.meshy;
        }
    });

    test('ARG Display reuses the native Display mode and only relabels/reorders it for ARG projects', () => {
        const saved = {
            Modes: global.Modes,
            Vue: global.Vue,
            Project: global.Project,
            Format: global.Format,
            Blockbench: global.Blockbench
        };
        const originalCondition = () => false;
        const display = { id: 'display', name: 'Display', condition: originalCondition };
        const options = {
            edit: { id: 'edit', name: 'Edit' },
            paint: { id: 'paint', name: 'Paint' },
            display,
            animate: { id: 'animate', name: 'Animate' }
        };
        options[ARGWO.ADS_MODE_ID] = { id: ARGWO.ADS_MODE_ID, name: 'ARG ADS' };
        let forceUpdates = 0;
        try {
            global.Vue = { set(object, key, value) { object[key] = value; }, delete(object, key) { delete object[key]; } };
            global.Modes = { options, vue: { $forceUpdate() { forceUpdates++; } } };
            global.Blockbench = { on() { return { delete() {} }; } };
            global.Format = { id: 'bedrock' };
            global.Project = { name: 'Rifle', arg_weaponry_project: true };

            const toolbar = ARGWO.displayToolbar.create({ openDisplayPanel() {} });
            assert(toolbar.install(), 'toolbar installed');
            same(Object.keys(options), ['edit', 'paint', 'animate', ARGWO.ADS_MODE_ID, 'display'],
                'ARG Display is the last tab, after ARG ADS');
            equal(options.display, display, 'the native Display mode object is reused, not replaced');
            equal(display.name, 'ARG Display');
            equal(display.condition(), true, 'Bedrock Entity projects expose ARG Display even though Format.display_mode is false');
            assert(forceUpdates > 0, 'mode selector reactivity updated');
            equal(toolbar.state().active, true);

            global.Project = { name: 'Ordinary Bedrock model' };
            toolbar.refresh();
            equal(display.name, 'Display', 'ordinary projects keep the native label');
            equal(display.condition(), false, 'ordinary Bedrock projects keep the native hidden Display condition');
            same(Object.keys(options), ['edit', 'paint', 'display', 'animate', ARGWO.ADS_MODE_ID],
                'ordinary projects keep the native tab order');
            equal(toolbar.state().active, false);

            global.Project = { name: 'Rifle', arg_weaponry_project: true };
            global.Format = { id: 'free' };
            toolbar.refresh();
            equal(display.name, 'Display', 'only Bedrock Entity projects expose ARG Display');

            toolbar.dispose();
            equal(display.name, 'Display', 'label restored on unload');
            equal(display.condition, originalCondition, 'original Display condition restored on unload');
            same(Object.keys(options), ['edit', 'paint', 'display', 'animate', ARGWO.ADS_MODE_ID],
                'tab order restored on unload');
        } finally {
            global.Modes = saved.Modes;
            global.Vue = saved.Vue;
            global.Project = saved.Project;
            global.Format = saved.Format;
            global.Blockbench = saved.Blockbench;
        }
    });

    test('the ARG Display panel is a companion, not a second workspace', () => {
        const template = ARGWO.displayPanelTemplate;
        assert(!template.includes('Open Display mode'), 'no duplicate workspace launcher');
        assert(!template.includes('Open ARG Display'), 'no second ARG Display entry point');
        assert(template.includes('ARG Display'), 'names the toolbar workspace');
        assert(!/ak74m/i.test(template), 'no hardcoded demonstration model');
        assert(template.includes('@click="exportFile"') && template.includes('@click="importFile"'),
            'import/export preserved');
        assert(template.includes('configuredContexts') && template.includes('contexts'), 'all ARG contexts preserved');
    });

    const failures = results.filter(entry => !entry.ok);
    const summary = {
        passed: results.length - failures.length,
        failed: failures.length,
        total: results.length,
        results
    };
    global.ARGWO_TEST_RESULTS = summary;

    const lines = [];
    for (const entry of results) {
        lines.push((entry.ok ? 'PASS ' : 'FAIL ') + entry.name);
        if (!entry.ok) lines.push('  ' + entry.error.replace(/\n/g, '\n  '));
    }
    lines.push('');
    lines.push((failures.length ? 'FAILED' : 'OK') + ' — ' + summary.passed + '/' + summary.total + ' tests passed');
    const output = lines.join('\n');
    if (global.document) {
        const node = global.document.getElementById('argwo-test-result');
        if (node) node.textContent = output;
    }
    if (typeof console !== 'undefined') {
        if (failures.length) console.error(output);
        else console.log(output);
    }
})(typeof globalThis !== 'undefined' ? globalThis : this);
