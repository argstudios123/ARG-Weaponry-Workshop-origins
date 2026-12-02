/*
 * ARG Weaponry Workshop Origins - official Blockbench companion plugin
 * Version: 0.8.0
 *
 * GENERATED FILE. Edit src/*.js, then run: python3 build.py
 * Runtime bundle for Blockbench 5.2.2 (single-script plugin loader).
 */

// ---- src/core/constants.js ----
/*
 * ARG Weaponry Workshop Origins - Blockbench companion plugin
 * Shared identity and compatibility constants.
 *
 * These values mirror the Minecraft mod source. They are not guesses:
 * - the mod id comes from gradle.properties;
 * - the pack root and subdirectories come from ContentPackScanner / the loaders;
 * - the bone names come from ModelBoneNames;
 * - the display contexts come from WeaponDisplayLoader.KNOWN_CONTEXTS.
 */
(function (global) {
    'use strict';

    const ARGWO = global.ARGWO = global.ARGWO || {};

    ARGWO.VERSION = '0.8.0';
    ARGWO.PLUGIN_ID = 'arg_weaponry_workshop_origins';
    ARGWO.PLUGIN_TITLE = 'ARG Weaponry Workshop Origins';
    ARGWO.MENU_ID = 'arg_weaponry_workshop_origins';
    ARGWO.PANEL_ID = 'arg_weaponry_workshop_origins_panel';
    ARGWO.DISPLAY_PANEL_ID = 'arg_weaponry_workshop_origins_display_panel';
    ARGWO.ADS_PANEL_ID = 'arg_weaponry_workshop_origins_ads_panel';
    ARGWO.ADS_MODE_ID = 'arg_ads';
    ARGWO.ADS_TOOL_ID = 'arg_weaponry_ads_preview_tool';
    ARGWO.ARG_FORMAT_ID = 'arg_animated_model';
    ARGWO.STYLE_ID = 'arg_weaponry_workshop_origins_styles';
    /* ARG ADS reticle. A data URL is accepted by Blockbench.getIconNode for formats and modes. */
    ARGWO.ADS_ICON = 'data:image/svg+xml;base64,PHN2ZyB4bWxucz0iaHR0cDovL3d3dy53My5vcmcvMjAwMC9zdmciIHdpZHRoPSI2NCIgaGVpZ2h0PSI2NCIgdmlld0JveD0iMCAwIDY0IDY0Ij4KPHJlY3Qgd2lkdGg9IjY0IiBoZWlnaHQ9IjY0IiByeD0iMTQiIGZpbGw9IiMxNDE4MWYiLz4KPGNpcmNsZSBjeD0iMzIiIGN5PSIzMiIgcj0iMTciIGZpbGw9Im5vbmUiIHN0cm9rZT0iI2RlOTQ0MCIgc3Ryb2tlLXdpZHRoPSI0Ii8+CjxwYXRoIGQ9Ik0zMiA4djExTTMyIDQ1djExTTggMzJoMTFNNDUgMzJoMTEiIHN0cm9rZT0iI2RlOTQ0MCIgc3Ryb2tlLXdpZHRoPSI0IiBzdHJva2UtbGluZWNhcD0icm91bmQiLz4KPGNpcmNsZSBjeD0iMzIiIGN5PSIzMiIgcj0iNC41IiBmaWxsPSIjOWRmMGI0Ii8+CjxwYXRoIGQ9Ik0yMCAyMGwtNS01TTQ0IDIwbDUtNSIgc3Ryb2tlPSIjOWRmMGI0IiBzdHJva2Utd2lkdGg9IjMiIHN0cm9rZS1saW5lY2FwPSJyb3VuZCIvPgo8L3N2Zz4=';

    ARGWO.MOD = Object.freeze({
        id: 'arg_weaponry',
        name: 'ARG Weaponry Workshop Origins',
        minecraftVersion: '26.3',
        packRoot: 'assets/arg_weaponry/weapon_packs',
        defaultPack: 'arg_default_pack',
        defaultNamespace: 'arg_pack'
    });

    ARGWO.PATHS = Object.freeze({
        /** A pack contains assets/<namespace>/... directly below its directory. */
        assetsPrefix: 'assets',
        weaponRegistry: 'weapons_registry/weapons',
        display: 'display',
        models: 'models',
        animations: 'animations',
        textures: 'textures',
        defaultAnimations: 'default_animations'
    });

    ARGWO.SUFFIXES = Object.freeze({
        json: ['.json'],
        animation: ['.json', '.animation.json'],
        texture: ['.png']
    });

    ARGWO.BONES = Object.freeze({
        base: 'base',
        adsOffset: 'ads_offset',
        camera: 'camera',
        defaultView: 'default_view',
        aimingView: 'aiming_view'
    });

    ARGWO.RESEARCH_LINKS = Object.freeze({
        displayLoader: 'common/src/main/java/com/arg_studios/arg_weaponry/client/display/WeaponDisplayLoader.java',
        displayTransform: 'common/src/main/java/com/arg_studios/arg_weaponry/client/display/DisplayTransform.java',
        displayTransformMatrix: 'common/src/main/java/com/arg_studios/arg_weaponry/client/display/DisplayTransformMatrix.java',
        geometryParser: 'common/src/main/java/com/arg_studios/arg_weaponry/weapon/model/BedrockGeometryParser.java',
        polyMeshGeometry: 'common/src/main/java/com/arg_studios/arg_weaponry/weapon/model/PolyMeshGeometry.java',
        weaponRenderer: 'common/src/main/java/com/arg_studios/arg_weaponry/client/render/WeaponRenderer.java',
        adsConstraint: 'common/src/main/java/com/arg_studios/arg_weaponry/weapon/aiming/AdsConstraint.java',
        weaponAiming: 'common/src/main/java/com/arg_studios/arg_weaponry/client/aiming/WeaponAiming.java',
        viewController: 'common/src/main/java/com/arg_studios/arg_weaponry/client/animation/WeaponViewController.java',
        firstPersonPass: 'common/src/main/java/com/arg_studios/arg_weaponry/client/render/FirstPersonWeaponPass.java'
    });

    /** The Bedrock display-context keys the mod accepts, in the loader's order. */
    ARGWO.DISPLAY_CONTEXT_IDS = Object.freeze([
        'none',
        'thirdperson_lefthand',
        'thirdperson_righthand',
        'firstperson_lefthand',
        'firstperson_righthand',
        'head',
        'gui',
        'ground',
        'fixed',
        'on_shelf'
    ]);
})(typeof globalThis !== 'undefined' ? globalThis : this);

// ---- src/core/arg-project.js ----
/*
 * Persistent ARG project identity.
 *
 * Normal Bedrock projects must stay completely outside ARG functionality. Identity is therefore an
 * explicit project marker, never a bone/mesh/geometry heuristic. The marker property is persisted in
 * the .bbmodel only when it is true, so ordinary projects do not gain an ARG field when saved.
 *
 * Legacy ARG projects from before the marker are recognized only from persisted ARG data:
 * - a non-empty arg_weaponry_display document, or
 * - the legacy ARG Animated Model geometry identifier / name.
 * Bones, mesh counts and edited geometry are deliberately not consulted.
 */
(function (global) {
    'use strict';

    const ARGWO = global.ARGWO = global.ARGWO || {};
    const PROPERTY = 'arg_weaponry_project';
    const DISPLAY_PROPERTY = 'arg_weaponry_display';
    const LEGACY_GEOMETRY_NAME = 'arg_weapon';
    const LEGACY_PROJECT_NAME = 'arg_animated_model';
    let property = null;

    function register() {
        if (property || typeof global.ModelProject === 'undefined' || typeof global.Property === 'undefined') return;
        property = new global.Property(global.ModelProject, 'boolean', PROPERTY, {
            default: false,
            exposed: false,
            label: 'ARG Project'
        });
        // Never write "arg_weaponry_project: false" into ordinary projects. Only an explicit true
        // marker is part of an ARG project's saved data.
        property.copy = function copyArgMarker(instance, target) {
            if (instance && instance[PROPERTY] === true) target[PROPERTY] = true;
        };
    }

    function isObject(value) {
        return value !== null && typeof value === 'object' && !Array.isArray(value);
    }

    function hasArgDisplayData(project) {
        const document = project && project[DISPLAY_PROPERTY];
        if (!isObject(document)) return false;
        const views = isObject(document.display_views) ? document.display_views
            : isObject(document.display) ? document.display : null;
        if (views && Object.keys(views).length) return true;
        for (const key of ['animations', 'model', 'texture', 'slot']) {
            if (typeof document[key] === 'string' && document[key].trim()) return true;
        }
        return false;
    }

    function isLegacyArgProject(project) {
        if (!project) return false;
        if (hasArgDisplayData(project)) return true;
        // The ARG Animated Model creator has always set this explicit identifier (or name). It is
        // project metadata written by ARG, not evidence read from bones or geometry.
        return project.geometry_name === LEGACY_GEOMETRY_NAME
            || project.name === LEGACY_PROJECT_NAME;
    }

    function isExplicitlyMarked(project) {
        return Boolean(project && project[PROPERTY] === true);
    }

    function isArgProject(project) {
        return isExplicitlyMarked(project) || isLegacyArgProject(project);
    }

    function mark(project) {
        if (!project) return false;
        if (project[PROPERTY] !== true) {
            project[PROPERTY] = true;
            if (project.saved) project.saved = false;
        }
        return true;
    }

    function unmark(project) {
        if (!project) return false;
        if (project[PROPERTY] !== false) {
            project[PROPERTY] = false;
            if (project.saved) project.saved = false;
        }
        return true;
    }

    function status(project) {
        return {
            marker: isExplicitlyMarked(project),
            legacy: !isExplicitlyMarked(project) && isLegacyArgProject(project),
            argProject: isArgProject(project),
            displayData: hasArgDisplayData(project)
        };
    }

    ARGWO.argProject = Object.freeze({
        PROPERTY,
        DISPLAY_PROPERTY,
        LEGACY_GEOMETRY_NAME,
        LEGACY_PROJECT_NAME,
        register,
        unregister() {
            if (property) property.delete();
            property = null;
        },
        isRegistered() {
            return Boolean(property);
        },
        isObject,
        hasArgDisplayData,
        isLegacyArgProject,
        isExplicitlyMarked,
        isArgProject,
        mark,
        unmark,
        status
    });
})(typeof globalThis !== 'undefined' ? globalThis : this);

// ---- src/core/meshy.js ----
/*
 * Optional Meshy integration.
 *
 * Meshy's plugin id is "meshy". It exposes no global API object: on load it sets
 * Formats.bedrock.meshes and Formats.bedrock_old.meshes to true and installs Bedrock codec
 * parsed/compile hooks for poly_mesh import/export; on unload it clears those flags and hooks.
 *
 * ARG Weaponry's core compatibility, display, ADS and .bbmodel workflows do not require Meshy.
 * This module detects Meshy without modifying it or the native Bedrock formats, and lets the UI
 * degrade gracefully when polygon-mesh authoring/export is unavailable.
 */
(function (global) {
    'use strict';

    const ARGWO = global.ARGWO = global.ARGWO || {};
    const PLUGIN_ID = 'meshy';
    const DEPENDENCY_OPTION = 'dependencies';

    function pluginRecord() {
        const plugins = global.Plugins;
        if (!plugins) return null;
        if (plugins.registered && plugins.registered[PLUGIN_ID]) return plugins.registered[PLUGIN_ID];
        if (Array.isArray(plugins.all)) {
            const found = plugins.all.find(entry => entry && entry.id === PLUGIN_ID);
            if (found) return found;
        }
        if (Array.isArray(plugins.installed)) {
            return plugins.installed.find(entry => entry && entry.id === PLUGIN_ID) || null;
        }
        return null;
    }

    function installed() {
        const record = pluginRecord();
        if (record && record.installed === true) return true;
        return Boolean(global.Plugins && Array.isArray(global.Plugins.installed)
            && global.Plugins.installed.some(entry => entry && entry.id === PLUGIN_ID));
    }

    function enabled() {
        const record = pluginRecord();
        return Boolean(record && record.installed === true && record.disabled !== true);
    }

    function formatFlag(formatId) {
        const format = global.Formats && global.Formats[formatId];
        return Boolean(format && format.meshes === true);
    }

    function active() {
        return enabled() && (formatFlag('bedrock') || formatFlag('bedrock_old'));
    }

    function polygonMeshCount(project) {
        const elements = project && Array.isArray(project.elements) ? project.elements : null;
        if (elements) return elements.filter(element => element && element.type === 'mesh').length;
        const meshes = global.Mesh && Array.isArray(global.Mesh.all) ? global.Mesh.all : [];
        return meshes.length;
    }

    function status(project) {
        return {
            pluginId: PLUGIN_ID,
            dependencyOption: DEPENDENCY_OPTION,
            found: Boolean(pluginRecord()),
            installed: installed(),
            enabled: enabled(),
            active: active(),
            bedrockMeshes: formatFlag('bedrock'),
            bedrockOldMeshes: formatFlag('bedrock_old'),
            nativeTextureMeshes: Boolean(global.Formats && global.Formats.bedrock
                && global.Formats.bedrock.texture_meshes === true),
            polygonMeshCount: polygonMeshCount(project)
        };
    }

    function label(project) {
        const state = status(project);
        if (state.active) return 'Active — polygon mesh support enabled';
        if (state.installed && !state.enabled) return 'Installed but disabled';
        if (state.found) return 'Not installed / not loaded';
        return 'Not installed';
    }

    function guidance(project) {
        const state = status(project);
        if (state.active) {
            return 'Meshy polygon mesh authoring and Bedrock poly_mesh export are available through the native Bedrock format.';
        }
        return 'Meshy (plugin id "meshy") is optional for ARG core features but is required to author or export '
            + 'Bedrock polygon meshes. Enable/install Meshy; the ARG plugin never toggles Format.meshes itself.';
    }

    ARGWO.meshy = Object.freeze({
        PLUGIN_ID,
        pluginRecord,
        installed,
        enabled,
        active,
        status,
        label,
        guidance,
        polygonMeshCount
    });
})(typeof globalThis !== 'undefined' ? globalThis : this);

// ---- src/core/compatibility.js ----
/*
 * Project compatibility detection.
 *
 * The pure half (analyze) accepts a plain snapshot and is unit tested without Blockbench.
 * The adapter half (collectSnapshot) reads Blockbench 5.2.2 globals and performs no decisions.
 */
(function (global) {
    'use strict';

    const ARGWO = global.ARGWO = global.ARGWO || {};

    const STATUS = Object.freeze({
        NO_PROJECT: Object.freeze({
            id: 'NO_PROJECT', tone: 'neutral', title: 'No project open',
            message: 'Open a Bedrock entity model to inspect compatibility.'
        }),
        UNSUPPORTED_FORMAT: Object.freeze({
            id: 'UNSUPPORTED_FORMAT', tone: 'bad', title: 'Not a Bedrock entity model',
            message: 'ARG weapon models are Bedrock entity geometry with a base bone and animation clips.'
        }),
        BEDROCK_INCOMPLETE: Object.freeze({
            id: 'BEDROCK_INCOMPLETE', tone: 'warn', title: 'Bedrock model — ARG bones incomplete',
            message: 'The model can be edited and exported, but the ADS contract needs the missing ARG bones.'
        }),
        BEDROCK_READY: Object.freeze({
            id: 'BEDROCK_READY', tone: 'good', title: 'ARG weapon model ready',
            message: 'Bedrock entity geometry, base root and ads_offset retention bone are present.'
        }),
        BEDROCK_PARTIAL_OPTIONAL: Object.freeze({
            id: 'BEDROCK_PARTIAL_OPTIONAL', tone: 'warn', title: 'Bedrock model — optional ARG contract incomplete',
            message: 'The project is compatible, but the ADS contract is not fully authored.'
        })
    });

    function normalizeBoneNames(snapshot) {
        const source = snapshot && Array.isArray(snapshot.groupNames) ? snapshot.groupNames : [];
        const unique = new Set();
        for (const name of source) {
            if (typeof name === 'string' && name.length) unique.add(name);
        }
        return Array.from(unique);
    }

    /**
     * Analyze a plain project snapshot.
     *
     * @param {object} snapshot
     * @param {{requireBase?: boolean}} [options]
     * @returns {object}
     */
    function analyze(snapshot, options) {
        const input = snapshot || {};
        const opts = options || {};
        const requireBase = opts.requireBase !== false;
        const formatId = typeof input.formatId === 'string' ? input.formatId : '';
        const bones = normalizeBoneNames(input);
        const boneSet = new Set(bones);
        const hasBase = boneSet.has(ARGWO.BONES.base);
        const hasAdsOffset = boneSet.has(ARGWO.BONES.adsOffset);
        const hasDefaultView = boneSet.has(ARGWO.BONES.defaultView);
        const hasAimingView = boneSet.has(ARGWO.BONES.aimingView);
        const hasCamera = boneSet.has(ARGWO.BONES.camera);
        const isBedrock = formatId === 'bedrock';

        const contract = {
            hasBase,
            hasAdsOffset,
            hasDefaultView,
            hasAimingView,
            hasCamera,
            requireBase
        };

        if (!input.hasProject) {
            return result(STATUS.NO_PROJECT, contract, {
                projectName: '', formatId, formatName: '', bones, missing: [], warnings: []
            });
        }
        if (!isBedrock) {
            return result(STATUS.UNSUPPORTED_FORMAT, contract, {
                projectName: input.projectName || '',
                formatId,
                formatName: input.formatName || formatId || 'unknown',
                bones,
                missing: [],
                warnings: ['Use Blockbench\'s Bedrock Entity Model format (Format.id = "bedrock").']
            });
        }

        const missing = [];
        if (requireBase && !hasBase) missing.push(ARGWO.BONES.base);
        if (!hasAdsOffset) missing.push(ARGWO.BONES.adsOffset);

        const warnings = [];
        if (!hasDefaultView) warnings.push('default_view is missing; first-person placement falls back to the model origin.');
        if (!hasAimingView) warnings.push('aiming_view is missing; aim-down-sights placement is unavailable.');

        if (!missing.length) {
            return result(STATUS.BEDROCK_READY, contract, {
                projectName: input.projectName || '', formatId, formatName: input.formatName || 'Bedrock Entity',
                bones, missing, warnings
            });
        }

        const onlyOptionalMissing = !requireBase && !hasAdsOffset;
        const status = requireBase ? STATUS.BEDROCK_INCOMPLETE : STATUS.BEDROCK_PARTIAL_OPTIONAL;
        return result(status, contract, {
            projectName: input.projectName || '',
            formatId,
            formatName: input.formatName || 'Bedrock Entity',
            bones,
            missing,
            warnings,
            onlyOptionalMissing
        });
    }

    function result(status, contract, data) {
        const details = [
            ['Project', data.projectName || '(none)'],
            ['Format', data.formatName || '(none)'],
            ['Bones', String(data.bones.length)],
            ['base', contract.hasBase ? 'present' : 'missing'],
            ['ads_offset', contract.hasAdsOffset ? 'present' : 'missing'],
            ['default_view', contract.hasDefaultView ? 'present' : 'missing'],
            ['aiming_view', contract.hasAimingView ? 'present' : 'missing'],
            ['camera', contract.hasCamera ? 'present' : 'missing']
        ];
        return {
            id: status.id,
            tone: status.tone,
            title: status.title,
            message: status.message,
            contract,
            projectName: data.projectName || '',
            formatId: data.formatId || '',
            formatName: data.formatName || '',
            bones: data.bones,
            missing: data.missing || [],
            warnings: data.warnings || [],
            details,
            readyForArgWeapons: status.id === STATUS.BEDROCK_READY.id
        };
    }

    /**
     * Adapter: read the current Blockbench project. No decisions are made here.
     */
    function collectSnapshot() {
        const hasBlockbench = typeof global.Project !== 'undefined';
        const project = hasBlockbench ? global.Project : null;
        const format = typeof global.Format !== 'undefined' ? global.Format : (project && project.format) || null;
        const groups = typeof global.Group !== 'undefined' && Array.isArray(global.Group.all) ? global.Group.all : [];
        const projectGroups = project ? groups.filter(group => !group.project || group.project === project) : groups;
        const animations = typeof global.Animation !== 'undefined' && Array.isArray(global.Animation.all)
            ? global.Animation.all : [];
        const textures = typeof global.Texture !== 'undefined' && Array.isArray(global.Texture.all)
            ? global.Texture.all : [];
        return {
            hasProject: Boolean(project),
            projectName: project && (project.name || project.geometry_name) || '',
            formatId: format && format.id || '',
            formatName: format && (format.name || format.target) || '',
            groupNames: projectGroups.map(group => group.name).filter(Boolean),
            animationNames: animations.map(animation => animation.name).filter(Boolean),
            textureCount: textures.length,
            textureWidth: project && project.texture_width || 0,
            textureHeight: project && project.texture_height || 0,
            formatVersion: project && (project.format_version || project.bedrock_format_version) || ''
        };
    }

    function currentAnalysis(options) {
        const snapshot = collectSnapshot();
        return { snapshot, analysis: analyze(snapshot, options) };
    }

    function reportText(snapshot, analysis) {
        const lines = [
            'ARG Weaponry Workshop Origins — compatibility report',
            'Project: ' + (snapshot.projectName || '(none)'),
            'Format: ' + (snapshot.formatName || '(none)') + ' [' + (snapshot.formatId || 'none') + ']',
            'Result: ' + analysis.title,
            'Detail: ' + analysis.message,
            'Bones: ' + snapshot.groupNames.length,
            'Animations: ' + (snapshot.animationNames ? snapshot.animationNames.length : 0),
            'Textures: ' + (snapshot.textureCount || 0),
            'Contract: base=' + analysis.contract.hasBase
                + ' ads_offset=' + analysis.contract.hasAdsOffset
                + ' default_view=' + analysis.contract.hasDefaultView
                + ' aiming_view=' + analysis.contract.hasAimingView
                + ' camera=' + analysis.contract.hasCamera
        ];
        if (analysis.missing.length) lines.push('Missing: ' + analysis.missing.join(', '));
        if (analysis.warnings.length) lines.push('Warnings: ' + analysis.warnings.join(' | '));
        return lines.join('\n');
    }

    ARGWO.compatibility = Object.freeze({
        STATUS,
        analyze,
        collectSnapshot,
        currentAnalysis,
        reportText,
        normalizeBoneNames
    });
})(typeof globalThis !== 'undefined' ? globalThis : this);

// ---- src/core/settings.js ----
/*
 * Plugin settings. Descriptors are pure data so they can be tested without Blockbench.
 * Values are stored by Blockbench in its normal settings store and survive disable/enable.
 */
(function (global) {
    'use strict';

    const ARGWO = global.ARGWO = global.ARGWO || {};

    const DESCRIPTORS = Object.freeze([
        Object.freeze({
            id: 'arg_weaponry_open_panel_on_start',
            type: 'toggle',
            value: false,
            category: 'export',
            name: 'Open ARG Weaponry panel on load',
            description: 'Unfold the companion panel when the plugin loads.'
        }),
        Object.freeze({
            id: 'arg_weaponry_require_base_bone',
            type: 'toggle',
            value: true,
            category: 'export',
            name: 'Require the base root bone',
            description: 'Treat a Bedrock model without the ARG base bone as incomplete.'
        }),
        Object.freeze({
            id: 'arg_weaponry_show_research_details',
            type: 'toggle',
            value: true,
            category: 'export',
            name: 'Show research details in the panel',
            description: 'Display the detected bone contract and project notes.'
        }),
        Object.freeze({
            id: 'arg_weaponry_default_namespace',
            type: 'text',
            value: 'arg_pack',
            category: 'export',
            name: 'Default asset namespace',
            description: 'Namespace used by display and asset dialogs. Never written without confirmation.'
        }),
        Object.freeze({
            id: 'arg_weaponry_auto_refresh_panel',
            type: 'toggle',
            value: true,
            category: 'export',
            name: 'Auto-refresh compatibility panel',
            description: 'Refresh compatibility when a project, format or group changes.'
        })
    ]);

    function descriptor(id) {
        return DESCRIPTORS.find(entry => entry.id === id) || null;
    }

    function createSettings(onChange) {
        const created = [];
        for (const data of DESCRIPTORS) {
            const setting = new global.Setting(data.id, {
                type: data.type,
                value: data.value,
                category: data.category,
                name: data.name,
                description: data.description,
                onChange(value) {
                    if (typeof onChange === 'function') onChange(data.id, value);
                }
            });
            created.push(setting);
        }
        return created;
    }

    function values(created) {
        const map = {};
        for (const setting of created || []) {
            map[setting.id] = setting.value;
        }
        return map;
    }

    ARGWO.settings = Object.freeze({
        DESCRIPTORS,
        descriptor,
        createSettings,
        values
    });
})(typeof globalThis !== 'undefined' ? globalThis : this);

// ---- src/display/contexts.js ----
/*
 * ARG display JSON contract, mirrored from the Minecraft mod.
 *
 * Source: WeaponDisplayLoader.KNOWN_CONTEXTS and StaticWeaponContexts.
 * The mod accepts more contexts than the seven requested for editing; all ten are documented here
 * so the future editor cannot silently drop valid authored data.
 */
(function (global) {
    'use strict';

    const ARGWO = global.ARGWO = global.ARGWO || {};

    const CONTEXTS = Object.freeze([
        context('thirdperson_righthand', 'Third Person — Right Hand', true, 'static', 'Rendered from the weapon geometry.'),
        context('thirdperson_lefthand', 'Third Person — Left Hand', true, 'static', 'Rendered from the weapon geometry.'),
        context('gui', 'GUI / Inventory', true, 'vanilla', 'Vanilla item/icon path; the HUD slot texture is separate.'),
        context('ground', 'Ground', true, 'static', 'Rendered from the weapon geometry.'),
        context('head', 'Head', true, 'static', 'Commonly hidden with scale [0, 0, 0].'),
        context('fixed', 'Item Frame / Fixed', true, 'static', 'Rendered from the weapon geometry.'),
        context('on_shelf', 'Shelf', true, 'static', 'Rendered from the weapon geometry.'),
        context('firstperson_righthand', 'First Person — Right Hand', false, 'animated', 'Owned by the animated first-person renderer.'),
        context('firstperson_lefthand', 'First Person — Left Hand', false, 'animated', 'Owned by the animated first-person renderer.'),
        context('none', 'None / Fallback', false, 'static', 'Fallback display context.')
    ]);

    function context(id, label, editable, renderMode, note) {
        return Object.freeze({ id, label, editable, renderMode, note });
    }

    const BY_ID = Object.freeze(CONTEXTS.reduce((map, entry) => {
        map[entry.id] = entry;
        return map;
    }, {}));

    ARGWO.display = Object.freeze({
        CONTEXTS,
        EDITABLE_CONTEXT_IDS: Object.freeze(CONTEXTS.filter(entry => entry.editable).map(entry => entry.id)),
        TRANSFORM_FIELDS: Object.freeze(['translation', 'rotation', 'scale']),
        DOCUMENT_KEYS: Object.freeze(['animations', 'model', 'texture', 'slot', 'display_views']),
        LEGACY_DISPLAY_KEY: 'display',
        byId(id) {
            return BY_ID[id] || null;
        },
        emptyTransform() {
            return {
                translation: [0, 0, 0],
                rotation: [0, 0, 0],
                scale: [1, 1, 1]
            };
        }
    });
})(typeof globalThis !== 'undefined' ? globalThis : this);

// ---- src/display/transform.js ----
/*
 * ARG display transform mathematics.
 *
 * Authoritative order: T * Rz * Ry * Rx * S.
 * - composeForArg() uses translation / 16, matching DisplayTransformMatrix.
 * - composeForViewport() uses raw translation because Blockbench's display_base
 *   operates in model units where 16 units = 1 block; the visual result is the same.
 * - composeForStaticItem() additionally applies Blockbench's model-group position
 *   (0, -8, 0) model units, i.e. the centre of the 16-unit block is the item origin.
 *   The Minecraft mod applies that same alignment in ViewBoneTransform.staticItemPlacement().
 *
 * Matrices are Three.js/WebGL column-major 4x4 arrays and are pure data.
 */
(function (global) {
    'use strict';

    const ARGWO = global.ARGWO = global.ARGWO || {};

    const IDENTITY = Object.freeze([1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1]);
    const UNITS_PER_BLOCK = 16;

    /*
     * Where the item origin sits in the model space, in model units. A Bedrock model is authored on
     * Blockbench's centred grid: X and Z are already centred on zero and the nominal 16-unit block spans
     * Y 0..16, so the centre of the block is (0, 8, 0). Blockbench's Display mode puts the model group at
     * (0, -8, 0) inside display_base (`Project.model_3d.position.y = -8`), and the mod reproduces that in
     * ViewBoneTransform.staticItemPlacement(). Display values are measured from that item origin, so this
     * offset is model normalisation, never part of the authored transform.
     */
    const MODEL_ORIGIN = Object.freeze([0, 8, 0]);

    function finite(value, fallback) {
        return typeof value === 'number' && Number.isFinite(value) ? value : fallback;
    }

    function vector(value, fallback) {
        if (!Array.isArray(value) || value.length < 3) return fallback();
        return [finite(value[0], fallback()[0]), finite(value[1], fallback()[1]), finite(value[2], fallback()[2])];
    }

    function multiply(a, b) {
        const out = new Array(16);
        for (let col = 0; col < 4; col++) {
            for (let row = 0; row < 4; row++) {
                let sum = 0;
                for (let k = 0; k < 4; k++) sum += a[k * 4 + row] * b[col * 4 + k];
                out[col * 4 + row] = sum;
            }
        }
        return out;
    }

    function translation(x, y, z) {
        return [1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, x, y, z, 1];
    }

    function rotationX(degrees) {
        const angle = degrees * Math.PI / 180;
        const c = Math.cos(angle), s = Math.sin(angle);
        return [1, 0, 0, 0, 0, c, s, 0, 0, -s, c, 0, 0, 0, 0, 1];
    }

    function rotationY(degrees) {
        const angle = degrees * Math.PI / 180;
        const c = Math.cos(angle), s = Math.sin(angle);
        return [c, 0, -s, 0, 0, 1, 0, 0, s, 0, c, 0, 0, 0, 0, 1];
    }

    function rotationZ(degrees) {
        const angle = degrees * Math.PI / 180;
        const c = Math.cos(angle), s = Math.sin(angle);
        return [c, s, 0, 0, -s, c, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1];
    }

    function scaling(x, y, z) {
        return [x, 0, 0, 0, 0, y, 0, 0, 0, 0, z, 0, 0, 0, 0, 1];
    }

    function compose(transform) {
        const source = transform || {};
        const t = vector(source.translation, () => [0, 0, 0]);
        const r = vector(source.rotation, () => [0, 0, 0]);
        const s = vector(source.scale, () => [1, 1, 1]);
        let matrix = multiply(translation(t[0] / UNITS_PER_BLOCK, t[1] / UNITS_PER_BLOCK, t[2] / UNITS_PER_BLOCK),
            rotationZ(r[2]));
        matrix = multiply(matrix, rotationY(r[1]));
        matrix = multiply(matrix, rotationX(r[0]));
        matrix = multiply(matrix, scaling(s[0], s[1], s[2]));
        return matrix;
    }

    function composeForArg(transform) {
        return compose(transform);
    }

    /*
     * The static item-model matrix: the authored display transform applied to a model whose item origin is
     * the centre of the 16-unit block. Equivalent to the mod's
     * DisplayTransformMatrix.of(transform) * ViewBoneTransform.staticItemPlacement() once the Bedrock X
     * mirror and the 1/16 conversion are accounted for. Used by parity tests and by any future in-editor
     * projection; the native Display viewport already applies the same model-group offset itself.
     */
    function composeForStaticItem(transform) {
        return multiply(compose(transform),
            translation(0, -MODEL_ORIGIN[1] / UNITS_PER_BLOCK, 0));
    }

    function composeForViewport(transform) {
        const source = transform || {};
        const t = vector(source.translation, () => [0, 0, 0]);
        const r = vector(source.rotation, () => [0, 0, 0]);
        const s = vector(source.scale, () => [1, 1, 1]);
        let matrix = multiply(translation(t[0], t[1], t[2]), rotationZ(r[2]));
        matrix = multiply(matrix, rotationY(r[1]));
        matrix = multiply(matrix, rotationX(r[0]));
        matrix = multiply(matrix, scaling(s[0], s[1], s[2]));
        return matrix;
    }

    function apply(matrix, point) {
        const x = finite(point && point[0], 0), y = finite(point && point[1], 0), z = finite(point && point[2], 0);
        return [
            matrix[0] * x + matrix[4] * y + matrix[8] * z + matrix[12],
            matrix[1] * x + matrix[5] * y + matrix[9] * z + matrix[13],
            matrix[2] * x + matrix[6] * y + matrix[10] * z + matrix[14]
        ];
    }

    function isCollapsed(matrix) {
        if (!Array.isArray(matrix) || matrix.length !== 16) return true;
        const eps = 1.0E-6;
        const x = matrix[0] * matrix[0] + matrix[1] * matrix[1] + matrix[2] * matrix[2];
        const y = matrix[4] * matrix[4] + matrix[5] * matrix[5] + matrix[6] * matrix[6];
        const z = matrix[8] * matrix[8] + matrix[9] * matrix[9] + matrix[10] * matrix[10];
        return x <= eps || y <= eps || z <= eps;
    }

    function normalize(transform) {
        const source = transform || {};
        return {
            translation: vector(source.translation, () => [0, 0, 0]),
            rotation: vector(source.rotation, () => [0, 0, 0]),
            scale: vector(source.scale, () => [1, 1, 1])
        };
    }

    ARGWO.displayTransform = Object.freeze({
        UNITS_PER_BLOCK,
        MODEL_ORIGIN,
        IDENTITY,
        multiply,
        translation,
        rotationX,
        rotationY,
        rotationZ,
        scaling,
        composeForArg,
        composeForStaticItem,
        composeForViewport,
        apply,
        isCollapsed,
        normalize,
        order: Object.freeze(['T', 'Rz', 'Ry', 'Rx', 'S'])
    });
})(typeof globalThis !== 'undefined' ? globalThis : this);

// ---- src/display/config.js ----
/*
 * ARG display document value model.
 *
 * A property is present in this model only when the authored document declares it (or the user
 * edits that property). Missing fields are never replaced by defaults on import or export.
 */
(function (global) {
    'use strict';

    const ARGWO = global.ARGWO = global.ARGWO || {};

    const FIELDS = Object.freeze(['translation', 'rotation', 'scale']);
    const CONTEXTS = Object.freeze([
        'thirdperson_righthand',
        'thirdperson_lefthand',
        'gui',
        'ground',
        'head',
        'fixed',
        'on_shelf'
    ]);
    const DEFAULTS = Object.freeze({
        translation: Object.freeze([0, 0, 0]),
        rotation: Object.freeze([0, 0, 0]),
        scale: Object.freeze([1, 1, 1])
    });

    function emptyConfig() {
        return { animations: null, model: null, texture: null, slot: null, display_views: {} };
    }

    function clone(value) {
        if (value === undefined) return undefined;
        return JSON.parse(JSON.stringify(value));
    }

    function isObject(value) {
        return value !== null && typeof value === 'object' && !Array.isArray(value);
    }

    function readVector(value) {
        if (!Array.isArray(value) || value.length < 3) return null;
        const x = typeof value[0] === 'number' && Number.isFinite(value[0]) ? value[0] : null;
        const y = typeof value[1] === 'number' && Number.isFinite(value[1]) ? value[1] : null;
        const z = typeof value[2] === 'number' && Number.isFinite(value[2]) ? value[2] : null;
        return x === null || y === null || z === null ? null : [x, y, z];
    }

    function normalize(raw) {
        const config = emptyConfig();
        if (!isObject(raw)) return config;
        for (const key of ['animations', 'model', 'texture', 'slot']) {
            if (typeof raw[key] === 'string' && raw[key].trim()) config[key] = raw[key].trim();
        }
        const views = isObject(raw.display_views) ? raw.display_views : isObject(raw.display) ? raw.display : null;
        if (!views) return config;
        for (const context of CONTEXTS) {
            const source = views[context];
            if (!isObject(source)) continue;
            const target = {};
            for (const field of FIELDS) {
                const vector = readVector(source[field]);
                if (vector) target[field] = vector;
            }
            if (Object.keys(target).length) config.display_views[context] = target;
        }
        return config;
    }

    function readProject(project) {
        return normalize(project && project.arg_weaponry_display);
    }

    function writeProject(project, config) {
        if (!project) return;
        if (ARGWO.argProject && !ARGWO.argProject.isArgProject(project)) return;
        project.arg_weaponry_display = clone(config || emptyConfig());
        if (project.saved) project.saved = false;
    }

    function importJson(text) {
        const result = { ok: false, config: emptyConfig(), warnings: [], error: null };
        if (typeof text !== 'string' || !text.trim()) {
            result.error = 'The selected file is empty.';
            return result;
        }
        let root;
        try {
            root = JSON.parse(text);
        } catch (error) {
            result.error = 'Invalid JSON: ' + (error && error.message || String(error));
            return result;
        }
        if (!isObject(root)) {
            result.error = 'The display document must be a JSON object.';
            return result;
        }
        result.ok = true;
        const knownTopLevel = ['animations', 'model', 'texture', 'slot', 'display_views', 'display'];
        for (const key of Object.keys(root)) {
            if (!knownTopLevel.includes(key)) {
                result.warnings.push('$.' + key + ' is not an ARG display document field and was ignored.');
            }
        }
        for (const key of ['animations', 'model', 'texture', 'slot']) {
            if (root[key] === undefined) continue;
            if (typeof root[key] === 'string' && root[key].trim()) {
                result.config[key] = root[key].trim();
            } else {
                result.warnings.push('$.' + key + ' is not a non-empty resource identifier and was ignored.');
            }
        }
        const hasModern = isObject(root.display_views);
        const hasLegacy = isObject(root.display);
        let views = null;
        if (hasLegacy && hasModern) {
            result.warnings.push('Both display and display_views are present; display wins, matching WeaponDisplayLoader.');
            views = root.display;
        } else if (hasLegacy) {
            views = root.display;
            result.warnings.push('The legacy display key was imported and will be exported as display_views.');
        } else if (hasModern) {
            views = root.display_views;
        } else if (root.display !== undefined || root.display_views !== undefined) {
            result.warnings.push('display_views is not an object and was ignored.');
        }
        if (views) {
            for (const context of Object.keys(views)) {
                if (!CONTEXTS.includes(context)) {
                    result.warnings.push('Unknown context "' + context + '" is not editable here and was ignored.');
                    continue;
                }
                const source = views[context];
                if (!isObject(source)) {
                    result.warnings.push('$.' + context + ' is not an object and was ignored.');
                    continue;
                }
                const target = {};
                for (const key of Object.keys(source)) {
                    if (!FIELDS.includes(key)) {
                        result.warnings.push('$.' + context + '.' + key + ' is not an ARG transform property and was ignored.');
                    }
                }
                for (const field of FIELDS) {
                    if (source[field] === undefined) continue;
                    const vector = readVector(source[field]);
                    if (vector) target[field] = vector;
                    else result.warnings.push('$.' + context + '.' + field + ' is not an array of three finite numbers and was ignored.');
                }
                if (Object.keys(target).length) result.config.display_views[context] = target;
            }
        }
        return result;
    }

    function value(config, context, field, axis) {
        const entry = config && config.display_views && config.display_views[context];
        const vector = entry && entry[field];
        if (Array.isArray(vector) && typeof vector[axis] === 'number' && Number.isFinite(vector[axis])) {
            return vector[axis];
        }
        return DEFAULTS[field][axis];
    }

    function setAxis(config, context, field, axis, nextValue) {
        const result = clone(config || emptyConfig());
        if (!Number.isFinite(nextValue) || axis < 0 || axis > 2 || !FIELDS.includes(field)) return result;
        result.display_views = result.display_views || {};
        const entry = result.display_views[context] || {};
        const vector = Array.isArray(entry[field]) ? entry[field].slice() : DEFAULTS[field].slice();
        vector[axis] = nextValue;
        entry[field] = vector;
        result.display_views[context] = entry;
        return result;
    }

    function setVector(config, context, field, vector) {
        if (!Array.isArray(vector) || vector.length < 3) return clone(config);
        let result = clone(config);
        for (let axis = 0; axis < 3; axis++) result = setAxis(result, context, field, axis, vector[axis]);
        return result;
    }

    function resetField(config, context, field) {
        const result = clone(config || emptyConfig());
        const entry = result.display_views && result.display_views[context];
        if (!entry) return result;
        delete entry[field];
        if (!Object.keys(entry).length) delete result.display_views[context];
        return result;
    }

    function resetContext(config, context) {
        const result = clone(config || emptyConfig());
        if (result.display_views) delete result.display_views[context];
        return result;
    }

    function copyContext(config, from, to) {
        const result = clone(config || emptyConfig());
        if (!from || !to || from === to) return result;
        const source = result.display_views && result.display_views[from];
        if (!source) {
            delete result.display_views[to];
            return result;
        }
        result.display_views[to] = clone(source);
        return result;
    }

    function setResource(config, key, value) {
        const result = clone(config || emptyConfig());
        if (['animations', 'model', 'texture', 'slot'].includes(key)) {
            result[key] = typeof value === 'string' && value.trim() ? value.trim() : null;
        }
        return result;
    }

    function hasTransform(config, context) {
        const entry = config && config.display_views && config.display_views[context];
        return Boolean(entry && FIELDS.some(field => Array.isArray(entry[field])));
    }

    function configuredContexts(config) {
        return CONTEXTS.filter(context => hasTransform(config, context));
    }

    function exportDocument(config) {
        const source = config || emptyConfig();
        const document = {};
        for (const key of ['animations', 'model', 'texture', 'slot']) {
            if (typeof source[key] === 'string' && source[key].trim()) document[key] = source[key].trim();
        }
        const views = {};
        for (const context of CONTEXTS) {
            const entry = source.display_views && source.display_views[context];
            if (!isObject(entry)) continue;
            const target = {};
            for (const field of FIELDS) {
                const vector = readVector(entry[field]);
                if (vector) target[field] = vector;
            }
            if (Object.keys(target).length) views[context] = target;
        }
        if (Object.keys(views).length) document.display_views = views;
        return document;
    }

    function exportText(config) {
        return JSON.stringify(exportDocument(config), null, 2) + '\n';
    }

    function transformForPreview(config, context) {
        const entry = config && config.display_views && config.display_views[context] || {};
        return {
            translation: readVector(entry.translation) || DEFAULTS.translation.slice(),
            rotation: readVector(entry.rotation) || DEFAULTS.rotation.slice(),
            scale: readVector(entry.scale) || DEFAULTS.scale.slice()
        };
    }

    ARGWO.displayConfig = Object.freeze({
        FIELDS,
        CONTEXTS,
        DEFAULTS,
        emptyConfig,
        clone,
        normalize,
        readProject,
        writeProject,
        importJson,
        value,
        setAxis,
        setVector,
        resetField,
        resetContext,
        copyContext,
        setResource,
        hasTransform,
        configuredContexts,
        exportDocument,
        exportText,
        transformForPreview
    });
})(typeof globalThis !== 'undefined' ? globalThis : this);

// ---- src/display/project-property.js ----
/* Project-scoped storage for the ARG display document. It never stores geometry or animation data. */
(function (global) {
    'use strict';

    const ARGWO = global.ARGWO = global.ARGWO || {};
    const PROPERTY = 'arg_weaponry_display';

    let property = null;

    function register() {
        if (property || typeof global.ModelProject === 'undefined' || typeof global.Property === 'undefined') return;
        property = new global.Property(global.ModelProject, 'object', PROPERTY, {
            default: {},
            exposed: false,
            label: 'ARG Display'
        });
        // Ordinary Bedrock projects receive the property's empty default in memory, but must not
        // gain an ARG field when saved. ARG identity comes from the explicit ARG project marker or
        // persisted ARG display data.
        property.copy = function copyArgDisplay(instance, target) {
            const value = instance && instance[PROPERTY];
            if (!value || typeof value !== 'object') return;
            const isArg = ARGWO.argProject
                ? ARGWO.argProject.isArgProject(instance)
                : Object.keys(value).length > 0;
            if (!isArg && !(ARGWO.argProject && ARGWO.argProject.hasArgDisplayData(instance))) return;
            target[PROPERTY] = structuredClone(value);
        };
    }

    function ensure(project) {
        if (!project) return null;
        if (ARGWO.argProject && !ARGWO.argProject.isArgProject(project)) {
            return project[PROPERTY] && typeof project[PROPERTY] === 'object' ? project[PROPERTY] : null;
        }
        if (project[PROPERTY] === undefined || project[PROPERTY] === null || typeof project[PROPERTY] !== 'object') {
            project[PROPERTY] = {};
        }
        return project[PROPERTY];
    }

    function unregister() {
        if (property) property.delete();
        property = null;
    }

    ARGWO.displayProjectProperty = Object.freeze({
        PROPERTY,
        register,
        ensure,
        unregister,
        isRegistered() {
            return Boolean(property);
        }
    });
})(typeof globalThis !== 'undefined' ? globalThis : this);

// ---- src/display/native.js ----
/*
 * Bridge between Blockbench's native Display editor and the ARG display document.
 *
 * Verified against Blockbench 5.2.2 (js/display_mode/display_mode.js):
 * - Project.display_settings[slot] is a DisplaySlot with translation (model units, 16 per block),
 *   rotation (degrees), scale, rotation_pivot, scale_pivot, mirror and fit_to_frame.
 * - Blockbench writes slot.translation straight into display_base.position, so the native number is
 *   numerically identical to ARG's authored 1/16-block translation. No unit conversion is applied
 *   here; ARG's DisplayTransformMatrix divides by 16 when it builds its block-space matrix.
 * - Native slot scale is applied after rotation, exactly like ARG.
 * - The native scene negates translation.x and rotation.y/z for *lefthand slots. That is Blockbench
 *   reproducing the game's view-level X mirror, not a change to the authored values, so the ARG
 *   document keeps the unnegated values.
 * - Native mirror flags are stored separately from scale. ARG has no mirror field, so a mirrored
 *   axis is represented as a negative ARG scale and converted back when the native slot is written.
 *
 * This module only reads and writes the seven ARG-owned native contexts. It never touches
 * Project.model_3d, cubes, mesh data, bones, UVs, textures or animations.
 */
(function (global) {
    'use strict';

    const ARGWO = global.ARGWO = global.ARGWO || {};

    const FIELDS = Object.freeze(['translation', 'rotation', 'scale']);
    const DEFAULTS = Object.freeze({
        translation: Object.freeze([0, 0, 0]),
        rotation: Object.freeze([0, 0, 0]),
        scale: Object.freeze([1, 1, 1])
    });

    /*
     * Explicit ARG -> native mapping. All seven ARG contexts exist in Blockbench 5.2.2 with the same
     * identifier, including on_shelf (DisplayMode.loadShelf -> loadDisp('on_shelf')). The table is
     * explicit on purpose so a future Blockbench rename becomes a one-line change and never a
     * silent context fallback.
     */
    const CONTEXT_MAP = Object.freeze([
        Object.freeze({ arg: 'thirdperson_righthand', native: 'thirdperson_righthand', loader: 'loadThirdRight' }),
        Object.freeze({ arg: 'thirdperson_lefthand', native: 'thirdperson_lefthand', loader: 'loadThirdLeft' }),
        Object.freeze({ arg: 'gui', native: 'gui', loader: 'loadGUI' }),
        Object.freeze({ arg: 'ground', native: 'ground', loader: 'loadGround' }),
        Object.freeze({ arg: 'head', native: 'head', loader: 'loadHead' }),
        Object.freeze({ arg: 'fixed', native: 'fixed', loader: 'loadFixed' }),
        Object.freeze({ arg: 'on_shelf', native: 'on_shelf', loader: 'loadShelf' })
    ]);

    const ARG_CONTEXTS = Object.freeze(CONTEXT_MAP.map(entry => entry.arg));
    const BY_ARG = Object.freeze(CONTEXT_MAP.reduce((map, entry) => {
        map[entry.arg] = entry;
        return map;
    }, {}));
    const BY_NATIVE = Object.freeze(CONTEXT_MAP.reduce((map, entry) => {
        map[entry.native] = entry;
        return map;
    }, {}));

    /* Native Blockbench contexts that deliberately never reach the ARG document. */
    const NATIVE_ONLY_CONTEXTS = Object.freeze([
        'firstperson_righthand',
        'firstperson_lefthand',
        'embedded'
    ]);

    function nativeSlotFor(argContext) {
        const entry = BY_ARG[argContext];
        return entry ? entry.native : null;
    }

    function argContextFor(nativeSlot) {
        const entry = BY_NATIVE[nativeSlot];
        return entry ? entry.arg : null;
    }

    function isNativeOnly(nativeSlot) {
        return NATIVE_ONLY_CONTEXTS.includes(nativeSlot);
    }

    function isBedrockProject(project) {
        return Boolean(project && global.Format && global.Format.id === 'bedrock');
    }

    function inDisplayMode() {
        return Boolean(global.Modes && global.Modes.display);
    }

    function workspaceAvailable() {
        return Boolean(global.Modes && global.Modes.options && global.Modes.options.display);
    }

    function enterWorkspace() {
        if (!workspaceAvailable()) {
            return { ok: false, message: 'This Blockbench build does not provide the Display workspace.' };
        }
        // Bedrock Entity formats report Format.display_mode === false, so Blockbench hides the
        // native mode button. The DisplayMode scene itself is fully functional for those models and
        // selecting the mode explicitly is the same entry point the native button uses.
        if (!inDisplayMode()) {
            try {
                global.Modes.options.display.select();
            } catch (error) {
                return { ok: false, message: 'Blockbench could not enter Display mode: ' + (error && error.message || error) };
            }
        }
        return inDisplayMode()
            ? { ok: true }
            : { ok: false, message: 'Blockbench did not enter Display mode.' };
    }

    function activeNativeSlot() {
        return global.DisplayMode && typeof global.DisplayMode.display_slot === 'string'
            ? global.DisplayMode.display_slot
            : null;
    }

    function displaySettings(project) {
        if (!project) return null;
        if (!project.display_settings || typeof project.display_settings !== 'object') {
            project.display_settings = {};
        }
        return project.display_settings;
    }

    function getSlot(project, nativeSlot) {
        const settings = displaySettings(project);
        const slot = settings && settings[nativeSlot];
        return slot && typeof slot === 'object' ? slot : null;
    }

    function ensureSlot(project, nativeSlot) {
        if (!project || !nativeSlot) return null;
        const settings = displaySettings(project);
        let slot = settings[nativeSlot];
        if (!slot || typeof slot !== 'object') {
            if (typeof global.DisplaySlot !== 'function') return null;
            slot = new global.DisplaySlot(nativeSlot);
            settings[nativeSlot] = slot;
        }
        ensureVector(slot, 'translation', DEFAULTS.translation);
        ensureVector(slot, 'rotation', DEFAULTS.rotation);
        ensureVector(slot, 'scale', DEFAULTS.scale);
        ensureVector(slot, 'rotation_pivot', DEFAULTS.translation);
        ensureVector(slot, 'scale_pivot', DEFAULTS.translation);
        ensureBooleanVector(slot, 'mirror');
        return slot;
    }

    function ensureVector(slot, key, fallback) {
        if (!Array.isArray(slot[key]) || slot[key].length < 3) slot[key] = fallback.slice();
    }

    function ensureBooleanVector(slot, key) {
        if (!Array.isArray(slot[key]) || slot[key].length < 3) slot[key] = [false, false, false];
    }

    function finite(value, fallback) {
        return typeof value === 'number' && Number.isFinite(value) ? value : fallback;
    }

    function readVector(value, fallback) {
        if (!Array.isArray(value) || value.length < 3) return fallback.slice();
        return [finite(value[0], fallback[0]), finite(value[1], fallback[1]), finite(value[2], fallback[2])];
    }

    function normalizeZero(value) {
        return value === 0 ? 0 : value;
    }

    function readTransform(slot) {
        if (!slot) return null;
        const scale = readVector(slot.scale, DEFAULTS.scale);
        const mirror = Array.isArray(slot.mirror) ? slot.mirror : [false, false, false];
        const effective = [0, 1, 2].map(axis =>
            normalizeZero((mirror[axis] ? -1 : 1) * scale[axis]));
        return {
            translation: readVector(slot.translation, DEFAULTS.translation).map(normalizeZero),
            rotation: readVector(slot.rotation, DEFAULTS.rotation).map(normalizeZero),
            scale: effective,
            rotation_pivot: readVector(slot.rotation_pivot, DEFAULTS.translation),
            scale_pivot: readVector(slot.scale_pivot, DEFAULTS.translation),
            mirror: [Boolean(mirror[0]), Boolean(mirror[1]), Boolean(mirror[2])]
        };
    }

    /*
     * ARG -> native. Translation and rotation numbers are copied unchanged: Blockbench's display
     * scene already uses the ARG unit (model units, 16 per block) and the same degrees. Negative ARG
     * scale becomes native scale + mirror because DisplaySlot stores mirror separately.
     */
    function nativeTransformFromArg(transform) {
        const source = transform || {};
        return {
            translation: readVector(source.translation, DEFAULTS.translation).map(normalizeZero),
            rotation: readVector(source.rotation, DEFAULTS.rotation).map(normalizeZero),
            scale: readVector(source.scale, DEFAULTS.scale).map(normalizeZero)
        };
    }

    /* Native -> ARG. Mirror is folded into the scale sign; pivots are not ARG data. */
    function argTransformFromNative(transform) {
        const source = transform || {};
        return {
            translation: readVector(source.translation, DEFAULTS.translation).map(normalizeZero),
            rotation: readVector(source.rotation, DEFAULTS.rotation).map(normalizeZero),
            scale: readVector(source.scale, DEFAULTS.scale).map(normalizeZero)
        };
    }

    function writeTransform(slot, transform, options) {
        if (!slot) return false;
        const config = options || {};
        const native = nativeTransformFromArg(transform);
        ensureVector(slot, 'translation', DEFAULTS.translation);
        ensureVector(slot, 'rotation', DEFAULTS.rotation);
        ensureVector(slot, 'scale', DEFAULTS.scale);
        ensureVector(slot, 'rotation_pivot', DEFAULTS.translation);
        ensureVector(slot, 'scale_pivot', DEFAULTS.translation);
        ensureBooleanVector(slot, 'mirror');
        for (let axis = 0; axis < 3; axis++) {
            slot.translation[axis] = native.translation[axis];
            // Written directly instead of slot.extend(): extend() normalizes rotation with
            // Math.trimDeg (270 -> -90). That is visually equivalent but would silently rewrite the
            // authored ARG number.
            slot.rotation[axis] = native.rotation[axis];
            slot.scale[axis] = Math.abs(native.scale[axis]);
            slot.mirror[axis] = native.scale[axis] < 0;
            if (config.resetUnsupported !== false) {
                slot.rotation_pivot[axis] = 0;
                slot.scale_pivot[axis] = 0;
            }
        }
        if (config.update !== false && typeof slot.update === 'function') {
            try { slot.update(); } catch (ignored) { /* native panel may be closing */ }
        }
        return true;
    }

    function transformForEntry(entry) {
        const source = entry && typeof entry === 'object' ? entry : {};
        return {
            translation: readVector(source.translation, DEFAULTS.translation),
            rotation: readVector(source.rotation, DEFAULTS.rotation),
            scale: readVector(source.scale, DEFAULTS.scale)
        };
    }

    function hasEntry(entry) {
        return Boolean(entry && typeof entry === 'object'
            && FIELDS.some(field => Array.isArray(entry[field])));
    }

    function sameVector(a, b) {
        if (!Array.isArray(a) || !Array.isArray(b)) return a === b;
        return Math.abs(a[0] - b[0]) <= 1e-9
            && Math.abs(a[1] - b[1]) <= 1e-9
            && Math.abs(a[2] - b[2]) <= 1e-9;
    }

    function isDefault(field, vector) {
        return sameVector(vector, DEFAULTS[field]);
    }

    function snapshotTransform(slot) {
        const transform = readTransform(slot);
        if (!transform) return null;
        return {
            translation: transform.translation.slice(),
            rotation: transform.rotation.slice(),
            scale: transform.scale.slice()
        };
    }


    /*
     * Project the ARG document onto the seven native slots.
     * - Declared contexts are always written; omitted fields are written as native defaults so the
     *   viewport shows exactly what the ARG document means.
     * - Undeclared contexts are left alone unless clearUndeclared is set (used by JSON import, which
     *   replaces the whole ARG document).
     * - rotation_pivot/scale_pivot are zeroed for written contexts because ARG has no pivots.
     */
    function projectToNative(project, config, options) {
        const report = { written: [], created: [], cleared: [], skipped: [] };
        if (!project || !isBedrockProject(project)) return report;
        const settings = displaySettings(project);
        const views = config && config.display_views || {};
        const opts = options || {};

        CONTEXT_MAP.forEach(mapping => {
            const entry = views[mapping.arg];
            const declared = hasEntry(entry);
            if (!declared && !opts.clearUndeclared) return;
            const existed = Boolean(settings[mapping.native]);
            const slot = ensureSlot(project, mapping.native);
            if (!slot) {
                report.skipped.push(mapping.arg);
                return;
            }
            const transform = transformForEntry(declared ? entry : null);
            writeTransform(slot, transform, {
                resetUnsupported: opts.resetUnsupported !== false,
                update: false
            });
            if (existed) report.written.push(mapping.arg);
            else report.created.push(mapping.arg);
            if (!declared) report.cleared.push(mapping.arg);
        });

        if (opts.update !== false && inDisplayMode() && global.DisplayMode
            && typeof global.DisplayMode.updateDisplayBase === 'function') {
            try { global.DisplayMode.updateDisplayBase(); } catch (ignored) { /* mode closing */ }
        }
        return report;
    }

    /*
     * Copy native values into the ARG document.
     *
     * baseline[context] is the native snapshot from the last synchronized state. A field is written
     * when it is already declared in ARG (native stays authoritative while editing) or when its
     * native value changed since the baseline. Undeclared fields that are still at their native
     * default are left omitted so the ARG JSON never gains properties the author did not author.
     * `force` (the explicit "Use native values" action) ignores the baseline.
     */
    function readIntoConfig(config, project, options) {
        const opts = options || {};
        const contexts = Array.isArray(opts.contexts) ? opts.contexts : ARG_CONTEXTS;
        const baseline = opts.baseline && typeof opts.baseline === 'object' ? opts.baseline : null;
        const result = ARGWO.displayConfig.clone(config || ARGWO.displayConfig.emptyConfig());
        result.display_views = result.display_views || {};
        const changedContexts = [];
        const warnings = [];

        contexts.forEach(argContext => {
            const mapping = BY_ARG[argContext];
            if (!mapping) return;
            const slot = getSlot(project, mapping.native);
            if (!slot) return;
            const transform = readTransform(slot);
            const previous = baseline && baseline[argContext];
            const entry = result.display_views[argContext];
            const before = JSON.stringify(entry || null);
            const target = entry || {};

            FIELDS.forEach(field => {
                const nativeValue = transform[field];
                const declared = Array.isArray(target[field]);
                const changed = opts.force === true
                    || (previous && Array.isArray(previous[field]) && !sameVector(nativeValue, previous[field]));
                if (!changed && !declared) return;
                if (!declared && isDefault(field, nativeValue)) return;
                if (declared && sameVector(target[field], nativeValue)) return;
                target[field] = nativeValue.slice();
            });

            if (Object.keys(target).length) {
                result.display_views[argContext] = target;
            } else {
                delete result.display_views[argContext];
            }
            if (JSON.stringify(result.display_views[argContext] || null) !== before) {
                changedContexts.push(argContext);
            }

            if (!entry && !isDefault('translation', transform.translation)) {
                warnings.push('Native ' + mapping.native + ' has a translation that is not in the ARG document yet.');
            }
        });

        return {
            config: result,
            changed: changedContexts.length > 0,
            changedContexts,
            warnings
        };
    }

    function nativeSnapshot(project, contexts) {
        const snapshot = {};
        (Array.isArray(contexts) ? contexts : ARG_CONTEXTS).forEach(argContext => {
            const nativeSlot = nativeSlotFor(argContext);
            if (!nativeSlot) return;
            const transform = snapshotTransform(getSlot(project, nativeSlot));
            if (transform) snapshot[argContext] = transform;
        });
        return snapshot;
    }

    function hasNonZeroPivot(slot) {
        if (!slot) return false;
        const rotation = readVector(slot.rotation_pivot, DEFAULTS.translation);
        const scale = readVector(slot.scale_pivot, DEFAULTS.translation);
        return !isDefault('translation', rotation) || !isDefault('translation', scale);
    }


    function inspect(project, config) {
        const warnings = [];
        if (!project || !isBedrockProject(project)) return warnings;
        const views = config && config.display_views || {};

        CONTEXT_MAP.forEach(mapping => {
            const slot = getSlot(project, mapping.native);
            if (!slot) return;
            if (hasNonZeroPivot(slot)) {
                warnings.push('Native ' + mapping.native
                    + ' uses rotation_pivot/scale_pivot. ARG cannot export pivots, so the viewport includes an offset the exported JSON does not.');
            }
            if (!hasEntry(views[mapping.arg])) {
                const transform = readTransform(slot);
                const isIdentity = isDefault('translation', transform.translation)
                    && isDefault('rotation', transform.rotation)
                    && isDefault('scale', transform.scale);
                if (!isIdentity) {
                    warnings.push('Native ' + mapping.native
                        + ' has values that are not in the ARG document. Use "Use native values" to adopt them or reset that context in Blockbench.');
                }
            }
        });

        if (global.Project && global.DisplayMode) {
            const shelf = getSlot(project, 'on_shelf');
            if (shelf && global.DisplayMode.display_slot === 'on_shelf'
                && global.Project.shelf_align_bottom === false
                && Number(readVector(shelf.translation, DEFAULTS.translation)[1]) !== 0) {
                warnings.push('Blockbench ignores the on_shelf Y translation unless the project shelf alignment is "bottom". The ARG value is still stored, synchronized and exported.');
            }
        }

        NATIVE_ONLY_CONTEXTS.forEach(nativeSlot => {
            const slot = getSlot(project, nativeSlot);
            if (!slot) return;
            const transform = readTransform(slot);
            const isIdentity = isDefault('translation', transform.translation)
                && isDefault('rotation', transform.rotation)
                && isDefault('scale', transform.scale);
            if (!isIdentity) {
                warnings.push(nativeSlot + ' is a Blockbench-only context. ARG exports exactly seven contexts, so it is not exported.');
            }
        });

        return warnings;
    }

    function refreshViewport() {
        if (!inDisplayMode() || !global.DisplayMode) return false;
        if (typeof global.DisplayMode.updateDisplayBase !== 'function') return false;
        try {
            global.DisplayMode.updateDisplayBase();
            return true;
        } catch (error) {
            return false;
        }
    }

    function selectNativeContext(argContext) {
        const mapping = BY_ARG[argContext];
        if (!mapping) return { ok: false, message: argContext + ' is not an ARG display context.' };
        if (!inDisplayMode()) {
            const entered = enterWorkspace();
            if (!entered.ok) return entered;
        }
        if (activeNativeSlot() === mapping.native) return { ok: true };
        // Use the native context selector itself. Clicking its label runs the same handler a user
        // click runs and keeps the native radio button state correct.
        try {
            if (global.document && typeof global.document.querySelector === 'function') {
                const label = global.document.querySelector('#display_bar label[for="' + mapping.native + '"]');
                if (label && typeof label.click === 'function') label.click();
            }
        } catch (ignored) { /* selector not rendered yet */ }
        if (activeNativeSlot() === mapping.native) return { ok: true };
        const DM = global.DisplayMode;
        if (DM && typeof DM[mapping.loader] === 'function') {
            DM[mapping.loader]();
        } else if (DM && typeof DM.load === 'function') {
            DM.load(mapping.native);
        }
        return activeNativeSlot() === mapping.native
            ? { ok: true }
            : { ok: false, message: 'Blockbench did not switch to ' + mapping.native + '.' };
    }

    ARGWO.displayNative = Object.freeze({
        FIELDS,
        DEFAULTS,
        CONTEXT_MAP,
        ARG_CONTEXTS,
        NATIVE_ONLY_CONTEXTS,
        nativeSlotFor,
        argContextFor,
        isNativeOnly,
        isBedrockProject,
        inDisplayMode,
        workspaceAvailable,
        enterWorkspace,
        activeNativeSlot,
        getSlot,
        ensureSlot,
        readTransform,
        nativeTransformFromArg,
        argTransformFromNative,
        writeTransform,
        projectToNative,
        readIntoConfig,
        nativeSnapshot,
        hasEntry,
        inspect,
        refreshViewport,
        selectNativeContext
    });
})(typeof globalThis !== 'undefined' ? globalThis : this);

// ---- src/display/sync.js ----
/*
 * Event bridge for Blockbench's native Display editor.
 *
 * Blockbench 5.2.2 does not dispatch a display-specific event, but every native transform change
 * and every native context switch ends in DisplayMode.updateDisplayBase() (slider input, numeric
 * commit, reset channel, mirror, paste, preset, undo restore and loadDisp). A single observing
 * wrapper around that public function is therefore the least fragile alternative to polling every
 * frame. The wrapper calls the original first, forwards its return value, never changes its
 * arguments and is removed again on unload. `finish_edit`/`undo`/`redo` in the editor provide a
 * second, event-based safety net if a future Blockbench version replaces the function.
 *
 * The wrapper also sets display_base.rotation.order to ZYX while the ARG workspace is active.
 * Blockbench's default Three.js Euler order is XYZ, which composes Rx*Ry*Rz; ARG composes
 * Rz*Ry*Rx. The authored numbers are unchanged, only the interpretation used by the native viewport,
 * and the original order is restored when the workspace is left or the plugin unloads.
 */
(function (global) {
    'use strict';

    const ARGWO = global.ARGWO = global.ARGWO || {};
    const ROTATION_ORDER = 'ZYX';

    const state = {
        installed: false,
        target: null,
        original: null,
        wrapper: null,
        handlers: null,
        muted: false,
        orderTarget: null,
        savedOrder: null
    };

    function install(handlers) {
        if (state.installed) {
            state.handlers = handlers || state.handlers;
            return true;
        }
        const DM = global.DisplayMode;
        if (!DM || typeof DM.updateDisplayBase !== 'function') return false;
        state.target = DM;
        state.original = DM.updateDisplayBase;
        state.handlers = handlers || {};
        state.wrapper = function () {
            const result = state.original.apply(this, arguments);
            if (!state.muted && state.handlers && typeof state.handlers.onChanged === 'function') {
                try {
                    state.handlers.onChanged(DM.display_slot);
                } catch (error) {
                    if (global.console && global.console.error) {
                        global.console.error('[ARGWO] Native display synchronization failed', error);
                    }
                }
            }
            return result;
        };
        DM.updateDisplayBase = state.wrapper;
        state.installed = true;
        return true;
    }

    function uninstall() {
        const DM = state.target || global.DisplayMode;
        if (DM && state.wrapper && DM.updateDisplayBase === state.wrapper) {
            DM.updateDisplayBase = state.original;
        }
        state.installed = false;
        state.target = null;
        state.original = null;
        state.wrapper = null;
        state.handlers = null;
        state.muted = false;
        return true;
    }

    function isInstalled() {
        return state.installed;
    }

    /* Run a native write without feeding it back into the ARG document. */
    function mute(callback) {
        const previous = state.muted;
        state.muted = true;
        try {
            return callback();
        } finally {
            state.muted = previous;
        }
    }

    function applyRotationOrder() {
        const DM = global.DisplayMode;
        const base = DM && DM.display_base;
        if (!base || !base.rotation) return false;
        if (state.orderTarget === base.rotation && state.savedOrder !== null) return true;
        state.orderTarget = base.rotation;
        state.savedOrder = base.rotation.order || 'XYZ';
        base.rotation.order = ROTATION_ORDER;
        return true;
    }

    function restoreRotationOrder() {
        if (!state.orderTarget) return false;
        state.orderTarget.order = state.savedOrder || 'XYZ';
        state.orderTarget = null;
        state.savedOrder = null;
        return true;
    }

    function rotationOrderApplied() {
        const DM = global.DisplayMode;
        return Boolean(state.orderTarget && DM && DM.display_base
            && DM.display_base.rotation === state.orderTarget
            && DM.display_base.rotation.order === ROTATION_ORDER);
    }

    ARGWO.displayNativeSync = Object.freeze({
        ROTATION_ORDER,
        install,
        uninstall,
        isInstalled,
        mute,
        applyRotationOrder,
        restoreRotationOrder,
        rotationOrderApplied
    });
})(typeof globalThis !== 'undefined' ? globalThis : this);

// ---- src/display/editor.js ----
/*
 * ARG display controller.
 *
 * Blockbench's native Display editor is the only transform editor. This controller:
 * - keeps the durable ARG document in Project.arg_weaponry_display;
 * - projects that document onto the seven ARG-owned native DisplaySlots;
 * - observes native edits and copies them back into the ARG document;
 * - runs ARG display JSON import/export.
 *
 * It never writes display_base.matrix, Project.model_3d, cubes, meshes, bones, UVs, textures or
 * animations. Preview ownership belongs entirely to the native Display mode.
 */
(function (global) {
    'use strict';

    const ARGWO = global.ARGWO = global.ARGWO || {};

    function create(runtime) {
        return {
            revision: 0,
            config: ARGWO.displayConfig.emptyConfig(),
            selectedContext: 'thirdperson_righthand',
            syncEnabled: true,
            lastMessage: '',
            lastTone: 'neutral',
            lastWarnings: [],
            projectUuid: null,
            argProject: false,
            baseline: {},
            handles: [],
            displayModePrepared: false,
            syncing: false,

            init() {
                ARGWO.displayProjectProperty.register();
                this.bindEvents();
                this.projectChanged(true);
            },

            bindEvents() {
                const Blockbench = global.Blockbench;
                if (!Blockbench || typeof Blockbench.on !== 'function') return;
                const keep = handle => { if (handle) this.handles.push(handle); };
                keep(Blockbench.on('select_project new_project close_project', () => this.projectChanged()));
                keep(Blockbench.on('select_mode', event => {
                    if (event && event.mode && event.mode.id === 'display') this.onDisplayModeEntered();
                }));
                keep(Blockbench.on('unselect_mode', event => {
                    if (event && event.mode && event.mode.id === 'display') this.onDisplayModeExited();
                }));
                keep(Blockbench.on('finish_edit', event => this.onEditCommitted(event)));
                keep(Blockbench.on('undo redo', () => this.onHistoryChanged()));
                // select_project fires before a codec has parsed the project data and before
                // ModelProject properties are merged, so the durable ARG document is re-read after
                // the codecs report a completed parse.
                const codecs = global.Codecs || {};
                ['project', 'bedrock', 'bedrock_old'].forEach(id => {
                    const codec = codecs[id];
                    if (codec && typeof codec.on === 'function') {
                        keep(codec.on('parsed', () => this.projectLoaded()));
                    }
                });
            },

            projectLoaded() {
                const project = global.Project || null;
                if (!project) return;
                this.argProject = Boolean(ARGWO.argProject && ARGWO.argProject.isArgProject(project));
                if (!this.argProject) {
                    this.releaseNativeWorkspace();
                    this.baseline = {};
                    this.config = ARGWO.displayConfig.emptyConfig();
                    this.changed();
                    return;
                }
                this.config = ARGWO.displayConfig.readProject(project);
                this.ensureProjectStorage(project);
                this.baseline = {};
                if (ARGWO.displayNative.inDisplayMode()) {
                    this.displayModePrepared = false;
                    this.onDisplayModeEntered();
                } else if (project) {
                    this.prepareNative(project, false);
                }
                this.changed();
            },

            projectChanged(initial) {
                const project = global.Project || null;
                const uuid = project && project.uuid || null;
                this.argProject = Boolean(project && ARGWO.argProject && ARGWO.argProject.isArgProject(project));
                if (!this.argProject) {
                    this.releaseNativeWorkspace();
                    this.projectUuid = uuid;
                    this.baseline = {};
                    this.config = ARGWO.displayConfig.emptyConfig();
                    this.selectedContext = ARGWO.displayConfig.CONTEXTS[0];
                    this.changed();
                    return;
                }
                if (uuid !== this.projectUuid) {
                    this.releaseNativeWorkspace();
                    this.projectUuid = uuid;
                    this.baseline = {};
                    this.config = ARGWO.displayConfig.readProject(project);
                    this.ensureProjectStorage(project);
                    const configured = ARGWO.displayConfig.configuredContexts(this.config);
                    const nativeContext = ARGWO.displayNative.argContextFor(ARGWO.displayNative.activeNativeSlot());
                    if (nativeContext) this.selectedContext = nativeContext;
                    else if (configured.length) this.selectedContext = configured[0];
                    else this.selectedContext = ARGWO.displayConfig.CONTEXTS[0];
                    if (!initial && project) {
                        this.lastMessage = 'Loaded the ARG display configuration from the project.';
                        this.lastTone = 'neutral';
                    }
                    if (project) this.prepareNative(project, false);
                } else if (project) {
                    this.ensureProjectStorage(project);
                    if (ARGWO.displayNative.inDisplayMode()) this.onDisplayModeEntered();
                }
                this.changed();
            },

            isArgProject(project) {
                return Boolean(ARGWO.argProject && ARGWO.argProject.isArgProject(project || global.Project));
            },

            ensureProjectStorage(project) {
                if (project && this.isArgProject(project) && global.Format && global.Format.id === 'bedrock') {
                    ARGWO.displayProjectProperty.ensure(project);
                }
            },

            /* ---------- native workspace ---------- */

            prepareNative(project, clearUndeclared) {
                if (!this.isArgProject(project) || !ARGWO.displayNative.isBedrockProject(project)) return null;
                const result = ARGWO.displayNativeSync.mute(() =>
                    ARGWO.displayNative.projectToNative(project, this.config, {
                        clearUndeclared: Boolean(clearUndeclared),
                        resetUnsupported: true
                    }));
                this.baseline = ARGWO.displayNative.nativeSnapshot(project);
                return result;
            },

            onDisplayModeEntered() {
                if (this.displayModePrepared) {
                    this.changed();
                    return;
                }
                const project = global.Project;
                if (!this.isArgProject(project) || !ARGWO.displayNative.isBedrockProject(project)) return;
                ARGWO.displayNativeSync.applyRotationOrder();
                ARGWO.displayNativeSync.install({
                    onChanged: slotId => this.onNativeChanged(slotId)
                });
                this.prepareNative(project, false);
                this.displayModePrepared = true;
                const nativeContext = ARGWO.displayNative.argContextFor(ARGWO.displayNative.activeNativeSlot());
                if (nativeContext) this.selectedContext = nativeContext;
                this.onNativeChanged(ARGWO.displayNative.activeNativeSlot());
            },

            onDisplayModeExited() {
                ARGWO.displayNativeSync.uninstall();
                ARGWO.displayNativeSync.restoreRotationOrder();
                this.displayModePrepared = false;
                this.baseline = {};
                this.changed();
            },

            releaseNativeWorkspace() {
                ARGWO.displayNativeSync.uninstall();
                ARGWO.displayNativeSync.restoreRotationOrder();
                this.displayModePrepared = false;
                this.baseline = {};
            },

            onNativeChanged(slotId) {
                if (!this.syncEnabled || this.syncing) {
                    this.changed();
                    return;
                }
                const project = global.Project;
                if (!this.isArgProject(project) || !ARGWO.displayNative.isBedrockProject(project)) return;
                const argContext = ARGWO.displayNative.argContextFor(slotId);
                if (!argContext) {
                    // firstperson_* and embedded are native-only. Never map them onto ARG data.
                    this.changed();
                    return;
                }
                this.selectedContext = argContext;
                this.syncContext(argContext);
                this.changed();
            },

            onEditCommitted(event) {
                if (!this.isArgProject(global.Project)) return;
                if (!event || !event.aspects || !event.aspects.display_slots) return;
                const slots = Array.isArray(event.aspects.display_slots) ? event.aspects.display_slots : [];
                slots.forEach(slotId => {
                    const argContext = ARGWO.displayNative.argContextFor(slotId);
                    if (argContext && this.syncEnabled) this.syncContext(argContext);
                });
                this.changed();
            },

            onHistoryChanged() {
                if (!this.isArgProject(global.Project)) return;
                if (!this.syncEnabled) {
                    this.changed();
                    return;
                }
                this.syncAll(false);
                this.changed();
            },

            syncContext(argContext) {
                const project = global.Project;
                if (!project || !this.isArgProject(project)) return { changed: false };
                if (!this.baseline[argContext]) {
                    // First observation of this native slot: record it instead of overwriting ARG
                    // with values that were never edited by the user.
                    const snapshot = ARGWO.displayNative.nativeSnapshot(project, [argContext]);
                    if (snapshot[argContext]) this.baseline[argContext] = snapshot[argContext];
                    return { changed: false };
                }
                const baseline = {};
                baseline[argContext] = this.baseline[argContext];
                let result;
                this.syncing = true;
                try {
                    result = ARGWO.displayNative.readIntoConfig(this.config, project, {
                        contexts: [argContext],
                        baseline
                    });
                } finally {
                    this.syncing = false;
                }
                const snapshot = ARGWO.displayNative.nativeSnapshot(project, [argContext]);
                if (snapshot[argContext]) this.baseline[argContext] = snapshot[argContext];
                if (result.changed) {
                    this.config = result.config;
                    this.persist();
                }
                return result;
            },

            syncAll(force) {
                const project = global.Project;
                if (!project || !this.isArgProject(project)) return { changed: false, changedContexts: [] };
                let result;
                this.syncing = true;
                try {
                    result = ARGWO.displayNative.readIntoConfig(this.config, project, {
                        contexts: ARGWO.displayConfig.CONTEXTS,
                        baseline: this.baseline,
                        force: Boolean(force)
                    });
                } finally {
                    this.syncing = false;
                }
                this.baseline = ARGWO.displayNative.nativeSnapshot(project);
                if (result.changed) {
                    this.config = result.config;
                    this.persist();
                }
                return result;
            },


            openWorkspace() {
                if (!global.Project || !global.Format) {
                    this.notify('Open a Bedrock weapon project first.', 'bad');
                    return false;
                }
                if (!this.isArgProject(global.Project)) {
                    this.notify('This project is not marked as an ARG Weaponry project.', 'bad');
                    return false;
                }
                if (global.Format.id !== 'bedrock') {
                    this.notify('This project is not a Bedrock Entity model. ARG display editing is unavailable.', 'bad');
                    return false;
                }
                const entered = ARGWO.displayNative.enterWorkspace();
                if (!entered.ok) {
                    this.notify(entered.message, 'bad');
                    return false;
                }
                this.onDisplayModeEntered();
                const argContext = ARGWO.displayNative.argContextFor(ARGWO.displayNative.activeNativeSlot());
                if (argContext) this.selectedContext = argContext;
                this.notify('Blockbench native Display controls are the ARG transform editor.', 'good');
                this.changed();
                return true;
            },

            goToContext(argContext) {
                if (!ARGWO.displayConfig.CONTEXTS.includes(argContext)) return false;
                const project = global.Project;
                if (!this.isArgProject(project) || !ARGWO.displayNative.isBedrockProject(project)) {
                    this.notify('Open a Bedrock Entity weapon project first.', 'bad');
                    return false;
                }
                const entered = ARGWO.displayNative.enterWorkspace();
                if (!entered.ok) {
                    this.notify(entered.message, 'bad');
                    return false;
                }
                this.onDisplayModeEntered();
                const result = ARGWO.displayNative.selectNativeContext(argContext);
                if (!result.ok) {
                    this.notify(result.message, 'bad');
                    return false;
                }
                this.selectedContext = argContext;
                this.changed();
                return true;
            },

            alignNative() {
                const project = global.Project;
                if (!this.isArgProject(project) || !ARGWO.displayNative.isBedrockProject(project)) {
                    this.notify('Open a Bedrock Entity weapon project first.', 'bad');
                    return false;
                }
                if (!ARGWO.displayNative.inDisplayMode()) {
                    const entered = ARGWO.displayNative.enterWorkspace();
                    if (!entered.ok) {
                        this.notify(entered.message, 'bad');
                        return false;
                    }
                }
                this.onDisplayModeEntered();
                const report = this.prepareNative(project, false);
                ARGWO.displayNative.refreshViewport();
                const count = report ? report.written.length + report.created.length : 0;
                this.notify('Wrote ' + count + ' ARG context(s) into Blockbench Display settings.', 'good');
                this.changed();
                return true;
            },

            readNative() {
                const project = global.Project;
                if (!this.isArgProject(project) || !ARGWO.displayNative.isBedrockProject(project)) {
                    this.notify('Open a Bedrock Entity weapon project first.', 'bad');
                    return false;
                }
                const result = this.syncAll(true);
                this.notify(result.changedContexts.length
                    ? 'Adopted native Display values for ' + result.changedContexts.length + ' context(s).'
                    : 'No native Display values needed to be adopted.',
                    result.changedContexts.length ? 'good' : 'neutral');
                this.changed();
                return true;
            },

            refreshViewport() {
                if (!this.isArgProject(global.Project)) return;
                if (ARGWO.displayNative.refreshViewport()) {
                    this.notify('Native Display viewport refreshed.', 'neutral');
                } else {
                    this.notify('Open Blockbench Display mode to refresh the viewport.', 'bad');
                }
            },

            setSyncEnabled(value) {
                this.syncEnabled = Boolean(value);
                this.notify(this.syncEnabled
                    ? 'Native Display edits are synchronized into the ARG document.'
                    : 'Synchronization is off: native edits are not written to the ARG document.', 'neutral');
            },


            /* ---------- read-only panel data ---------- */

            contexts() {
                const nativeSlot = ARGWO.displayNative.activeNativeSlot();
                return ARGWO.displayConfig.CONTEXTS.map(id => {
                    const info = ARGWO.display.byId(id);
                    const entry = this.config.display_views && this.config.display_views[id];
                    return {
                        id,
                        label: info ? info.label : id,
                        note: info ? info.note : '',
                        active: ARGWO.displayNative.nativeSlotFor(id) === nativeSlot,
                        configured: ARGWO.displayNative.hasEntry(entry),
                        collapsed: this.isCollapsed(id)
                    };
                });
            },

            contextInfo() {
                return ARGWO.display.byId(this.selectedContext)
                    || { id: this.selectedContext, label: this.selectedContext, note: '' };
            },

            nativeStatus() {
                const nativeSlot = ARGWO.displayNative.activeNativeSlot();
                const argContext = ARGWO.displayNative.argContextFor(nativeSlot);
                return {
                    available: ARGWO.displayNative.workspaceAvailable(),
                    inDisplayMode: ARGWO.displayNative.inDisplayMode(),
                    nativeSlot: nativeSlot || '',
                    argContext: argContext || '',
                    nativeOnly: ARGWO.displayNative.isNativeOnly(nativeSlot),
                    rotationOrder: ARGWO.displayNativeSync.ROTATION_ORDER
                };
            },

            fieldSummary() {
                const entry = this.config.display_views && this.config.display_views[this.selectedContext];
                return ARGWO.displayConfig.FIELDS.map(field => {
                    const declared = Boolean(entry && Array.isArray(entry[field]));
                    const vector = declared ? entry[field] : ARGWO.displayConfig.DEFAULTS[field];
                    return {
                        field,
                        label: field.charAt(0).toUpperCase() + field.slice(1),
                        declared,
                        text: '[' + vector.join(', ') + ']'
                    };
                });
            },

            warnings() {
                if (!this.isArgProject(global.Project)) return [];
                const list = this.lastWarnings.slice();
                for (const warning of ARGWO.displayNative.inspect(global.Project, this.config)) {
                    if (!list.includes(warning)) list.push(warning);
                }
                if (!this.syncEnabled) {
                    list.push('Synchronization is disabled. Native Display edits will not update the ARG document.');
                }
                return list;
            },

            isCollapsed(argContext) {
                const entry = this.config.display_views && this.config.display_views[argContext];
                if (!entry || !Array.isArray(entry.scale)) return false;
                return ARGWO.displayTransform.isCollapsed(
                    ARGWO.displayTransform.composeForArg(ARGWO.displayConfig.transformForPreview(this.config, argContext)));
            },

            configuredContexts() {
                return ARGWO.displayConfig.configuredContexts(this.config);
            },

            collapsed() {
                return this.isCollapsed(this.selectedContext);
            },

            resource(key) {
                return this.config[key] || '';
            },

            setResource(key, value) {
                this.config = ARGWO.displayConfig.setResource(this.config, key, value);
                this.persist();
                this.changed();
            },


            /* ---------- import / export ---------- */

            importJsonText(text, sourceName) {
                const project = global.Project;
                if (!project || !global.Format || global.Format.id !== 'bedrock') {
                    this.notify('Open a Bedrock Entity weapon project first.', 'bad');
                    return { ok: false, config: this.config, warnings: [], error: 'No Bedrock project.' };
                }
                const result = ARGWO.displayConfig.importJson(text);
                if (!result.ok) {
                    this.notify(result.error, 'bad');
                    return result;
                }
                // Explicit import is an intentional ARG action: adopt the project only after the
                // document parsed successfully.
                if (ARGWO.argProject && !ARGWO.argProject.isArgProject(project)) ARGWO.argProject.mark(project);
                this.argProject = true;
                this.config = result.config;
                this.persist();
                this.lastWarnings = result.warnings.slice();
                if (ARGWO.displayNative.isBedrockProject(project)) {
                    // Import replaces the whole ARG document: every ARG context is projected, and
                    // contexts absent from the file are reset to native defaults.
                    this.prepareNative(project, true);
                    if (ARGWO.displayNative.inDisplayMode()) ARGWO.displayNative.refreshViewport();
                }
                this.notify('Imported ARG display JSON' + (sourceName ? ' from ' + sourceName : '') + '.',
                    result.warnings.length ? 'warn' : 'good');
                return result;
            },

            importFile() {
                if (!global.Project) {
                    this.notify('Open a Bedrock weapon project first.', 'bad');
                    return;
                }
                global.Blockbench.import({
                    resource_id: 'arg_weaponry_display',
                    extensions: ['json'],
                    type: 'ARG Weaponry display JSON',
                    readtype: 'text',
                    title: 'Import ARG display JSON'
                }, files => {
                    if (!files || !files.length) return;
                    const content = files[0].content;
                    this.importJsonText(typeof content === 'string' ? content : '', files[0].name);
                });
            },

            exportText() {
                return ARGWO.displayConfig.exportText(this.config);
            },

            exportFile() {
                if (!global.Project) {
                    this.notify('Open a Bedrock weapon project first.', 'bad');
                    return;
                }
                if (!this.isArgProject(global.Project)) {
                    this.notify('This project is not marked as an ARG Weaponry project.', 'bad');
                    return;
                }
                // Capture any final native value before writing the file.
                if (this.syncEnabled && ARGWO.displayNative.inDisplayMode()) this.syncAll(false);
                const text = this.exportText();
                global.Blockbench.showMessageBox({
                    title: 'Export ARG display JSON',
                    message: 'This exports only the ARG display document. The original geometry and animation files are not modified.\n\n'
                        + 'Choose Export, then select a location in the native save dialog. The dialog handles existing-file confirmation.',
                    buttons: ['Export', 'Cancel'],
                    cancelIndex: 1,
                    width: 520
                }, button => {
                    if (button !== 0) return;
                    const projectName = (global.Project.name || global.Project.geometry_name || 'weapon')
                        .replace(/\.[^.]+$/, '').replace(/[^a-zA-Z0-9_.-]+/g, '_') || 'weapon';
                    global.Blockbench.export({
                        resource_id: 'arg_weaponry_display',
                        type: 'ARG Weaponry display JSON',
                        extensions: ['json'],
                        name: projectName + '.display.json',
                        content: text
                    }, path => {
                        this.notify('Exported display JSON to ' + path, 'good');
                    });
                });
            },


            /* ---------- lifecycle ---------- */

            persist() {
                if (!global.Format || global.Format.id !== 'bedrock' || !this.isArgProject(global.Project)) return;
                // Editing an existing legacy ARG project adopts the persistent marker without changing
                // its identity heuristics or ordinary projects.
                if (ARGWO.argProject) ARGWO.argProject.mark(global.Project);
                ARGWO.displayConfig.writeProject(global.Project, this.config);
            },

            notify(message, tone) {
                this.lastMessage = message || '';
                this.lastTone = tone || 'neutral';
                if (this.lastTone === 'bad' && global.Blockbench && global.Blockbench.showQuickMessage) {
                    global.Blockbench.showQuickMessage(message, 3000);
                }
                this.changed();
            },

            changed() {
                this.revision++;
                if (runtime && runtime.refresh) runtime.refresh();
            },

            dispose() {
                this.releaseNativeWorkspace();
                for (const handle of this.handles) {
                    try { handle.delete(); } catch (ignored) { /* already removed */ }
                }
                this.handles = [];
                this.syncEnabled = false;
                // Keep the project data property registered so a disabled/reloaded plugin does not
                // make a later project save drop the authored ARG display document. It has no UI.
                this.lastWarnings = [];
            }
        };
    }

    ARGWO.createDisplayEditor = create;
})(typeof globalThis !== 'undefined' ? globalThis : this);

// ---- src/display/toolbar.js ----
/*
 * ARG Display as a native main-toolbar workspace.
 *
 * Blockbench's native Display mode is already the ARG transform editor: it owns the display scene,
 * the seven DisplaySlots and the transform controls. Creating a second Mode for ARG Display would
 * duplicate that workspace, so this module exposes the same native mode under the "ARG Display"
 * label for recognised ARG projects and moves it after the ARG ADS tab. For ordinary projects the
 * original label and native tab order are restored, and the mode itself is never created, deleted or
 * re-implemented here.
 *
 * The ARG Display companion panel is opened when the display mode is selected on an ARG project, so
 * the native transform editor stays the single editor.
 */
(function (global) {
    'use strict';

    const ARGWO = global.ARGWO = global.ARGWO || {};
    const DISPLAY_MODE_ID = 'display';
    const ARG_DISPLAY_NAME = 'ARG Display';
    const NATIVE_DISPLAY_NAME = 'Display';

    function modeOptions() {
        return global.Modes && global.Modes.options && typeof global.Modes.options === 'object'
            ? global.Modes.options : null;
    }

    function setKey(object, key, value) {
        if (global.Vue && typeof global.Vue.set === 'function') global.Vue.set(object, key, value);
        else object[key] = value;
    }

    function deleteKey(object, key) {
        if (global.Vue && typeof global.Vue.delete === 'function') global.Vue.delete(object, key);
        else delete object[key];
    }

    function sameOrder(left, right) {
        if (!Array.isArray(left) || !Array.isArray(right) || left.length !== right.length) return false;
        for (let index = 0; index < left.length; index++) {
            if (left[index] !== right[index]) return false;
        }
        return true;
    }


    function create(runtime) {
        const state = {
            installed: false,
            mode: null,
            originalName: NATIVE_DISPLAY_NAME,
            originalOrder: [],
            originalCondition: null,
            conditionOverridden: false,
            argActive: false,
            listeners: []
        };

        function refreshModeSelector() {
            const vue = global.Modes && global.Modes.vue;
            if (vue && typeof vue.$forceUpdate === 'function') vue.$forceUpdate();
        }

        function capture() {
            const options = modeOptions();
            if (!options || !options[DISPLAY_MODE_ID]) return false;
            if (state.mode && state.conditionOverridden && state.mode !== options[DISPLAY_MODE_ID]) {
                state.mode.condition = state.originalCondition;
                state.conditionOverridden = false;
            }
            state.mode = options[DISPLAY_MODE_ID];
            const currentName = state.mode.name;
            state.originalName = currentName && currentName !== ARG_DISPLAY_NAME ? currentName : NATIVE_DISPLAY_NAME;
            state.originalOrder = Object.keys(options);
            if (!state.conditionOverridden) state.originalCondition = state.mode.condition;
            return true;
        }

        function originalConditionMet() {
            const condition = state.originalCondition;
            try {
                if (typeof condition === 'function') return Boolean(condition());
                if (condition && typeof global.Condition === 'function') return Boolean(global.Condition(condition));
                return Boolean(condition);
            } catch (ignored) {
                // Format is not always available (start screen, closing the last project). The native
                // condition for Display reads Format.display_mode, so it can throw there; a hidden tab
                // is the correct result until a project exists again.
                return false;
            }
        }

        /*
         * Bedrock Entity projects have Format.display_mode === false in Blockbench 5.2.2, so the
         * native Display mode is registered but never shown as a tab. ARG projects still need that
         * exact mode (it owns the display scene and the seven slots), so its condition is widened for
         * ARG projects only. The original condition function is restored for every other project.
         */
        function setCondition(active) {
            const mode = state.mode;
            if (!mode) return false;
            if (active) {
                if (!state.conditionOverridden) {
                    mode.condition = () => originalConditionMet() || isArgDisplayProject();
                    state.conditionOverridden = true;
                    return true;
                }
                return false;
            }
            if (state.conditionOverridden) {
                mode.condition = state.originalCondition;
                state.conditionOverridden = false;
                return true;
            }
            return false;
        }

        function desiredOrder(active) {
            const current = Object.keys(modeOptions());
            const base = state.originalOrder.filter(id => current.includes(id));
            const extras = current.filter(id => !state.originalOrder.includes(id));
            if (!active) return base.concat(extras);
            // Edit, Paint, Animate, [plugin modes: ARG ADS], ARG Display.
            return base.filter(id => id !== DISPLAY_MODE_ID)
                .concat(extras.filter(id => id !== DISPLAY_MODE_ID))
                .concat([DISPLAY_MODE_ID]);
        }

        function reorder(order) {
            const options = modeOptions();
            if (!options || sameOrder(Object.keys(options), order)) return false;
            const modes = {};
            for (const id of Object.keys(options)) modes[id] = options[id];
            for (const id of Object.keys(options)) deleteKey(options, id);
            for (const id of order) {
                if (modes[id]) setKey(options, id, modes[id]);
            }
            refreshModeSelector();
            return true;
        }

        function isArgDisplayProject() {
            return Boolean(ARGWO.argProject && ARGWO.argProject.isArgProject(global.Project)
                && global.Project && global.Format && global.Format.id === 'bedrock');
        }

        function refresh() {
            const options = modeOptions();
            if (!options || !options[DISPLAY_MODE_ID]) return false;
            if (state.mode !== options[DISPLAY_MODE_ID]) capture();
            const mode = options[DISPLAY_MODE_ID];
            if (!mode) return false;
            const active = isArgDisplayProject();
            state.argActive = active;
            const name = active ? ARG_DISPLAY_NAME : state.originalName;
            let changed = false;
            if (mode.name !== name) {
                mode.name = name;
                changed = true;
            }
            if (setCondition(active)) changed = true;
            if (reorder(desiredOrder(active))) changed = true;
            if (changed) refreshModeSelector();
            return active;
        }

        function onModeSelected(event) {
            if (!event || !event.mode || event.mode.id !== DISPLAY_MODE_ID) return;
            if (!isArgDisplayProject()) return;
            if (runtime && runtime.openDisplayPanel) runtime.openDisplayPanel();
        }

        function install() {
            if (state.installed) return true;
            if (!capture()) return false;
            state.installed = true;
            refresh();
            if (global.Blockbench && typeof global.Blockbench.on === 'function') {
                state.listeners.push(global.Blockbench.on('select_mode', onModeSelected));
            }
            return true;
        }

        function dispose() {
            const options = modeOptions();
            if (options && state.mode) {
                if (state.conditionOverridden) {
                    state.mode.condition = state.originalCondition;
                    state.conditionOverridden = false;
                }
                if (state.mode.name !== state.originalName) state.mode.name = state.originalName;
                const current = Object.keys(options);
                const extras = current.filter(id => !state.originalOrder.includes(id));
                reorder(state.originalOrder.concat(extras));
                refreshModeSelector();
            }
            for (const handle of state.listeners) {
                try { handle.delete(); } catch (ignored) { /* already removed */ }
            }
            state.listeners = [];
            state.installed = false;
            state.mode = null;
            state.argActive = false;
        }

        return {
            install,
            dispose,
            refresh,
            state() {
                const options = modeOptions();
                return {
                    installed: state.installed,
                    active: state.argActive,
                    name: options && options[DISPLAY_MODE_ID] ? options[DISPLAY_MODE_ID].name : '',
                    order: options ? Object.keys(options) : []
                };
            }
        };
    }

    ARGWO.displayToolbar = Object.freeze({
        DISPLAY_MODE_ID,
        ARG_DISPLAY_NAME,
        NATIVE_DISPLAY_NAME,
        create
    });
})(typeof globalThis !== 'undefined' ? globalThis : this);

// ---- src/ads/constraint.js ----
/*
 * Java-parity ADS mathematics for the Blockbench preview.
 *
 * Ported from the actual mod sources:
 * - weapon/aiming/AdsConstraint.java
 * - client/camera/CameraBoneAnimation.java
 * - client/render/ViewBoneTransform.java and ViewPlacement.java
 * - weapon/model/RotationConvention.java, BoneTransformPolicy.java
 *
 * Values passed in and returned here are Blockbench authoring-space values (model units, degrees).
 * Blockbench's Bedrock import converts the file into the same space its viewport, Minecraft's model
 * space and the renderer's camera space use (X mirrored once), so the formulas below are the Java
 * formulas expressed in that space. See docs/RESEARCH.md for the derivation.
 */
(function (global) {
    'use strict';

    const ARGWO = global.ARGWO = global.ARGWO || {};

    const BASE_BONE = 'base';
    const ADS_OFFSET_BONE = 'ads_offset';
    const CAMERA_BONE = 'camera';
    const DEFAULT_VIEW_BONE = 'default_view';
    const AIMING_VIEW_BONE = 'aiming_view';
    const UNITS_PER_BLOCK = 16;
    /* ViewBoneTransform.SCALE. In Blockbench units a model unit is 1/16 block, so the scale is
     * 0.42 instead of the Java 0.42/16 block-space scale. The physical size is identical. */
    const VIEW_SCALE = 0.42;

    function finite(value, fallback) {
        return typeof value === 'number' && Number.isFinite(value) ? value : fallback;
    }

    function vector(value) {
        if (!Array.isArray(value) || value.length < 3) return null;
        const x = finite(value[0], NaN);
        const y = finite(value[1], NaN);
        const z = finite(value[2], NaN);
        return Number.isNaN(x) || Number.isNaN(y) || Number.isNaN(z) ? null : [x, y, z];
    }

    function clamp01(value) {
        return Math.max(0, Math.min(1, finite(value, 0)));
    }

    /* AdsConstraint.retention: abs(value), clamped to [0, 1]. */
    function retention(value) {
        return Math.max(0.0, Math.min(1.0, Math.abs(finite(value, 0))));
    }

    /* AdsConstraint.rotationRetention: authored + animated, then abs/clamp. */
    function rotationRetention(authoredRotation, animatedRotation) {
        const authored = vector(authoredRotation) || [0, 0, 0];
        const animated = vector(animatedRotation);
        return [0, 1, 2].map(axis => retention(authored[axis] + (animated ? animated[axis] : 0)));
    }

    /* AdsConstraint.positionRetention: animated position only; a missing channel is zero. */
    function positionRetention(animatedPosition) {
        const animated = vector(animatedPosition);
        if (!animated) return [0, 0, 0];
        return [0, 1, 2].map(axis => retention(animated[axis]));
    }

    /* AdsConstraint.correct(double, double, double). */
    function correctValue(animated, axisRetention, weight) {
        if (!Number.isFinite(animated) || axisRetention >= 1.0 || weight <= 0.0) return animated;
        return animated + animated * (axisRetention - 1.0) * weight;
    }

    function correctVector(value, retentionVector, weight) {
        if (!value) return null;
        return [0, 1, 2].map(axis => correctValue(value[axis], retentionVector[axis], weight));
    }

    /* AdsConstraint.correct(...) for one sampled bone. Scale is deliberately untouched. */
    function correctSample(sample, rotationRetentionVector, positionRetentionVector, weight) {
        if (!sample) return null;
        const rotation = sample.rotation ? correctVector(sample.rotation, rotationRetentionVector, weight) : null;
        const position = sample.position ? correctVector(sample.position, positionRetentionVector, weight) : null;
        if (!rotation && !position) return null;
        // AdsConstraint.correct returns false when the corrected channels are identical, so a
        // retention of 1 must not be reported as a change.
        if (sameVector(rotation, sample.rotation || null) && sameVector(position, sample.position || null)) {
            return null;
        }
        return {
            rotation,
            position,
            scale: sample.scale ? sample.scale.slice() : null
        };
    }

    function sameVector(a, b) {
        if (!a || !b) return a === b;
        return a[0] === b[0] && a[1] === b[1] && a[2] === b[2];
    }

    /*
     * AdsConstraint.apply.
     *
     * model: { hasBase, hasAdsOffset, adsOffsetAuthoredRotation }
     * pose:  { bones: { name: { rotation, position, scale } } }
     * options: {
     *   progress, cameraEnabled,
     *   cameraRetention: 'ads_offset' | number,
     *   offsetOverride: sample|null|undefined
     * }
     *
     * offsetOverride reproduces ViewController.preserveAdsRetention: while an action plays and the
     * action clip does not author ads_offset, the last evaluated ADS retention is overlaid. A reload
     * must pass undefined so it always keeps its own authored sample.
     */
    function applyConstraint(pose, model, options) {
        const bones = pose && pose.bones || {};
        const weight = clamp01(options && options.progress);
        const result = {
            bones: Object.assign({}, bones),
            changed: false,
            baseChanged: false,
            cameraChanged: false,
            offsetOverlaid: false,
            rotationRetention: [1, 1, 1],
            positionRetention: [1, 1, 1],
            effectiveOffset: null,
            cameraRetention: null
        };
        if (Object.keys(bones).length === 0 || !model) return result;

        const hasBase = Boolean(model.hasBase);
        const hasOffset = Boolean(model.hasAdsOffset);
        const cameraEnabled = Boolean(options && options.cameraEnabled);
        const explicitCamera = options && typeof options.cameraRetention === 'number'
            && Number.isFinite(options.cameraRetention);
        if (!hasBase && !hasOffset && !(cameraEnabled && explicitCamera)) return result;
        if (weight <= 0) return result;

        let offset = null;
        if (options && Object.prototype.hasOwnProperty.call(options, 'offsetOverride')) {
            offset = options.offsetOverride || null;
        } else {
            offset = bones[ADS_OFFSET_BONE] || null;
        }
        result.effectiveOffset = offset;
        // WeaponPoseLayers.overlayBone: preserveAdsRetention overlays the last ADS retention on
        // an action pose. Missing channels keep the current clip's value and scale is never taken
        // from the overlay, exactly like the Java layer.
        if (offset && options
            && Object.prototype.hasOwnProperty.call(options, 'offsetOverride')) {
            const existing = bones[ADS_OFFSET_BONE] || null;
            const overlaid = {
                rotation: offset.rotation || (existing && existing.rotation) || null,
                position: offset.position || (existing && existing.position) || null,
                scale: existing && existing.scale ? existing.scale.slice() : null
            };
            if ((overlaid.rotation && (!existing || !sameVector(overlaid.rotation, existing.rotation)))
                || (overlaid.position && (!existing || !sameVector(overlaid.position, existing.position)))) {
                result.bones[ADS_OFFSET_BONE] = overlaid;
                result.offsetOverlaid = true;
            }
        }
        result.rotationRetention = hasOffset
            ? rotationRetention(model.adsOffsetAuthoredRotation, offset && offset.rotation)
            : [1, 1, 1];
        result.positionRetention = hasOffset
            ? positionRetention(offset && offset.position)
            : [1, 1, 1];

        if (hasBase && hasOffset) {
            const corrected = correctSample(bones[BASE_BONE], result.rotationRetention,
                result.positionRetention, weight);
            if (corrected) {
                result.bones[BASE_BONE] = corrected;
                result.changed = true;
                result.baseChanged = true;
            }
        }

        if (cameraEnabled && CAMERA_BONE !== BASE_BONE) {
            let rotationRetentionVector;
            let positionRetentionVector;
            if (explicitCamera) {
                const value = clamp01(options.cameraRetention);
                rotationRetentionVector = [value, value, value];
                positionRetentionVector = [value, value, value];
            } else {
                rotationRetentionVector = result.rotationRetention;
                positionRetentionVector = result.positionRetention;
            }
            result.cameraRetention = explicitCamera ? clamp01(options.cameraRetention) : null;
            const correctedCamera = correctSample(bones[CAMERA_BONE], rotationRetentionVector,
                positionRetentionVector, weight);
            if (correctedCamera) {
                result.bones[CAMERA_BONE] = correctedCamera;
                result.changed = true;
                result.cameraChanged = true;
            }
        }
        return result;
    }


    /* ---------- quaternion helpers (column-vector convention) ---------- */

    function quatMultiply(a, b) {
        return [
            a[3] * b[0] + a[0] * b[3] + a[1] * b[2] - a[2] * b[1],
            a[3] * b[1] - a[0] * b[2] + a[1] * b[3] + a[2] * b[0],
            a[3] * b[2] + a[0] * b[1] - a[1] * b[0] + a[2] * b[3],
            a[3] * b[3] - a[0] * b[0] - a[1] * b[1] - a[2] * b[2]
        ];
    }

    function quatNormalize(q) {
        const length = Math.hypot(q[0], q[1], q[2], q[3]) || 1;
        return [q[0] / length, q[1] / length, q[2] / length, q[3] / length];
    }

    function quatInverse(q) {
        const normalized = quatNormalize(q);
        return [-normalized[0], -normalized[1], -normalized[2], normalized[3]];
    }

    function quatFromAxisAngle(axis, degrees) {
        const half = degrees * Math.PI / 360;
        const sine = Math.sin(half);
        return [axis[0] * sine, axis[1] * sine, axis[2] * sine, Math.cos(half)];
    }

    /* Rz * Ry * Rx, matching Format.euler_order ZYX and BoneTransformPolicy. */
    function quatFromEulerZYX(rotation) {
        const value = vector(rotation) || [0, 0, 0];
        return quatNormalize(quatMultiply(
            quatMultiply(quatFromAxisAngle([0, 0, 1], value[2]),
                quatFromAxisAngle([0, 1, 0], value[1])),
            quatFromAxisAngle([1, 0, 0], value[0])));
    }

    function quatRotate(q, point) {
        const p = [point[0], point[1], point[2], 0];
        const rotated = quatMultiply(quatMultiply(q, p), quatInverse(q));
        return [rotated[0], rotated[1], rotated[2]];
    }

    function quatSlerp(a, b, t) {
        const qa = quatNormalize(a);
        const qb = quatNormalize(b);
        let dot = qa[0] * qb[0] + qa[1] * qb[1] + qa[2] * qb[2] + qa[3] * qb[3];
        let target = qb.slice();
        if (dot < 0) {
            dot = -dot;
            target = [-qb[0], -qb[1], -qb[2], -qb[3]];
        }
        if (dot > 0.9995) {
            return quatNormalize([
                qa[0] + (target[0] - qa[0]) * t,
                qa[1] + (target[1] - qa[1]) * t,
                qa[2] + (target[2] - qa[2]) * t,
                qa[3] + (target[3] - qa[3]) * t
            ]);
        }
        const theta = Math.acos(Math.max(-1, Math.min(1, dot)));
        const sinTheta = Math.sin(theta);
        const wa = Math.sin((1 - t) * theta) / sinTheta;
        const wb = Math.sin(t * theta) / sinTheta;
        return quatNormalize([
            qa[0] * wa + target[0] * wb,
            qa[1] * wa + target[1] * wb,
            qa[2] * wa + target[2] * wb,
            qa[3] * wa + target[3] * wb
        ]);
    }

    function rotateAround(point, pivot, rotation) {
        const local = [point[0] - pivot[0], point[1] - pivot[1], point[2] - pivot[2]];
        const rotated = quatRotate(quatFromEulerZYX(rotation), local);
        return [rotated[0] + pivot[0], rotated[1] + pivot[1], rotated[2] + pivot[2]];
    }

    /*
     * ViewBoneTransform.pivotInModelSpace + anchor orientation, in Blockbench space.
     * chain is root -> anchor, each { origin, rotation } in model units/degrees.
     */
    function anchorPlacement(chain) {
        if (!Array.isArray(chain) || chain.length === 0) {
            return {
                quaternion: [0, 0, 0, 1],
                translation: [0, 0, 0],
                scale: VIEW_SCALE,
                pivot: [0, 0, 0],
                rotation: [0, 0, 0],
                loaded: false
            };
        }
        let pivot = (chain[chain.length - 1].origin || [0, 0, 0]).slice();
        for (let index = 0; index < chain.length - 1; index++) {
            pivot = rotateAround(pivot, chain[index].origin || [0, 0, 0], chain[index].rotation || [0, 0, 0]);
        }
        let orientation = [0, 0, 0, 1];
        for (const bone of chain) {
            orientation = quatMultiply(orientation, quatFromEulerZYX(bone.rotation || [0, 0, 0]));
        }
        const inverse = quatInverse(orientation);
        const rotatedPivot = quatRotate(inverse, [-pivot[0], -pivot[1], -pivot[2]]);
        return {
            quaternion: inverse,
            translation: [
                rotatedPivot[0] * VIEW_SCALE,
                rotatedPivot[1] * VIEW_SCALE,
                rotatedPivot[2] * VIEW_SCALE
            ],
            scale: VIEW_SCALE,
            pivot,
            rotation: orientation,
            loaded: true
        };
    }

    /* ViewPlacement.blend: translation lerp, quaternion slerp, uniform scale lerp. */
    function blendPlacements(hip, aiming, progress) {
        if (!hip) return aiming ? Object.assign({}, aiming) : null;
        if (!aiming) return Object.assign({}, hip);
        const t = clamp01(progress);
        if (t <= 0) return Object.assign({}, hip);
        if (t >= 1) return Object.assign({}, aiming);
        return {
            quaternion: quatSlerp(hip.quaternion, aiming.quaternion, t),
            translation: [0, 1, 2].map(axis => hip.translation[axis] + (aiming.translation[axis] - hip.translation[axis]) * t),
            scale: hip.scale + (aiming.scale - hip.scale) * t,
            loaded: true
        };
    }


    /*
     * CameraBoneAnimation.boneOrientation / cameraSpaceRotation, expressed in Blockbench space.
     * chain is root -> camera, each { name, rotation } (authored, degrees).
     * correctedPose is { bones: {...} } after AdsConstraint.apply.
     */
    function cameraOrientation(chain, correctedPose) {
        if (!Array.isArray(chain) || chain.length === 0) return null;
        const bones = correctedPose && correctedPose.bones || {};
        let rest = [0, 0, 0, 1];
        let animated = [0, 0, 0, 1];
        for (const bone of chain) {
            const authored = vector(bone.rotation) || [0, 0, 0];
            rest = quatMultiply(rest, quatFromEulerZYX(authored));
            const sample = bones[bone.name];
            const delta = sample && sample.rotation ? sample.rotation : [0, 0, 0];
            animated = quatMultiply(animated, quatFromEulerZYX([
                authored[0] + delta[0],
                authored[1] + delta[1],
                authored[2] + delta[2]
            ]));
        }
        const orientationChange = quatMultiply(animated, quatInverse(rest));
        const viewRotation = quatInverse(orientationChange);
        return {
            orientationChange,
            viewRotation,
            restRotation: rest,
            animatedRotation: animated
        };
    }

    function cameraPosition(sample) {
        if (!sample || !sample.position) return null;
        const position = sample.position;
        const scale = VIEW_SCALE / UNITS_PER_BLOCK;
        return {
            model: position.slice(),
            blocks: [position[0] * scale, position[1] * scale, position[2] * scale]
        };
    }

    function clipKind(name) {
        const value = String(name || '').toLowerCase();
        if (value.includes('reload')) return 'reload';
        if (/(fire|shot|shoot|melee)/.test(value)) return 'action';
        if (/(inspect|draw|holster|equip)/.test(value)) return 'action';
        if (/(idle|aim|walk|run|sprint)/.test(value)) return 'ads';
        return 'other';
    }

    ARGWO.adsMath = Object.freeze({
        BASE_BONE,
        ADS_OFFSET_BONE,
        CAMERA_BONE,
        DEFAULT_VIEW_BONE,
        AIMING_VIEW_BONE,
        UNITS_PER_BLOCK,
        VIEW_SCALE,
        clamp01,
        retention,
        rotationRetention,
        positionRetention,
        correctValue,
        correctVector,
        correctSample,
        sameVector,
        applyConstraint,
        quatMultiply,
        quatNormalize,
        quatInverse,
        quatFromEulerZYX,
        quatRotate,
        quatSlerp,
        anchorPlacement,
        blendPlacements,
        cameraOrientation,
        cameraPosition,
        clipKind
    });
})(typeof globalThis !== 'undefined' ? globalThis : this);

// ---- src/ads/workspace.js ----
/*
 * Stage B: the ARG ADS workspace.
 *
 * A genuine Blockbench Mode, registered alongside Edit/Paint/Display/Animate. It does not reparent
 * or rewrite the project model: the workspace hides the original model, clones it, applies the
 * authored + animated + ADS-corrected pose to the clone's bone objects, and removes the clone on
 * exit. The original model, animation data, display settings and camera are restored.
 *
 * The ADS mathematics lives in src/ads/constraint.js and is ported from the actual Java sources.
 */
(function (global) {
    'use strict';

    const ARGWO = global.ARGWO = global.ARGWO || {};
    const RAD = Math.PI / 180;

    function cloneSample(sample) {
        if (!sample) return null;
        return {
            rotation: sample.rotation ? sample.rotation.slice() : null,
            position: sample.position ? sample.position.slice() : null,
            scale: sample.scale ? sample.scale.slice() : null
        };
    }

    function create(runtime) {
        const math = ARGWO.adsMath;

        const state = {
            active: false,
            mode: null,
            tool: null,
            listeners: [],
            progress: 0,
            animationUuid: '',
            poseMode: 'animation',
            time: 0,
            retentionSource: 'auto',
            lockedRetention: null,
            lastAdsRetention: null,
            lastReloadRetention: null,
            cameraEnabled: true,
            cameraRetentionMode: 'ads_offset',
            cameraModifier: 0.5,
            snapshot: null,
            root: null,
            clone: null,
            groupByUuid: {},
            groupByName: {},
            duplicateNames: [],
            sample: null,
            corrected: null,
            report: null,
            warnings: [],
            lastMessage: '',
            lastTone: 'neutral',
            framing: null,
            projectUuid: null,
            playing: false,
            playbackLastMillis: 0,
            playbackUiLastMillis: 0,
            linkedCameraActive: false,
            linkedCameraName: ''
        };

        function log(message, tone) {
            state.lastMessage = message || '';
            state.lastTone = tone || 'neutral';
            if (tone === 'bad' && global.Blockbench && global.Blockbench.showQuickMessage) {
                global.Blockbench.showQuickMessage(message, 2500);
            }
        }

        function refresh() {
            if (runtime && runtime.refresh) runtime.refresh();
        }

        function selectedAnimation() {
            if (state.poseMode === 'rest' || !state.animationUuid) return null;
            return (global.Animation && global.Animation.all || [])
                .find(animation => animation.uuid === state.animationUuid) || null;
        }

        /**
         * The Cameras-plugin camera linked to the active preview, if any.
         *
         * The plugin owns the link and its updatePreviewCamera() implementation; this workspace only
         * asks it to apply the camera instead of replacing the linked view with its own framing.
         */
        function linkedCamera() {
            const cameras = global.CameraElement;
            const preview = global.Preview && global.Preview.selected;
            const list = cameras && cameras.all;
            if (!list || typeof list.find !== 'function' || !preview) return null;
            return list.find(camera => camera
                && camera.linked_preview !== undefined && camera.linked_preview !== ''
                && String(camera.linked_preview) === String(preview.id)) || null;
        }

        function cameraLinkInfo() {
            const cameras = global.CameraElement;
            const list = cameras && cameras.all;
            const camera = linkedCamera();
            return {
                available: Boolean(list && typeof list.find === 'function'),
                linked: Boolean(camera),
                name: camera && camera.name ? camera.name : ''
            };
        }

        function nowMillis() {
            return global.performance && typeof global.performance.now === 'function'
                ? global.performance.now() : Date.now();
        }

        function groupList() {
            return (global.Group && global.Group.all) || [];
        }

        function rebuildGroups() {
            state.groupByUuid = {};
            state.groupByName = {};
            state.duplicateNames = [];
            groupList().forEach(group => {
                state.groupByUuid[group.uuid] = group;
                if (state.groupByName[group.name]) {
                    if (!state.duplicateNames.includes(group.name)) state.duplicateNames.push(group.name);
                } else {
                    state.groupByName[group.name] = group;
                }
            });
        }

        function chainTo(name) {
            const chain = [];
            let current = state.groupByName[name] || null;
            const visited = new Set();
            while (current && !visited.has(current.name)) {
                visited.add(current.name);
                chain.push(current);
                current = current.parent && current.parent !== 'root' && current.parent.type === 'group'
                    ? current.parent : null;
            }
            chain.reverse();
            return chain;
        }

        function chainData(chain) {
            return chain.map(group => ({
                name: group.name,
                origin: (group.origin || [0, 0, 0]).slice(),
                rotation: (group.rotation || [0, 0, 0]).slice()
            }));
        }

        function sampleChannel(animator, channel, issues) {
            try {
                const value = animator.interpolate(channel);
                if (!Array.isArray(value) || value.length < 3) return null;
                return [0, 1, 2].map(axis => {
                    const number = Number(value[axis]);
                    return Number.isFinite(number) ? number : 0;
                });
            } catch (error) {
                issues.push('Could not sample ' + channel + ' of ' + (animator.name || 'a bone') + ': '
                    + (error && error.message || error));
                return null;
            }
        }

        /* Samples one animation with Blockbench's own animator interpolation. */
        function sampleAnimation(animation, time) {
            const issues = [];
            const bones = {};
            if (!animation) {
                return { name: '(rest pose)', time: 0, bones, issues };
            }
            if (typeof global.BoneAnimator !== 'function') {
                issues.push('Blockbench animation APIs are unavailable.');
                return { name: animation.name, time: 0, bones, issues };
            }
            const length = Math.max(0, Number(animation.length) || 0);
            const sampleTime = Math.max(0, Math.min(length, Number(time) || 0));
            const previousTimelineTime = global.Timeline ? global.Timeline.time : undefined;
            const previousContext = global.Animator && global.Animator.MolangParser
                ? global.Animator.MolangParser.context.animation : undefined;
            try {
                if (global.Timeline) global.Timeline.time = sampleTime;
                if (global.Animator && global.Animator.MolangParser) {
                    global.Animator.MolangParser.context.animation = animation;
                }
                const animators = animation.animators || {};
                for (const key of Object.keys(animators)) {
                    const animator = animators[key];
                    if (!(animator instanceof global.BoneAnimator)) continue;
                    const name = animator.name;
                    const group = typeof animator.getGroup === 'function' ? animator.getGroup() : null;
                    if (!name || !group) {
                        issues.push('Animation channel "' + (name || key) + '" has no matching bone in this project.');
                        continue;
                    }
                    if (bones[name]) {
                        issues.push('Bone "' + name + '" is animated by more than one animator; the first sample is used.');
                        continue;
                    }
                    const rotation = sampleChannel(animator, 'rotation', issues);
                    const position = sampleChannel(animator, 'position', issues);
                    const scale = sampleChannel(animator, 'scale', issues);
                    if (rotation || position || scale) {
                        bones[name] = { rotation, position, scale };
                    }
                }
            } finally {
                if (global.Timeline && previousTimelineTime !== undefined) {
                    global.Timeline.time = previousTimelineTime;
                }
                if (global.Animator && global.Animator.MolangParser) {
                    global.Animator.MolangParser.context.animation = previousContext;
                }
            }
            return { name: animation.name, time: sampleTime, bones, issues };
        }


        function captureRetentionHistory(sample) {
            const animation = selectedAnimation();
            const kind = animation ? math.clipKind(animation.name) : 'other';
            const offset = sample && sample.bones && sample.bones[math.ADS_OFFSET_BONE];
            if (!offset) return;
            if (kind === 'reload') {
                state.lastReloadRetention = cloneSample(offset);
            } else if (kind === 'ads' || kind === 'other') {
                // ViewController captures the last real ADS pose while aiming and no action owns playback.
                state.lastAdsRetention = cloneSample(offset);
            }
        }

        function effectiveOffset(sample) {
            const animation = selectedAnimation();
            const kind = animation ? math.clipKind(animation.name) : 'other';
            const current = sample && sample.bones && sample.bones[math.ADS_OFFSET_BONE] || null;
            if (state.retentionSource === 'locked') return state.lockedRetention;
            if (state.retentionSource === 'clip') return current;
            if (kind === 'reload') {
                // A reload owns its authored ads_offset; the idle fallback must never replace it.
                return current;
            }
            if (kind === 'action' && !current) return state.lastAdsRetention;
            return current;
        }

        function findCloneBone(group) {
            if (!state.clone) return null;
            return state.clone.getObjectByName(group.uuid) || null;
        }

        function resetCloneBones() {
            if (!state.clone) return;
            groupList().forEach(group => {
                const mesh = findCloneBone(group);
                if (!mesh) return;
                const parent = group.parent && group.parent !== 'root' && group.parent.type === 'group'
                    ? group.parent : null;
                const origin = group.origin || [0, 0, 0];
                mesh.position.set(
                    origin[0] - (parent ? (parent.origin || [0, 0, 0])[0] : 0),
                    origin[1] - (parent ? (parent.origin || [0, 0, 0])[1] : 0),
                    origin[2] - (parent ? (parent.origin || [0, 0, 0])[2] : 0)
                );
                mesh.rotation.order = (global.Format && global.Format.euler_order) || 'ZYX';
                const rotation = group.rotation || [0, 0, 0];
                mesh.rotation.set(rotation[0] * RAD, rotation[1] * RAD, rotation[2] * RAD);
                mesh.scale.set(1, 1, 1);
                mesh.visible = group.visibility !== false;
            });
        }

        function applyPoseToClone(pose) {
            if (!state.clone || !pose) return;
            groupList().forEach(group => {
                const sample = pose.bones[group.name];
                // AnimatedBoneTransform.poseFor explicitly refuses the camera; it is a camera target.
                if (!sample || group.name === math.CAMERA_BONE) return;
                const mesh = findCloneBone(group);
                if (!mesh) return;
                if (sample.position) {
                    mesh.position.x += sample.position[0];
                    mesh.position.y += sample.position[1];
                    mesh.position.z += sample.position[2];
                }
                if (sample.rotation) {
                    mesh.rotation.x += sample.rotation[0] * RAD;
                    mesh.rotation.y += sample.rotation[1] * RAD;
                    mesh.rotation.z += sample.rotation[2] * RAD;
                }
                if (sample.scale) {
                    mesh.scale.x *= sample.scale[0];
                    mesh.scale.y *= sample.scale[1];
                    mesh.scale.z *= sample.scale[2];
                }
            });
            state.clone.updateMatrixWorld(true);
        }


        function anchorReport(name) {
            const chain = chainTo(name);
            const data = chainData(chain);
            const placement = math.anchorPlacement(data);
            return {
                name,
                exists: chain.length > 0,
                loaded: placement.loaded,
                chain: data,
                pivot: placement.pivot,
                orientation: placement.rotation,
                rotationDegrees: data.length ? data[data.length - 1].rotation : [0, 0, 0],
                placement
            };
        }

        function computePlacements() {
            const hip = anchorReport(math.DEFAULT_VIEW_BONE);
            const aiming = anchorReport(math.AIMING_VIEW_BONE);
            const usableHip = hip.exists ? hip.placement : math.anchorPlacement([]);
            // AimAllowance refuses ADS without aiming_view. Keep the hip placement in that case and
            // report the reason instead of inventing an aiming anchor.
            const usableAiming = aiming.exists ? aiming.placement : usableHip;
            return {
                hip,
                aiming,
                blended: math.blendPlacements(usableHip, usableAiming, state.progress),
                aimingUsable: aiming.exists
            };
        }

        function setRootPlacement(placement) {
            if (!state.root || !placement) return;
            state.root.position.set(placement.translation[0], placement.translation[1], placement.translation[2]);
            state.root.quaternion.set(placement.quaternion[0], placement.quaternion[1],
                placement.quaternion[2], placement.quaternion[3]);
            state.root.scale.setScalar(placement.scale);
            state.root.updateMatrixWorld(true);
        }

        function applyPreviewInternal() {
            if (!state.active || !state.clone) return;
            const reportWarnings = [];
            const groups = state.groupByName;
            const modelInfo = {
                hasBase: Boolean(groups[math.BASE_BONE]),
                hasAdsOffset: Boolean(groups[math.ADS_OFFSET_BONE]),
                adsOffsetAuthoredRotation: groups[math.ADS_OFFSET_BONE]
                    ? (groups[math.ADS_OFFSET_BONE].rotation || [0, 0, 0]).slice() : [0, 0, 0]
            };
            const cameraChain = chainData(chainTo(math.CAMERA_BONE));
            const cameraPresent = cameraChain.length > 0;
            const offset = effectiveOffset(state.sample);
            const corrected = math.applyConstraint(state.sample, modelInfo, {
                progress: state.progress,
                cameraEnabled: state.cameraEnabled && cameraPresent,
                cameraRetention: state.cameraRetentionMode === 'modifier'
                    ? state.cameraModifier : 'ads_offset',
                offsetOverride: offset
            });
            state.corrected = corrected;

            resetCloneBones();
            applyPoseToClone(corrected);

            const placements = computePlacements();
            setRootPlacement(placements.blended);
            state.placement = placements;

            const cameraRaw = state.sample.bones[math.CAMERA_BONE] || null;
            const cameraSample = corrected.bones[math.CAMERA_BONE] || null;
            const cameraOrientation = cameraPresent
                ? math.cameraOrientation(cameraChain, corrected)
                : null;
            const cameraPosition = cameraSample ? math.cameraPosition(cameraSample) : null;


            if (state.duplicateNames.length) {
                reportWarnings.push('Duplicate bone names: ' + state.duplicateNames.join(', ')
                    + '. Animation channels resolve to the first matching bone.');
            }
            if (!modelInfo.hasBase) reportWarnings.push('Missing "base" bone: the ADS constraint cannot correct the weapon root.');
            if (!modelInfo.hasAdsOffset) reportWarnings.push('Missing "ads_offset" bone: the ADS constraint has no retention control; the base pose is not corrected.');
            if (!placements.hip.exists) reportWarnings.push('Missing "default_view" bone: hip placement falls back to the model origin.');
            if (!placements.aiming.exists) reportWarnings.push('Missing "aiming_view" bone: the mod refuses ADS; the preview keeps the hip placement.');
            if (state.cameraEnabled && !cameraPresent) reportWarnings.push('Camera correction is enabled but the model has no "camera" bone.');
            if (cameraRaw && cameraRaw.scale) {
                reportWarnings.push('The camera bone animates scale. Minecraft cannot scale the camera, so only rotation and position are inspected.');
            }
            if (state.sample && state.sample.issues) {
                state.sample.issues.forEach(issue => {
                    if (!reportWarnings.includes(issue)) reportWarnings.push(issue);
                });
            }
            if (!state.sample || Object.keys(state.sample.bones).length === 0) {
                reportWarnings.push('No animation channel is sampled (rest pose). The ADS constraint only corrects animated channels, so the authored pose is shown.');
            }
            if (state.retentionSource === 'locked' && !state.lockedRetention) {
                reportWarnings.push('Retention is locked but no reload retention has been captured.');
            }
            state.warnings = reportWarnings;

            const animation = selectedAnimation();
            const kind = animation ? math.clipKind(animation.name) : 'other';
            const baseSample = state.sample.bones[math.BASE_BONE] || null;
            const offsetSample = state.sample.bones[math.ADS_OFFSET_BONE] || null;
            state.report = {
                active: state.active,
                projectName: global.Project ? global.Project.name : '',
                progress: state.progress,
                progressPercent: Math.round(state.progress * 1000) / 10,
                animation: animation ? {
                    uuid: animation.uuid,
                    name: animation.name,
                    kind,
                    length: Math.max(0, Number(animation.length) || 0),
                    time: state.sample.time,
                    loop: animation.loop
                } : {
                    uuid: '',
                    name: '(rest pose)',
                    kind: 'rest',
                    length: 0,
                    time: 0,
                    loop: 'once'
                },
                retentionSource: state.retentionSource,
                retentionRotation: corrected.rotationRetention.slice(),
                retentionPosition: corrected.positionRetention.slice(),
                adsOffsetAuthoredRotation: modelInfo.adsOffsetAuthoredRotation.slice(),
                offsetSample: offsetSample ? cloneSample(offsetSample) : null,
                effectiveOffset: offset ? cloneSample(offset) : null,
                lockedRetention: state.lockedRetention ? cloneSample(state.lockedRetention) : null,
                base: {
                    present: modelInfo.hasBase,
                    authoredRotation: modelInfo.hasBase
                        ? (groups[math.BASE_BONE].rotation || [0, 0, 0]).slice() : null,
                    animated: baseSample ? cloneSample(baseSample) : null,
                    corrected: corrected.bones[math.BASE_BONE]
                        ? cloneSample(corrected.bones[math.BASE_BONE]) : null,
                    changed: corrected.baseChanged
                },
                adsOffset: {
                    present: modelInfo.hasAdsOffset,
                    authoredRotation: modelInfo.hasAdsOffset
                        ? (groups[math.ADS_OFFSET_BONE].rotation || [0, 0, 0]).slice() : null,
                    animated: offsetSample ? cloneSample(offsetSample) : null,
                    effective: offset ? cloneSample(offset) : null
                },
                camera: {
                    present: cameraPresent,
                    enabled: state.cameraEnabled && cameraPresent,
                    retentionMode: state.cameraRetentionMode,
                    modifier: state.cameraModifier,
                    retention: corrected.cameraRetention,
                    animated: cameraRaw ? cloneSample(cameraRaw) : null,
                    corrected: cameraSample ? cloneSample(cameraSample) : null,
                    orientation: cameraOrientation,
                    position: cameraPosition
                },
                placement: {
                    defaultView: {
                        exists: placements.hip.exists,
                        loaded: placements.hip.loaded,
                        pivot: placements.hip.pivot,
                        orientation: placements.hip.orientation,
                        rotationDegrees: placements.hip.rotationDegrees
                    },
                    aimingView: {
                        exists: placements.aiming.exists,
                        loaded: placements.aiming.loaded,
                        pivot: placements.aiming.pivot,
                        orientation: placements.aiming.orientation,
                        rotationDegrees: placements.aiming.rotationDegrees
                    },
                    blended: placements.blended,
                    scale: placements.blended ? placements.blended.scale : math.VIEW_SCALE
                },
                warnings: reportWarnings.slice()
            };
        }


        /* ---------- scene, camera and lifecycle ---------- */

        function saveSnapshot() {
            const preview = global.Preview && global.Preview.selected;
            const model = global.Project && global.Project.model_3d;
            const camera = preview && preview.camera;
            state.snapshot = {
                model: model || null,
                preview: preview || null,
                modelVisible: model ? model.visible : true,
                showGizmos: global.Canvas ? global.Canvas.show_gizmos : true,
                gridVisible: global.three_grid ? global.three_grid.visible : true,
                groundVisible: global.Canvas && global.Canvas.ground_plane
                    ? global.Canvas.ground_plane.visible : true,
                camera: camera ? {
                    isOrtho: Boolean(preview.isOrtho),
                    position: camera.position.toArray(),
                    quaternion: camera.quaternion.toArray(),
                    zoom: camera.zoom,
                    target: preview.controls && preview.controls.target
                        ? preview.controls.target.toArray() : [0, 0, 0]
                } : null
            };
        }

        function restoreSnapshot() {
            const snapshot = state.snapshot;
            if (!snapshot) return;
            const model = snapshot.model || (global.Project && global.Project.model_3d);
            if (model) model.visible = snapshot.modelVisible;
            if (global.Canvas) {
                global.Canvas.show_gizmos = snapshot.showGizmos;
                if (global.Canvas.ground_plane) global.Canvas.ground_plane.visible = snapshot.groundVisible;
            }
            if (global.three_grid) global.three_grid.visible = snapshot.gridVisible;
            const preview = snapshot.preview || (global.Preview && global.Preview.selected);
            if (preview && snapshot.camera) {
                try {
                    if (preview.setProjectionMode && Boolean(preview.isOrtho) !== snapshot.camera.isOrtho) {
                        preview.setProjectionMode(snapshot.camera.isOrtho);
                    }
                    preview.camera.position.fromArray(snapshot.camera.position);
                    preview.camera.quaternion.fromArray(snapshot.camera.quaternion);
                    preview.camera.zoom = snapshot.camera.zoom;
                    if (preview.controls && preview.controls.target) {
                        preview.controls.target.fromArray(snapshot.camera.target);
                    }
                    if (preview.controls) preview.controls.unlinked = Boolean(linkedCamera());
                    if (preview.camera.updateProjectionMatrix) preview.camera.updateProjectionMatrix();
                    if (preview.controls && preview.controls.update) preview.controls.update();
                } catch (ignored) { /* preview is closing */ }
            }
            state.snapshot = null;
        }

        function applyPreview() {
            try {
                applyPreviewInternal();
            } catch (error) {
                state.report = null;
                state.warnings = ['Could not build the ARG ADS preview: '
                    + (error && error.message || error)];
                log(state.warnings[0], 'bad');
            }
        }

        function frameCamera() {
            try {
                frameCameraInternal();
            } catch (error) {
                log('Could not frame the ARG ADS preview: ' + (error && error.message || error), 'neutral');
            }
        }

        /**
         * Applies the Cameras-plugin link, or returns to the normal ADS framing when the link is
         * removed. Called for every rendered frame so camera transforms and link changes take effect
         * immediately while the workspace is open.
         *
         * @return {boolean} whether a linked camera now drives the preview
         */
        function syncLinkedCamera() {
            const camera = linkedCamera();
            if (camera) {
                state.linkedCameraActive = true;
                state.linkedCameraName = camera.name || 'Camera';
                try {
                    if (typeof camera.updatePreviewCamera === 'function') camera.updatePreviewCamera();
                } catch (error) {
                    log('The linked camera could not update the preview: '
                        + (error && error.message || error), 'bad');
                }
                return true;
            }
            state.linkedCameraName = '';
            if (state.linkedCameraActive) {
                // The user disabled Link Camera to Preview while ADS was open: restore the normal
                // weapon framing instead of leaving the preview at the camera's last position.
                state.linkedCameraActive = false;
                const preview = global.Preview && global.Preview.selected;
                if (preview && preview.controls) preview.controls.unlinked = false;
                frameCamera();
            }
            return false;
        }

        function removeRoot() {
            if (state.root && state.root.parent) {
                state.root.parent.remove(state.root);
            }
            state.root = null;
            state.clone = null;
        }

        function frameCameraInternal() {
            if (!state.root || !global.THREE || !global.Preview || !global.Preview.selected) return;
            const placements = state.placement || computePlacements();
            const box = new global.THREE.Box3();
            [placements.hip.placement, placements.aiming.placement].forEach(placement => {
                setRootPlacement(placement);
                box.union(new global.THREE.Box3().setFromObject(state.root));
            });
            setRootPlacement(placements.blended);
            if (box.isEmpty()) return;
            const center = box.getCenter(new global.THREE.Vector3());
            const size = box.getSize(new global.THREE.Vector3());
            const extent = Math.max(size.x, size.y, size.z, 12);
            const position = [
                center.x + Math.max(size.x * 0.25, 3),
                center.y + Math.max(size.y * 0.35, 4),
                center.z + extent * 1.25
            ];
            try {
                global.Preview.selected.loadAnglePreset({
                    position,
                    target: [center.x, center.y, center.z],
                    projection: 'perspective',
                    zoom: 1
                });
            } catch (ignored) { /* preview camera unavailable */ }
        }

        function resample() {
            const animation = selectedAnimation();
            state.sample = sampleAnimation(animation, state.time);
            captureRetentionHistory(state.sample);
            const length = animation ? Math.max(0, Number(animation.length) || 0) : 0;
            if (state.time > length) state.time = length;
        }

        function buildScene() {
            removeRoot();
            const project = global.Project;
            const model = project && project.model_3d;
            if (!model || !global.THREE || !global.Canvas || !global.Canvas.scene) {
                state.report = null;
                state.warnings = ['This project has no Blockbench 3D model to preview.'];
                return false;
            }
            const THREE = global.THREE;
            const staleRoot = global.Canvas.scene.getObjectByName('arg_ads_preview_root');
            if (staleRoot && staleRoot.parent) staleRoot.parent.remove(staleRoot);
            state.root = new THREE.Group();
            state.root.name = 'arg_ads_preview_root';
            state.clone = model.clone(true);
            state.clone.name = 'arg_ads_preview_model';
            state.clone.position.set(0, 0, 0);
            state.clone.rotation.set(0, 0, 0);
            state.clone.scale.set(1, 1, 1);
            state.clone.visible = true;
            state.root.add(state.clone);
            global.Canvas.scene.add(state.root);

            rebuildGroups();
            resetCloneBones();
            resample();
            applyPreview();
            if (!syncLinkedCamera()) {
                const preview = global.Preview && global.Preview.selected;
                if (preview && preview.controls) preview.controls.unlinked = false;
                frameCamera();
            }
            return true;
        }


        function enter() {
            if (state.active) return true;
            if (!ARGWO.argProject || !ARGWO.argProject.isArgProject(global.Project)
                || !global.Format || global.Format.id !== 'bedrock') {
                log('ARG ADS requires an ARG Weaponry Bedrock Entity project.', 'bad');
                return false;
            }
            state.active = true;
            state.playing = false;
            state.linkedCameraActive = false;
            state.linkedCameraName = '';
            state.playbackLastMillis = 0;
            state.playbackUiLastMillis = 0;
            if (ARGWO.argProject) ARGWO.argProject.mark(global.Project);
            saveSnapshot();
            const projectUuid = global.Project.uuid || global.Project.name || '';
            if (state.projectUuid !== projectUuid) {
                // Retention and clip state belong to one project; never leak them into another tab.
                state.projectUuid = projectUuid;
                state.animationUuid = '';
                state.poseMode = 'animation';
                state.time = 0;
                state.retentionSource = 'auto';
                state.lockedRetention = null;
                state.lastAdsRetention = null;
                state.lastReloadRetention = null;
            }
            const model = global.Project.model_3d;
            if (model) model.visible = false;
            if (global.Canvas) global.Canvas.show_gizmos = false;
            if (global.three_grid) global.three_grid.visible = false;
            if (global.Canvas && global.Canvas.ground_plane) global.Canvas.ground_plane.visible = false;

            if (state.poseMode !== 'rest' && !state.animationUuid) {
                const animations = global.Animation && global.Animation.all || [];
                const idle = animations.find(animation => /idle/i.test(animation.name)) || animations[0];
                state.animationUuid = idle ? idle.uuid : '';
                state.poseMode = idle ? 'animation' : 'rest';
                state.time = 0;
            }
            let built = false;
            try {
                built = buildScene();
            } catch (error) {
                state.warnings = ['Could not build the ARG ADS preview: '
                    + (error && error.message || error)];
                log(state.warnings[0], 'bad');
            }
            if (runtime && runtime.openAdsPanel) runtime.openAdsPanel();
            log(built
                ? 'ARG ADS preview active. The original model is hidden; the preview clone is temporary.'
                : 'ARG ADS opened, but there is no 3D model to preview.',
                built ? 'good' : 'bad');
            refresh();
            return built;
        }

        function leave() {
            if (!state.active) return;
            removeRoot();
            restoreSnapshot();
            state.active = false;
            state.playing = false;
            state.linkedCameraActive = false;
            state.linkedCameraName = '';
            state.playbackLastMillis = 0;
            state.playbackUiLastMillis = 0;
            state.sample = null;
            state.corrected = null;
            state.placement = null;
            state.report = null;
            state.warnings = [];
            refresh();
        }

        function onProjectChanged() {
            const project = global.Project;
            const isArg = Boolean(ARGWO.argProject && ARGWO.argProject.isArgProject(project));
            if (!state.active) {
                // If a non-ARG tab is selected while this mode was somehow active, return to Edit.
                if (!isArg && global.Modes && global.Modes[ARGWO.ADS_MODE_ID]
                    && global.Modes.options && global.Modes.options.edit) {
                    try { global.Modes.options.edit.select(); } catch (ignored) { /* no project */ }
                }
                return;
            }
            // ARG ADS belongs to one project. Restore that project's scene before the next tab takes
            // over, then hand control back to the native Edit mode for the newly selected project.
            try { leave(); } catch (error) { state.active = false; }
            if (global.Modes && global.Modes.options && global.Modes.options.edit) {
                try { global.Modes.options.edit.select(); } catch (ignored) { /* no project */ }
            }
        }

        function onModelEdited() {
            if (state.active) refreshPreview();
        }

        /**
         * Per-frame ADS hook: keeps a Cameras-plugin link live and advances preview playback.
         * Blockbench dispatches render_frame once for every rendered frame.
         */
        function onRenderFrame() {
            if (!state.active) return;
            syncLinkedCamera();
            advancePlayback();
        }

        function register() {
            if (state.mode || typeof global.Mode !== 'function') return;
            if (typeof global.Tool === 'function') {
                state.tool = new global.Tool(ARGWO.ADS_TOOL_ID, {
                    name: 'ARG ADS Inspect',
                    description: 'Read-only inspection tool for the ARG ADS preview.',
                    icon: ARGWO.ADS_ICON,
                    category: 'navigate',
                    modes: [ARGWO.ADS_MODE_ID],
                    selectElements: false,
                    cursor: 'default'
                });
            }
            state.mode = new global.Mode(ARGWO.ADS_MODE_ID, {
                name: 'ARG ADS',
                icon: ARGWO.ADS_ICON,
                category: 'navigate',
                selectElements: false,
                hidden_node_types: ['cube', 'mesh', 'texture_mesh'],
                default_tool: state.tool ? ARGWO.ADS_TOOL_ID : undefined,
                condition: () => Boolean(ARGWO.argProject
                    && ARGWO.argProject.isArgProject(global.Project)
                    && global.Project && global.Format && global.Format.id === 'bedrock'),
                onSelect: () => enter(),
                onUnselect: () => leave()
            });
            if (global.Blockbench && global.Blockbench.on) {
                state.listeners.push(global.Blockbench.on('select_project new_project close_project', onProjectChanged));
                state.listeners.push(global.Blockbench.on('finish_edit undo redo', onModelEdited));
                state.listeners.push(global.Blockbench.on('render_frame', onRenderFrame));
            }
            refresh();
        }

        function dispose() {
            if (state.active) {
                try { leave(); } catch (error) { state.active = false; }
            }
            state.listeners.forEach(handle => {
                try { handle.delete(); } catch (ignored) { /* already removed */ }
            });
            state.listeners = [];
            if (state.mode) {
                try {
                    if (global.Modes && global.Modes.options && global.Modes.options.edit
                        && global.Mode && global.Mode.selected === state.mode) {
                        global.Modes.options.edit.select();
                    }
                } catch (ignored) { /* no project */ }
                try { state.mode.delete(); } catch (ignored) { /* already removed */ }
                state.mode = null;
            }
            if (state.tool) {
                try { state.tool.delete(); } catch (ignored) { /* already removed */ }
                state.tool = null;
            }
        }


        function applyAndRefresh() {
            if (state.active) applyPreview();
            refresh();
        }

        function setProgress(value) {
            state.progress = math.clamp01(value);
            applyAndRefresh();
        }

        function setTime(value) {
            const animation = selectedAnimation();
            const length = animation ? Math.max(0, Number(animation.length) || 0) : 0;
            // Manual scrubbing takes control away from playback; the Play button resumes from here.
            state.playing = false;
            state.time = Math.max(0, Math.min(length, Number(value) || 0));
            if (animation) {
                resample();
                applyAndRefresh();
            } else {
                refresh();
            }
        }

        /**
         * Starts or pauses preview playback. Playback uses Blockbench's native animation sampling in
         * resample()/sampleAnimation(); no keyframes or project data are modified.
         */
        function setPlaying(value) {
            const animation = selectedAnimation();
            if (!animation) {
                state.playing = false;
                log('Select an animation before starting playback.', 'neutral');
                refresh();
                return;
            }
            const length = Math.max(0, Number(animation.length) || 0);
            if (value && state.time >= length && length > 0) {
                state.time = 0;
            }
            state.playing = Boolean(value) && length > 0;
            state.playbackLastMillis = nowMillis();
            state.playbackUiLastMillis = 0;
            if (state.active) {
                resample();
                applyAndRefresh();
            } else {
                refresh();
            }
        }

        function togglePlayback() {
            setPlaying(!state.playing);
        }

        function restartPlayback() {
            const animation = selectedAnimation();
            if (!animation) return;
            state.time = 0;
            state.playing = true;
            state.playbackLastMillis = nowMillis();
            state.playbackUiLastMillis = 0;
            if (state.active) {
                resample();
                applyAndRefresh();
            } else {
                refresh();
            }
        }

        /** Advances playback by the real elapsed time, honoring the clip's Blockbench loop mode. */
        function advancePlayback() {
            if (!state.active || !state.playing) return;
            const animation = selectedAnimation();
            if (!animation) {
                state.playing = false;
                refresh();
                return;
            }
            const length = Math.max(0, Number(animation.length) || 0);
            if (!(length > 0)) {
                state.playing = false;
                refresh();
                return;
            }
            const now = nowMillis();
            const delta = Math.min(0.1, Math.max(0, (now - state.playbackLastMillis) / 1000));
            state.playbackLastMillis = now;
            state.time += delta;
            if (animation.loop === 'loop') {
                state.time %= length;
            } else if (state.time >= length) {
                state.time = length;
                state.playing = false;
            }
            resample();
            applyPreview();
            if (now - state.playbackUiLastMillis >= 50 || !state.playing) {
                state.playbackUiLastMillis = now;
                refresh();
            }
        }

        function setAnimation(uuid) {
            const animation = uuid
                ? (global.Animation && global.Animation.all || []).find(item => item.uuid === uuid) : null;
            state.animationUuid = animation ? animation.uuid : '';
            state.poseMode = animation ? 'animation' : 'rest';
            state.time = 0;
            state.playing = false;
            state.playbackLastMillis = 0;
            state.playbackUiLastMillis = 0;
            // A new reload must never inherit a previous reload's locked retention.
            if (animation && math.clipKind(animation.name) === 'reload'
                && state.retentionSource === 'locked') {
                state.lockedRetention = null;
                state.retentionSource = 'auto';
            }
            if (state.active) {
                resample();
                applyAndRefresh();
            } else {
                refresh();
            }
        }

        function setRetentionSource(source) {
            state.retentionSource = ['auto', 'clip', 'locked'].includes(source) ? source : 'auto';
            if (state.retentionSource === 'locked' && !state.lockedRetention) {
                log('No reload retention is locked yet.', 'bad');
            }
            if (state.active) applyAndRefresh();
            else refresh();
        }

        function setCameraEnabled(value) {
            state.cameraEnabled = Boolean(value);
            if (state.active) applyAndRefresh();
            else refresh();
        }

        function setCameraRetentionMode(mode) {
            state.cameraRetentionMode = mode === 'modifier' ? 'modifier' : 'ads_offset';
            if (state.active) applyAndRefresh();
            else refresh();
        }

        function setCameraModifier(value) {
            state.cameraModifier = math.clamp01(value);
            if (state.active) applyAndRefresh();
            else refresh();
        }

        function lockReloadRetention() {
            const animation = selectedAnimation();
            const offset = state.sample && state.sample.bones && state.sample.bones[math.ADS_OFFSET_BONE];
            if (!animation || math.clipKind(animation.name) !== 'reload' || !offset) {
                log('Select a reload animation that animates ads_offset before locking its retention.', 'bad');
                return false;
            }
            state.lockedRetention = cloneSample(offset);
            state.retentionSource = 'locked';
            log('Locked the reload-authored ads_offset retention for the return transition preview.', 'good');
            applyAndRefresh();
            return true;
        }

        function clearLockedRetention() {
            state.lockedRetention = null;
            if (state.retentionSource === 'locked') state.retentionSource = 'auto';
            log('Cleared the locked reload retention.', 'neutral');
            applyAndRefresh();
        }

        function resetPreview() {
            state.progress = 0;
            state.time = 0;
            state.playing = false;
            state.playbackLastMillis = 0;
            state.playbackUiLastMillis = 0;
            state.retentionSource = 'auto';
            state.lockedRetention = null;
            state.lastAdsRetention = null;
            state.lastReloadRetention = null;
            state.cameraEnabled = true;
            state.cameraRetentionMode = 'ads_offset';
            state.cameraModifier = 0.5;
            const animations = global.Animation && global.Animation.all || [];
            const idle = animations.find(animation => /idle/i.test(animation.name)) || animations[0];
            state.animationUuid = idle ? idle.uuid : '';
            state.poseMode = idle ? 'animation' : 'rest';
            if (state.active) {
                resample();
                applyAndRefresh();
            } else refresh();
            log('ARG ADS preview reset.', 'neutral');
        }

        function returnToDefaultPose() {
            state.animationUuid = '';
            state.poseMode = 'rest';
            state.time = 0;
            state.playing = false;
            state.playbackLastMillis = 0;
            state.playbackUiLastMillis = 0;
            state.progress = 0;
            state.retentionSource = 'auto';
            if (state.active) {
                resample();
                applyAndRefresh();
            } else refresh();
            log('Showing the authored default pose.', 'neutral');
        }

        function refreshPreview() {
            if (!state.active) {
                refresh();
                return;
            }
            try {
                buildScene();
            } catch (error) {
                state.warnings = ['Could not refresh the ARG ADS preview: '
                    + (error && error.message || error)];
                log(state.warnings[0], 'bad');
            }
            refresh();
        }

        function inspect() {
            const animation = selectedAnimation();
            return {
                active: state.active,
                progress: state.progress,
                animationUuid: state.animationUuid,
                poseMode: state.poseMode,
                time: state.time,
                animationLength: animation ? Math.max(0, Number(animation.length) || 0) : 0,
                playing: state.playing,
                cameraLink: cameraLinkInfo(),
                retentionSource: state.retentionSource,
                hasLockedRetention: Boolean(state.lockedRetention),
                cameraEnabled: state.cameraEnabled,
                cameraRetentionMode: state.cameraRetentionMode,
                cameraModifier: state.cameraModifier,
                modeSelected: Boolean(global.Modes && global.Modes[ARGWO.ADS_MODE_ID]),
                report: state.report,
                warnings: state.warnings.slice(),
                lastMessage: state.lastMessage,
                lastTone: state.lastTone,
                animations: (global.Animation && global.Animation.all || []).map(item => ({
                    uuid: item.uuid,
                    name: item.name,
                    length: Math.max(0, Number(item.length) || 0)
                }))
            };
        }

        return {
            state,
            enter,
            leave,
            open() {
                if (!ARGWO.argProject || !ARGWO.argProject.isArgProject(global.Project)) {
                    log('This is not an ARG Weaponry project.', 'bad');
                    return false;
                }
                if (!global.Modes || !global.Modes.options || !global.Modes.options[ARGWO.ADS_MODE_ID]) {
                    log('ARG ADS mode is unavailable.', 'bad');
                    return false;
                }
                global.Modes.options[ARGWO.ADS_MODE_ID].select();
                if (runtime && runtime.openAdsPanel) runtime.openAdsPanel();
                return true;
            },
            close() {
                if (global.Modes && global.Modes.options && global.Modes.options.edit) {
                    global.Modes.options.edit.select();
                }
            },
            register,
            dispose,
            setProgress,
            setHipFire() { setProgress(0); },
            setAds() { setProgress(1); },
            setTime,
            setAnimation,
            setPlaying,
            togglePlayback,
            restartPlayback,
            setRetentionSource,
            setCameraEnabled,
            setCameraRetentionMode,
            setCameraModifier,
            lockReloadRetention,
            clearLockedRetention,
            resetPreview,
            returnToDefaultPose,
            refreshPreview,
            inspect,
            isActive() { return state.active; }
        };
    }

    ARGWO.createAdsWorkspace = create;
})(typeof globalThis !== 'undefined' ? globalThis : this);

// ---- src/project/newProject.js ----
/*
 * Stage A: the "ARG Animated Model" entry in Blockbench's New Tab.
 *
 * Blockbench creates new projects from ModelFormat instances: the start screen renders every entry in
 * Formats whose show_on_start_screen is not false, and calls entry.new() when the create button is
 * pressed. This module registers a lightweight launcher format. Its new() delegates to the native
 * Bedrock Entity format (newProject('bedrock')), so the created project is a genuine Bedrock project
 * with the native codec, polygon mesh support, animation mode, display mode and Bedrock manager. The
 * launcher format is never assigned to a project and cannot be converted to.
 *
 * A new project starts empty: no bones are created, and the project can be converted into an ARG
 * Animated Model later with "Convert Project to ARG Animated Model".
 */
(function (global) {
    'use strict';

    const ARGWO = global.ARGWO = global.ARGWO || {};
    let format = null;

    function ensureArgStorage(project) {
        if (!project) return;
        if (ARGWO.argProject) {
            ARGWO.argProject.register();
            ARGWO.argProject.mark(project);
        }
        if (ARGWO.displayProjectProperty) {
            ARGWO.displayProjectProperty.register();
            ARGWO.displayProjectProperty.ensure(project);
        }
        if (!project.arg_weaponry_display || typeof project.arg_weaponry_display !== 'object') {
            project.arg_weaponry_display = {};
        }
    }

    function createArgProject(runtime) {
        if (typeof global.newProject !== 'function') {
            global.Blockbench.showMessageBox({
                title: 'ARG Animated Model',
                message: 'This Blockbench build does not expose project creation to plugins.',
                buttons: ['OK'],
                width: 460
            });
            return false;
        }
        if (!global.newProject('bedrock')) return false;

        const project = global.Project;
        if (project) {
            project.name = 'arg_animated_model';
            project.geometry_name = 'arg_weapon';
            ensureArgStorage(project);
            // No bones are created. The old starter created a "base" root, but ARG must not invent
            // geometry: a new project starts empty and the author decides which bones exist. ADS and
            // the compatibility panel report a missing base/ads_offset contract instead of relying on
            // an automatically generated one.
            project.saved = false;
        }

        if (global.Modes && global.Modes.options && global.Modes.options.edit) {
            global.Modes.options.edit.select();
        }
        if (runtime && runtime.displayEditor) runtime.displayEditor.projectChanged(true);
        if (runtime && runtime.openPanel) runtime.openPanel();
        if (runtime && runtime.refresh) runtime.refresh();
        if (global.Blockbench && global.Blockbench.showQuickMessage) {
            const meshy = ARGWO.meshy && ARGWO.meshy.active();
            global.Blockbench.showQuickMessage(meshy
                ? 'Created an ARG Animated Model (Bedrock Entity; Meshy polygon meshes active)'
                : 'Created an ARG Animated Model. Meshy is not enabled; polygon mesh authoring/export is unavailable.', 3200);
        }
        return true;
    }

    /*
     * ARG Animated Model is Bedrock Entity + ARG identity, so it is not a second model format.
     * Blockbench's native Convert Project dialog only knows formats in `Formats` with
     * `can_convert_to`; there is no separate destination API. This existing launcher format is
     * therefore exposed as a destination for projects whose cubes/meshes can survive Bedrock Entity
     * migration. `convertTo()` runs the shared conversion command and lets it perform Blockbench's
     * native format migration for non-Bedrock sources. It never selects the launcher format.
     */
    function installConversionDestination(instance, runtime) {
        if (!instance) return instance;
        try {
            Object.defineProperty(instance, 'can_convert_to', {
                configurable: true,
                enumerable: true,
                get() {
                    return Boolean(ARGWO.projectConversion
                        && ARGWO.projectConversion.nativeDestinationAvailable(global.Project));
                }
            });
        } catch (ignored) {
            // A future Blockbench version may make the field non-configurable; the launcher and the
            // explicit ARG command keep working, but the native entry is then unavailable.
        }
        instance.convertTo = function convertToArgAnimatedModel() {
            return ARGWO.projectConversion
                ? ARGWO.projectConversion.convert(runtime, { skipConfirmation: true })
                : false;
        };
        return instance;
    }

    function register(runtime) {
        if (format) return format;
        if (typeof global.ModelFormat !== 'function') return null;
        if (global.Formats && global.Formats[ARGWO.ARG_FORMAT_ID]) {
            format = installConversionDestination(global.Formats[ARGWO.ARG_FORMAT_ID], runtime);
            return format;
        }
        format = new global.ModelFormat(ARGWO.ARG_FORMAT_ID, {
            name: 'ARG Animated Model',
            description: 'Create or convert a Bedrock Entity weapon project with the ARG project marker and display document. No bones are added; the project stays a native Bedrock Entity project.',
            icon: ARGWO.ADS_ICON,
            category: 'minecraft',
            target: 'Minecraft: Bedrock Edition',
            show_on_start_screen: true,
            show_in_new_list: false,
            format_page: {
                content: [
                    { type: 'h3', text: 'ARG Weaponry Workshop Origins' },
                    {
                        type: 'p',
                        text: 'Creates a native Bedrock Entity project with the persistent ARG project marker and the project-persisted ARG display document. No bones are generated: build the bone hierarchy your weapon needs. Polygon meshes, animations, Bedrock display views and all native Blockbench tools stay available because the project uses the real Bedrock format.'
                    },
                    {
                        type: 'p',
                        text: 'Author base and ads_offset for the ADS contract, default_view and aiming_view for first-person placement, and camera for camera animation. Existing Bedrock projects can be converted from File → Convert Project (ARG Animated Model) or ARG Weaponry → Convert Project to ARG Animated Model. Meshy (plugin id meshy) is optional for ARG core features and required only for polygon mesh authoring/Bedrock poly_mesh export.'
                    }
                ],
                button_text: 'Create ARG Animated Model'
            },
            new() {
                return createArgProject(runtime);
            }
        });
        installConversionDestination(format, runtime);
        // The start screen's Vue instance captured the Formats object before the plugin loaded.
        if (global.StartScreen && global.StartScreen.vue && global.StartScreen.vue.$set) {
            global.StartScreen.vue.$set(global.Formats, ARGWO.ARG_FORMAT_ID, format);
        }
        return format;
    }

    function unregister() {
        if (!format) return;
        const vue = global.StartScreen && global.StartScreen.vue;
        if (vue) {
            if (vue.selected_format_id === ARGWO.ARG_FORMAT_ID) vue.selected_format_id = '';
            if (vue.$delete && global.Formats) vue.$delete(global.Formats, ARGWO.ARG_FORMAT_ID);
        }
        try { format.delete(); } catch (ignored) { /* already removed */ }
        format = null;
    }

    ARGWO.newProjectEntry = Object.freeze({
        register,
        unregister,
        create: createArgProject,
        current() {
            return format;
        }
    });
})(typeof globalThis !== 'undefined' ? globalThis : this);

// ---- src/project/conversion.js ----
/*
 * Explicit conversion of an existing Blockbench project into an ARG Animated Model.
 *
 * An ARG Animated Model is not a second model format: it is a genuine Bedrock Entity project that
 * carries the persistent ARG project marker and the project-scoped ARG display document. A Bedrock
 * Entity source is marked in place (nothing else changes). Bedrock Block, legacy Bedrock Entity and
 * Generic Model sources are migrated through Blockbench's own native Bedrock Entity conversion, then
 * marked; that keeps cubes, polygon meshes, bones, UVs, textures and animations in the normal
 * Blockbench project representation.
 *
 * Generic Model polygon meshes are only safe to migrate when Meshy is active: Blockbench's native
 * formula conversion removes Mesh elements when the target Bedrock format has Format.meshes = false.
 * That case is reported and blocked instead of silently discarding geometry. ARG itself never sets
 * Format.meshes, never edits Mesh elements and never implements a replacement Meshy renderer.
 */
(function (global) {
    'use strict';

    const ARGWO = global.ARGWO = global.ARGWO || {};

    const READY = Object.freeze({
        label: 'Bedrock Entity Model',
        supported: true,
        formatChange: false,
        note: 'Already a Bedrock Entity project. Conversion only adds the ARG project marker and the project display document.'
    });

    const FORMATS = Object.freeze({
        bedrock: READY,
        bedrock_old: Object.freeze({
            label: 'Bedrock Entity Model (legacy codec)',
            supported: true,
            formatChange: true,
            note: 'Migrated to the current Bedrock Entity format by Blockbench itself.'
        }),
        bedrock_block: Object.freeze({
            label: 'Bedrock Block Model',
            supported: true,
            formatChange: true,
            note: 'Migrated to Bedrock Entity by Blockbench; cubes, meshes, bones, UVs and textures are preserved.'
        }),
        free: Object.freeze({
            label: 'Generic Model',
            supported: true,
            formatChange: true,
            note: 'Migrated to Bedrock Entity by Blockbench. Cubes and meshes are preserved when representable; Meshy must be active for Generic Model polygon meshes.'
        }),
        java_block: Object.freeze({
            label: 'Java Block/Item Model',
            supported: false,
            formatChange: true,
            limitation: 'Java block/item models use a different coordinate space, codec and display block. They cannot be preserved by an ARG conversion; use Blockbench\'s Convert Project dialog first.'
        })
    });

    const UNKNOWN = Object.freeze({
        label: 'Unsupported format',
        supported: false,
        formatChange: true,
        limitation: 'Only Bedrock Entity, Bedrock Block, legacy Bedrock Entity and Generic Model projects can be converted without losing data.'
    });

    /** Source formats that can be migrated to Bedrock Entity without an ARG-owned codec. */
    const SUPPORTED_SOURCES = Object.freeze(['bedrock', 'bedrock_old', 'bedrock_block', 'free']);

    /** Element types ARG's Java Bedrock loader renders as weapon geometry. */
    const SUPPORTED_GEOMETRY_TYPES = Object.freeze(['cube', 'mesh']);

    /**
     * Editor-only/plugin metadata elements. These are not weapon geometry and must never be
     * rejected as unsupported geometry or sent to the Minecraft geometry export.
     * `camera` is created by the Cameras plugin (id `cameras`) and carries position, rotation, FOV,
     * aspect ratio, visibility, preview linking and camera-animator data.
     */
    const EDITOR_ONLY_ELEMENT_TYPES = Object.freeze(['camera', 'locator', 'null_object', 'bounding_box']);

    /** Known geometry-like element types that ARG's Bedrock loader cannot render. */
    const UNSUPPORTED_GEOMETRY_TYPES = Object.freeze(['spline', 'billboard', 'armature', 'texture_mesh', 'generated_item_mesh']);

    /** Element types ARG can retain safely in a converted project. */
    const SUPPORTED_ELEMENT_TYPES = Object.freeze([
        ...SUPPORTED_GEOMETRY_TYPES,
        ...EDITOR_ONLY_ELEMENT_TYPES
    ]);

    function isObject(value) {
        return value !== null && typeof value === 'object' && !Array.isArray(value);
    }

    function isPluginInstalled(id) {
        const registry = global.Plugins;
        const plugins = registry && Array.isArray(registry.all) ? registry.all : [];
        return plugins.some(plugin => plugin && plugin.id === id);
    }

    function formatIdOf(project, format) {
        const source = format || (global.Format) || (project && project.format) || null;
        return source && typeof source.id === 'string' ? source.id : '';
    }

    function formatInfo(formatId) {
        return FORMATS[formatId] || UNKNOWN;
    }

    /**
     * Counts the authoring data that a conversion must preserve. Reads Blockbench globals only; every
     * lookup is optional so this module can be used in tests without a running Blockbench.
     */
    function countProject(project) {
        const groups = typeof global.Group !== 'undefined' && Array.isArray(global.Group.all) ? global.Group.all : [];
        const animations = typeof global.Animation !== 'undefined' && Array.isArray(global.Animation.all)
            ? global.Animation.all : [];
        const textures = typeof global.Texture !== 'undefined' && Array.isArray(global.Texture.all) ? global.Texture.all : [];
        const elements = typeof global.Outliner !== 'undefined' && Array.isArray(global.Outliner.elements)
            ? global.Outliner.elements : [];
        const owned = entry => !project || !entry || !entry.project || entry.project === project;
        return {
            bones: groups.filter(owned).length,
            animations: animations.filter(owned).length,
            textures: textures.filter(owned).length,
            elements: elements.filter(owned).length
        };
    }


    /**
     * Counts and reports Meshy-dependent polygon mesh data.
     *
     * <p>Meshy marks the native Bedrock formats with {@code meshes = true} and installs the
     * {@code poly_mesh} codec hooks. ARG never toggles that flag and never edits or removes mesh
     * elements; a Bedrock project that uses Meshy can therefore be marked as an ARG project even
     * when Meshy is unavailable, but polygon mesh display/authoring/export cannot be guaranteed
     * without the Meshy plugin.</p>
     *
     * @param {object} project the active project
     * @returns {{required: boolean, active: boolean, meshCount: number, warning: (string|null)}}
     */
    function meshyInfo(project) {
        const meshy = ARGWO.meshy;
        const meshCount = meshy && typeof meshy.polygonMeshCount === 'function'
            ? meshy.polygonMeshCount(project) : 0;
        const active = Boolean(meshy && typeof meshy.active === 'function' && meshy.active());
        const required = meshCount > 0;
        let warning = null;
        if (required && !active) {
            warning = 'This project contains ' + meshCount + ' polygon mesh' + (meshCount === 1 ? '' : 'es')
                + ' that depend on Meshy. The meshy plugin (id "meshy") is not installed or not enabled. '
                + 'ARG preserves the mesh data and does not delete or flatten it, but polygon mesh display, '
                + 'authoring and Bedrock poly_mesh export need Meshy.';
        }
        return { required, active, meshCount, warning };
    }

    /**
     * Counts the geometry that has to survive a format migration, and the element types the target
     * Bedrock Entity codec cannot represent. Bone-level mixing is reported separately because the ARG
     * Java parser supports cubes and poly meshes on the same bone as well as in separate bones.
     *
     * @param {object} project the active project
     * @returns {{cubes: number, meshes: number, mixed: boolean, byType: object, unsupportedTypes: string[], bonesWithBoth: number}}
     */
    function geometryInfo(project) {
        const elements = project && Array.isArray(project.elements) ? project.elements : [];
        const byType = {};
        for (const element of elements) {
            const type = element && typeof element.type === 'string' ? element.type : 'unknown';
            byType[type] = (byType[type] || 0) + 1;
        }
        const cubes = byType.cube || 0;
        const meshes = byType.mesh || 0;
        const cameras = elements.filter(element => element && element.type === 'camera');
        const unsupportedTypes = Object.keys(byType).filter(type => UNSUPPORTED_GEOMETRY_TYPES.includes(type));
        const unknownTypes = Object.keys(byType).filter(type => !SUPPORTED_ELEMENT_TYPES.includes(type)
            && !UNSUPPORTED_GEOMETRY_TYPES.includes(type));
        let bonesWithBoth = 0;
        const groups = global.Group && Array.isArray(global.Group.all) ? global.Group.all : [];
        for (const group of groups) {
            if (!group || !Array.isArray(group.children)) continue;
            let hasCube = false;
            let hasMesh = false;
            for (const child of group.children) {
                if (!child || !child.type) continue;
                hasCube = hasCube || child.type === 'cube';
                hasMesh = hasMesh || child.type === 'mesh';
            }
            if (hasCube && hasMesh) bonesWithBoth++;
        }
        if (global.ArmatureBone && Array.isArray(global.ArmatureBone.all) && global.ArmatureBone.all.length) {
            unsupportedTypes.push('armature_bone');
        }
        return {
            cubes,
            meshes,
            mixed: cubes > 0 && meshes > 0,
            byType,
            unsupportedTypes,
            unknownTypes,
            editorOnlyTypes: Object.keys(byType).filter(type => EDITOR_ONLY_ELEMENT_TYPES.includes(type)),
            cameras: cameras.map(camera => ({
                uuid: camera.uuid,
                name: camera.name,
                parent: camera.parent && camera.parent.name || null
            })),
            bonesWithBoth
        };
    }

    /**
     * Per-texture properties that Blockbench's Bedrock Entity migration can normalise away. A texture
     * whose UV size differs from its pixel size is rescaled; a non-repeat wrap mode has no Bedrock
     * geometry equivalent. Both are reported rather than silently changed.
     *
     * @returns {{customUvSize: number, customWrapMode: number}}
     */
    function textureFeatureInfo() {
        const textures = global.Texture && Array.isArray(global.Texture.all) ? global.Texture.all : [];
        let customUvSize = 0;
        let customWrapMode = 0;
        for (const texture of textures) {
            if (!texture) continue;
            const width = Number(texture.width);
            const height = Number(texture.height);
            const uvWidth = Number(texture.uv_width);
            const uvHeight = Number(texture.uv_height);
            if (Number.isFinite(width) && Number.isFinite(height)
                && Number.isFinite(uvWidth) && Number.isFinite(uvHeight)
                && (uvWidth !== width || uvHeight !== height)) {
                customUvSize++;
            }
            if (typeof texture.wrap_mode === 'string' && texture.wrap_mode && texture.wrap_mode !== 'repeat') {
                customWrapMode++;
            }
        }
        return { count: textures.length, customUvSize, customWrapMode };
    }

    /**
     * Returns the single texture/metadata block used by the atlas-aware conversion, or null when the
     * project has zero or multiple textures. Texture Stitcher leaves one atlas texture with a UV size
     * that can differ from its pixel dimensions; this snapshot is the source of truth for the
     * pre-migration UV-space normalisation.
     *
     * @param {object} project the active project
     * @returns {object|null}
     */
    function singleTextureInfo(project) {
        const textures = global.Texture && Array.isArray(global.Texture.all) ? global.Texture.all : [];
        if (textures.length !== 1 || !textures[0]) return null;
        const texture = textures[0];
        const format = global.Format || (project && project.format) || null;
        const perTextureUv = Boolean(format && format.per_texture_uv_size);
        const imageWidth = Number(texture.width) || 0;
        const imageHeight = Number(texture.height) || 0;
        const uvWidth = Number(perTextureUv ? texture.uv_width : (project && project.texture_width)) || 0;
        const uvHeight = Number(perTextureUv ? texture.uv_height : (project && project.texture_height)) || 0;
        return {
            texture,
            name: texture.name,
            uuid: texture.uuid,
            imageWidth,
            imageHeight,
            uvWidth,
            uvHeight,
            perTextureUv,
            rawUvWidth: Number(texture.uv_width) || 0,
            rawUvHeight: Number(texture.uv_height) || 0,
            frameCount: Number(texture.frameCount) || 1,
            wrapMode: texture.wrap_mode || '',
            uvSizeMismatch: uvWidth !== imageWidth || uvHeight !== imageHeight
        };
    }

    /**
     * Finds the maximum authored UV coordinate in cubes and meshes. This distinguishes a valid
     * 16-unit Bedrock UV space from a damaged/desynchronised project whose UVs were authored in a
     * 1026-unit atlas space but whose Project.texture_width was reset to 16.
     *
     * @param {object} project the active project
     * @returns {{maxU: number, maxV: number}}
     */
    function uvExtentInfo(project) {
        let maxU = 0;
        let maxV = 0;
        const elements = project && Array.isArray(project.elements) ? project.elements : [];
        for (const element of elements) {
            if (!element) continue;
            if (element.type === 'cube') {
                if (element.box_uv && Array.isArray(element.uv_offset)) {
                    maxU = Math.max(maxU, Number(element.uv_offset[0]) || 0);
                    maxV = Math.max(maxV, Number(element.uv_offset[1]) || 0);
                }
                for (const face of Object.values(element.faces || {})) {
                    const uv = face && face.uv;
                    if (Array.isArray(uv) && uv.length >= 4) {
                        maxU = Math.max(maxU, Number(uv[0]) || 0, Number(uv[2]) || 0);
                        maxV = Math.max(maxV, Number(uv[1]) || 0, Number(uv[3]) || 0);
                    }
                }
            } else if (element.type === 'mesh') {
                for (const face of Object.values(element.faces || {})) {
                    for (const uv of Object.values((face && face.uv) || {})) {
                        if (Array.isArray(uv) && uv.length >= 2) {
                            maxU = Math.max(maxU, Number(uv[0]) || 0);
                            maxV = Math.max(maxV, Number(uv[1]) || 0);
                        }
                    }
                }
            }
        }
        return { maxU, maxV };
    }

    /**
     * Normalises the texture/UV coordinate space before a format migration. Texture Stitcher can
     * produce an atlas whose UV space differs from its pixel dimensions. Bedrock Entity has no
     * per-texture UV size, so the project UV resolution must be made authoritative and, when the
     * atlas image differs from that space, all cube and mesh UVs are scaled with Blockbench's own
     * UVSizeUtil. The texture pixels themselves are never regenerated or overwritten.
     *
     * @param {object} project the active project
     * @returns {object|null} details for the report, or null when there is no single texture
     */
    function normalizeTextureSpace(project) {
        const info = singleTextureInfo(project);
        if (!info) return null;
        const result = {
            name: info.name,
            uuid: info.uuid,
            beforeProject: [Number(project.texture_width) || 0, Number(project.texture_height) || 0],
            beforeUv: [info.uvWidth, info.uvHeight],
            image: [info.imageWidth, info.imageHeight],
            scaled: false,
            repaired: false,
            warning: null
        };
        const projectWidth = Number(project.texture_width) || 0;
        const projectHeight = Number(project.texture_height) || 0;
        const extent = uvExtentInfo(project);
        if (projectWidth > 0 && projectHeight > 0
            && (extent.maxU > projectWidth + 1e-6 || extent.maxV > projectHeight + 1e-6)) {
            const choose = (extentValue, current, candidates) => {
                const valid = candidates.filter(value => Number.isFinite(value) && value > 0
                    && value >= extentValue - 1e-6);
                if (valid.length) return Math.min(...valid);
                const larger = candidates.filter(value => Number.isFinite(value) && value > current);
                return larger.length ? Math.max(...larger) : current;
            };
            const targetWidth = choose(extent.maxU, projectWidth, [info.rawUvWidth, info.imageWidth]);
            const targetHeight = choose(extent.maxV, projectHeight, [info.rawUvHeight, info.imageHeight]);
            if (targetWidth > projectWidth || targetHeight > projectHeight) {
                project.texture_width = targetWidth;
                project.texture_height = targetHeight;
                result.repaired = true;
                result.afterProject = [targetWidth, targetHeight];
                result.afterUv = [info.rawUvWidth, info.rawUvHeight];
                return result;
            }
        }
        if (!info.perTextureUv) {
            // Bedrock Block/legacy Bedrock already use Project.texture_width/height as their UV
            // space. Do not rescale UVs that were authored in that space.
            result.afterProject = result.beforeProject;
            return result;
        }
        if (info.frameCount > 1) {
            // Vertical animation frames make a blind UV rescale unsafe. Keep the authored UV space
            // and report the atlas resolution instead of approximating it.
            if (info.uvSizeMismatch) {
                result.warning = 'Texture "' + info.name + '" is animated and its UV space differs from '
                    + 'its image size; the UV space was preserved but not rescaled. Verify animated UVs '
                    + 'after conversion.';
            }
            if (info.uvWidth > 0 && info.uvHeight > 0
                && (!projectWidth || !projectHeight
                    || extent.maxU > projectWidth + 1e-6 || extent.maxV > projectHeight + 1e-6)) {
                project.texture_width = info.uvWidth;
                project.texture_height = info.uvHeight;
            }
            result.afterProject = [Number(project.texture_width) || 0, Number(project.texture_height) || 0];
            return result;
        }
        const uvFitsTextureSpace = extent.maxU <= info.uvWidth + 1e-6
            && extent.maxV <= info.uvHeight + 1e-6;
        if (info.uvSizeMismatch && uvFitsTextureSpace && global.UVSizeUtil
            && typeof global.UVSizeUtil.adjustProjectResolution === 'function'
            && info.imageWidth > 0 && info.imageHeight > 0 && info.uvWidth > 0 && info.uvHeight > 0) {
            global.UVSizeUtil.adjustProjectResolution(info.imageWidth, info.imageHeight, true);
            result.scaled = true;
            result.afterProject = [info.imageWidth, info.imageHeight];
            result.afterUv = [info.imageWidth, info.imageHeight];
            return result;
        }
        if ((!projectWidth || !projectHeight) && info.uvWidth > 0 && info.uvHeight > 0) {
            project.texture_width = info.uvWidth;
            project.texture_height = info.uvHeight;
        }
        result.afterProject = [Number(project.texture_width) || 0, Number(project.texture_height) || 0];
        result.afterUv = [info.uvWidth, info.uvHeight];
        return result;
    }

    function cloneSerializable(value) {
        try {
            return JSON.parse(JSON.stringify(value));
        } catch (ignored) {
            return value;
        }
    }

    /**
     * Captures the authoring data that a format migration must not alter: cube/mesh geometry and
     * UVs, editor-only elements (notably Cameras), texture metadata and unknown root properties.
     * This is intentionally a snapshot/restore guard around Blockbench's native migration, not a
     * replacement codec.
     *
     * @param {object} project the active project
     * @returns {object} the invariant snapshot
     */
    function captureInvariants(project) {
        const elements = project && Array.isArray(project.elements) ? project.elements : [];
        const snapshots = [];
        for (const element of elements) {
            if (!element || typeof element !== 'object') continue;
            if (!element.type) continue;
            if (typeof element.getSaveCopy !== 'function') continue;
            snapshots.push({
                uuid: element.uuid,
                type: element.type,
                data: cloneSerializable(element.getSaveCopy())
            });
        }
        const textures = (global.Texture && Array.isArray(global.Texture.all) ? global.Texture.all : [])
            .map(texture => ({
                uuid: texture.uuid,
                name: texture.name,
                width: Number(texture.width) || 0,
                height: Number(texture.height) || 0,
                uv_width: Number(texture.uv_width) || 0,
                uv_height: Number(texture.uv_height) || 0,
                frameCount: Number(texture.frameCount) || 1,
                wrap_mode: texture.wrap_mode || '',
                source: texture.source || ''
            }));
        const animations = (global.Animation && Array.isArray(global.Animation.all) ? global.Animation.all : [])
            .map(animation => ({
                uuid: animation.uuid,
                name: animation.name,
                animators: Object.keys(animation.animators || {})
            }));
        return {
            elements: snapshots,
            textures,
            animations,
            textureWidth: Number(project.texture_width) || 0,
            textureHeight: Number(project.texture_height) || 0,
            rootFields: cloneSerializable(project.unhandled_root_fields || {}),
            name: project.name || '',
            geometryName: project.geometry_name || ''
        };
    }


    /**
     * Restores the invariant authoring data after the native format migration. Any element or
     * texture that the native conversion removed is reported rather than silently ignored.
     *
     * @param {object} project the active project
     * @param {object} snapshot the result of captureInvariants()
     * @returns {object} restoration report
     */
    function restoreInvariants(project, snapshot) {
        const report = {
            restoredElements: 0,
            missingElements: [],
            restoredCameras: 0,
            missingCameras: [],
            restoredTextures: 0,
            changedTextures: [],
            restoredAnimations: 0,
            missingAnimations: []
        };
        if (!project || !snapshot) return report;
        const elements = Array.isArray(project.elements) ? project.elements : [];
        const byUuid = new Map(elements.filter(element => element && element.uuid)
            .map(element => [element.uuid, element]));
        for (const entry of snapshot.elements) {
            const element = byUuid.get(entry.uuid);
            if (!element) {
                if (entry.type === 'camera') report.missingCameras.push(entry.uuid);
                else report.missingElements.push({ uuid: entry.uuid, type: entry.type });
                continue;
            }
            try {
                if (typeof element.extend === 'function') element.extend(cloneSerializable(entry.data));
                else Object.assign(element, cloneSerializable(entry.data));
                report.restoredElements++;
                if (entry.type === 'camera') {
                    report.restoredCameras++;
                    if (element.preview_controller && typeof element.preview_controller.updateTransform === 'function') {
                        try { element.preview_controller.updateTransform(element); } catch (ignored) { /* preview only */ }
                    }
                }
            } catch (error) {
                report.missingElements.push({ uuid: entry.uuid, type: entry.type, error: String(error) });
            }
        }
        const textures = global.Texture && Array.isArray(global.Texture.all) ? global.Texture.all : [];
        for (const saved of snapshot.textures) {
            const texture = textures.find(candidate => candidate && candidate.uuid === saved.uuid);
            if (!texture) {
                report.changedTextures.push({ uuid: saved.uuid, name: saved.name, reason: 'missing' });
                continue;
            }
            const changed = [];
            if (Number(texture.width) !== saved.width || Number(texture.height) !== saved.height) {
                changed.push('image dimensions');
            }
            if ((texture.source || '') !== saved.source) changed.push('pixel/source data');
            texture.name = saved.name;
            texture.uv_width = saved.uv_width;
            texture.uv_height = saved.uv_height;
            texture.wrap_mode = saved.wrap_mode;
            if (changed.length) report.changedTextures.push({ uuid: saved.uuid, name: saved.name, changed });
            else report.restoredTextures++;
        }
        const animations = global.Animation && Array.isArray(global.Animation.all) ? global.Animation.all : [];
        for (const saved of snapshot.animations) {
            const animation = animations.find(candidate => candidate && candidate.uuid === saved.uuid);
            if (!animation) {
                report.missingAnimations.push(saved.uuid);
                continue;
            }
            const missingAnimators = saved.animators.filter(uuid => !animation.animators || !animation.animators[uuid]);
            if (missingAnimators.length) report.missingAnimations.push(saved.uuid);
            else report.restoredAnimations++;
        }
        if (project.texture_width !== snapshot.textureWidth) project.texture_width = snapshot.textureWidth;
        if (project.texture_height !== snapshot.textureHeight) project.texture_height = snapshot.textureHeight;
        project.unhandled_root_fields = Object.assign({}, snapshot.rootFields, project.unhandled_root_fields || {});
        if (global.Canvas && typeof global.Canvas.updateAllUVs === 'function') {
            try { global.Canvas.updateAllUVs(); } catch (ignored) { /* view refresh only */ }
        }
        return report;
    }


    /**
     * @param {object} project the active project
     * @returns {boolean} whether the native Convert Project dialog may offer ARG Animated Model
     */
    function nativeDestinationAvailable(project) {
        const active = project || global.Project;
        const format = global.Format || (active && active.format) || null;
        if (!active || !format) return false;
        // ARG Animated Model is Bedrock Entity + ARG identity. The supported source formats are
        // migrated by Blockbench's own native Bedrock Entity conversion and then marked. Unsupported
        // data (for example Generic Model meshes without Meshy) is reported by convert() and leaves
        // the project untouched, so the entry stays visible and can explain itself.
        return SUPPORTED_SOURCES.includes(format.id);
    }

    /**
     * Inspects the current project without changing it.
     *
     * @param {object} project the active Blockbench project, may be null
     * @param {object} [format] the active format, defaults to Blockbench's Format
     * @param {object} [counts] optional pre-computed counts (tests and callers)
     * @returns {object} the conversion report
     */
    function inspect(project, format, counts) {
        const hasProject = Boolean(project);
        const formatId = formatIdOf(project, format);
        const info = formatInfo(formatId);
        const measured = counts && typeof counts === 'object' ? counts : countProject(project);
        const alreadyArg = Boolean(hasProject && ARGWO.argProject && ARGWO.argProject.isArgProject(project));
        const supported = Boolean(hasProject && info.supported);
        const meshy = meshyInfo(hasProject ? project : null);
        const geometry = geometryInfo(hasProject ? project : null);
        const textureFeatures = textureFeatureInfo();
        const singleTexture = singleTextureInfo(hasProject ? project : null);
        const stitchedAtlas = Boolean(singleTexture && /stich/i.test(singleTexture.name || ''));
        const textureCount = Math.max(Number(measured.textures) || 0, Number(textureFeatures.count) || 0);
        const limitations = [];
        const blocking = [];
        const warnings = [];
        if (!hasProject) {
            limitations.push('No Blockbench project is open.');
        } else if (!info.supported) {
            limitations.push(info.limitation || UNKNOWN.limitation);
        }
        const sourceMeshesFlag = Boolean((format || global.Format) && (format || global.Format).meshes);
        const meshesAtRisk = geometry.meshes > 0 && !meshy.active && (formatId === 'free'
            || (formatId === 'bedrock_old' && sourceMeshesFlag));
        if (supported) {
            const markOnly = formatId === 'bedrock';
            if (geometry.unsupportedTypes.length) {
                const subjects = geometry.unsupportedTypes.join(', ');
                if (markOnly) {
                    warnings.push('This project contains element types ARG\'s Bedrock loader does not render: '
                        + subjects + '. No format change is made, so they remain in the project, but Minecraft '
                        + 'will not render them.');
                } else {
                    blocking.push('This project contains element types ARG\'s Bedrock loader does not render: '
                        + subjects + '. ARG renders cubes and poly_mesh; the native migration may also remove '
                        + 'unsupported element types. Bake or convert those elements before converting to an '
                        + 'ARG Animated Model.');
                }
            }
            if (geometry.unknownTypes.length) {
                const text = 'This project contains unrecognized plugin element types: '
                    + geometry.unknownTypes.join(', ') + '. ARG cannot verify that their data is safe to migrate.';
                if (markOnly) warnings.push(text + ' No format change is made, so they are preserved as-is.');
                else blocking.push(text + ' Remove or bake those elements, or convert with a plugin that can migrate them.');
            }
            if (geometry.cameras.length) {
                warnings.push(geometry.cameras.length + ' camera element(s) will be preserved as editor-only '
                    + 'metadata and excluded from Minecraft weapon geometry. Camera position, rotation, FOV, '
                    + 'aspect ratio, visibility, preview link and camera animation data are retained.'
                    + (isPluginInstalled('cameras') ? '' : ' The Cameras plugin is not active; the data can be '
                        + 'preserved, but camera authoring will be unavailable until it is enabled.'));
            }
            if (textureCount > 1) {
                const text = 'This project has ' + textureCount + ' textures. ARG Animated Models use one Bedrock '
                    + 'Entity texture per model; merge the textures into one atlas before converting so no texture '
                    + 'reference is lost.';
                if (markOnly) {
                    warnings.push(text);
                } else {
                    blocking.push(text);
                }
            }
            if (meshesAtRisk) {
                blocking.push('This project contains ' + geometry.meshes + ' polygon mesh'
                    + (geometry.meshes === 1 ? '' : 'es') + '. Blockbench removes Mesh elements when it converts '
                    + 'a Meshy-enabled source to Bedrock Entity while Meshy is inactive (Format.meshes is false). '
                    + 'Enable the Meshy plugin before converting, or convert a copy and keep the original project.');
            }
        }
        if (supported && alreadyArg) {
            warnings.push('The project is already an ARG Animated Model; conversion would only refresh its ARG storage.');
        }
        if (supported && measured.bones === 0) {
            warnings.push('The project has no bones yet. The ARG bone contract (base, ads_offset, default_view, aiming_view, camera) can be authored after conversion.');
        }
        if (supported && measured.animations === 0) {
            warnings.push('The project has no animation clips; the ARG ADS workspace can only preview the rest pose until clips are authored or imported.');
        }
        if (meshy.warning) warnings.push(meshy.warning);
        if (supported && textureFeatures.customUvSize > 0) {
            warnings.push(textureFeatures.customUvSize + ' texture(s) use a UV size different from their pixel size. '
                + 'The conversion normalises the UV space and rescales cube/mesh UVs with Blockbench UVSizeUtil; '
                + 'the texture pixels are preserved, but verify the mapping afterwards.');
        }
        if (supported && stitchedAtlas) {
            warnings.push('Stitched atlas texture "' + singleTexture.name + '" detected. Its atlas image, UUID, '
                + 'name, wrap metadata and cube/mesh UV references are preserved; the conversion only aligns the '
                + 'Bedrock UV resolution instead of regenerating or overwriting the atlas.');
        }
        if (supported && textureFeatures.customWrapMode > 0) {
            warnings.push(textureFeatures.customWrapMode + ' texture(s) use a non-repeat wrap mode that Bedrock Entity '
                + 'geometry cannot express; the texture itself is preserved, but the wrap mode may become repeat.');
        }
        if (supported && formatId !== 'bedrock' && geometry.mixed) {
            warnings.push('The migration preserves both geometry kinds: ' + geometry.cubes + ' cube'
                + (geometry.cubes === 1 ? '' : 's') + ' and ' + geometry.meshes + ' polygon mesh'
                + (geometry.meshes === 1 ? '' : 'es') + (geometry.bonesWithBoth
                    ? ' (' + geometry.bonesWithBoth + ' bone(s) carry both).' : '.'));
        }
        const integrations = Object.freeze({
            cameras: Object.freeze({
                installed: isPluginInstalled('cameras'),
                elements: geometry.cameras.length
            }),
            textureStitcher: Object.freeze({
                installed: isPluginInstalled('texture_stitcher'),
                atlasDetected: stitchedAtlas,
                textureName: stitchedAtlas ? singleTexture.name : ''
            }),
            meshy: Object.freeze({
                installed: isPluginInstalled('meshy'),
                active: meshy.active
            }),
            geckolib: Object.freeze({
                installed: isPluginInstalled('geckolib'),
                format: formatId === 'geckolib'
            })
        });
        const geometryPreserved = supported && (formatId === 'bedrock'
            || (geometry.unsupportedTypes.length === 0 && !meshesAtRisk));
        return Object.freeze({
            hasProject,
            projectName: project && (project.name || project.geometry_name) || '',
            formatId,
            formatName: info.label,
            alreadyArg,
            supported,
            canConvert: supported && !alreadyArg && blocking.length === 0,
            destructive: formatId !== 'bedrock',
            formatChange: formatId !== 'bedrock',
            requiresFormatConversion: formatId !== 'bedrock',
            meshy: Object.freeze(meshy),
            integrations,
            geometry: Object.freeze({
                cubes: Number(geometry.cubes) || 0,
                meshes: Number(geometry.meshes) || 0,
                mixed: Boolean(geometry.mixed),
                bonesWithBoth: Number(geometry.bonesWithBoth) || 0,
                unsupportedTypes: Object.freeze(geometry.unsupportedTypes.slice()),
                unknownTypes: Object.freeze(geometry.unknownTypes.slice()),
                editorOnlyTypes: Object.freeze(geometry.editorOnlyTypes.slice()),
                cameras: Object.freeze(geometry.cameras.slice())
            }),
            textures: Object.freeze({
                count: textureCount,
                customUvSize: textureFeatures.customUvSize,
                customWrapMode: textureFeatures.customWrapMode
            }),
            counts: Object.freeze({
                bones: Number(measured.bones) || 0,
                animations: Number(measured.animations) || 0,
                textures: textureCount,
                elements: Number(measured.elements) || 0
            }),
            preserved: Object.freeze({
                geometry: geometryPreserved,
                textures: supported && (formatId === 'bedrock' || textureCount <= 1),
                bones: supported,
                pivots: supported,
                animations: supported,
                cameras: supported,
                pluginData: supported,
                displayData: supported
            }),
            limitations: Object.freeze(limitations),
            blocking: Object.freeze(blocking),
            warnings: Object.freeze(warnings)
        });
    }


    /**
     * Applies the ARG identity to a supported project without changing any authoring data.
     *
     * @param {object} project the project to mark
     * @returns {{ok: boolean, reason?: string, marked?: boolean, createdDisplay?: boolean}}
     */
    function apply(project) {
        if (!project) {
            return { ok: false, reason: 'no-project' };
        }
        const hadDisplay = isObject(project.arg_weaponry_display);
        if (ARGWO.argProject) {
            ARGWO.argProject.register();
            ARGWO.argProject.mark(project);
        }
        if (ARGWO.displayProjectProperty) {
            ARGWO.displayProjectProperty.register();
            ARGWO.displayProjectProperty.ensure(project);
        }
        if (!isObject(project.arg_weaponry_display)) {
            project.arg_weaponry_display = {};
        }
        if (project.saved !== undefined) {
            project.saved = false;
        }
        return {
            ok: true,
            marked: true,
            createdDisplay: !hadDisplay
        };
    }

    /**
     * @param {object} analysis a report from inspect()
     * @returns {string} a short, human-readable summary
     */
    function summaryText(analysis) {
        const lines = [
            'Source format: ' + analysis.formatName + ' [' + analysis.formatId + ']',
            'Geometry: ' + analysis.geometry.cubes + ' cube' + (analysis.geometry.cubes === 1 ? '' : 's')
                + ' + ' + analysis.geometry.meshes + ' polygon mesh' + (analysis.geometry.meshes === 1 ? '' : 'es')
                + (analysis.geometry.mixed ? ' (hybrid)' : ''),
            'Bones: ' + analysis.counts.bones + ' | Animations: ' + analysis.counts.animations
                + ' | Textures: ' + analysis.counts.textures + ' | Elements: ' + analysis.counts.elements,
            'Cameras: ' + (analysis.geometry.cameras ? analysis.geometry.cameras.length : 0)
                + ' editor-only element(s), excluded from Minecraft geometry',
            'Preserved: ' + [
                analysis.preserved.geometry ? 'geometry' : null,
                analysis.preserved.textures ? 'textures' : null,
                analysis.preserved.bones ? 'bones' : null,
                analysis.preserved.pivots ? 'pivots/transforms' : null,
                analysis.preserved.animations ? 'animations' : null,
                analysis.preserved.cameras ? 'camera/editor metadata' : null,
                analysis.preserved.pluginData ? 'plugin/root data' : null,
                analysis.preserved.displayData ? 'existing display data' : null
            ].filter(Boolean).join(', '),
            'Added: the persistent ARG project marker and the project ARG display document'
        ];
        if (analysis.blocking && analysis.blocking.length) {
            lines.push('Blocking limitations:');
            for (const reason of analysis.blocking) lines.push('- ' + reason);
        }
        if (analysis.warnings && analysis.warnings.length) {
            lines.push('Warnings:');
            for (const warning of analysis.warnings) lines.push('- ' + warning);
        }
        return lines.join('\n');
    }

    function showMessage(title, message) {
        if (global.Blockbench && typeof global.Blockbench.showMessageBox === 'function') {
            global.Blockbench.showMessageBox({ title, message, buttons: ['OK'], width: 560 });
        } else if (global.Blockbench && typeof global.Blockbench.showQuickMessage === 'function') {
            global.Blockbench.showQuickMessage(title + ': ' + message, 3200);
        }
    }
    function showConfirm(title, message, onConfirm) {
        if (global.Blockbench && typeof global.Blockbench.showMessageBox === 'function') {
            global.Blockbench.showMessageBox({
                title,
                message,
                buttons: ['Convert', 'Cancel'],
                confirm: 0,
                cancel: 1,
                width: 640
            }, button => {
                if (button === 0) onConfirm();
            });
        } else {
            onConfirm();
        }
    }

    /**
     * Performs the migration and marking after the project and blockers have been checked.
     *
     * @param {object} project the active project
     * @param {object} analysis the pre-conversion report
     * @param {object} [runtime] plugin runtime
     * @returns {object} the conversion result
     */
    function performConversion(project, analysis, runtime) {
        let convertedFrom = '';
        let textureNormalization = null;
        let restoration = null;
        if (analysis.formatId !== 'bedrock') {
            const target = global.Formats && global.Formats.bedrock;
            if (!target || typeof target.convertTo !== 'function') {
                showMessage('ARG Animated Model conversion',
                    'This Blockbench build does not expose the native Bedrock Entity conversion. The project was not changed.');
                return { ok: false, analysis, reason: 'native-conversion-unavailable' };
            }
            textureNormalization = normalizeTextureSpace(project);
            const invariants = captureInvariants(project);
            try {
                target.convertTo();
            } catch (error) {
                showMessage('ARG Animated Model conversion',
                    'Blockbench could not migrate the project to Bedrock Entity. The project was not marked as an ARG Animated Model.\n\n'
                    + String(error && error.message || error));
                return { ok: false, analysis, reason: 'native-conversion-failed', error };
            }
            if (!global.Format || global.Format.id !== 'bedrock') {
                showMessage('ARG Animated Model conversion',
                    'The native conversion did not leave the project in the Bedrock Entity format. The project was not marked.');
                return { ok: false, analysis, reason: 'native-conversion-failed' };
            }
            restoration = restoreInvariants(project, invariants);
            convertedFrom = analysis.formatName;
        }
        const result = apply(project);
        if (!result.ok) {
            showMessage('ARG Animated Model conversion', 'The project could not be marked as an ARG Animated Model.');
            return { ok: false, analysis, reason: result.reason };
        }
        if (runtime) {
            if (runtime.refresh) runtime.refresh();
            if (runtime.displayEditor && runtime.displayEditor.projectChanged) {
                try { runtime.displayEditor.projectChanged(true); } catch (ignored) { /* editor may be closing */ }
            }
            if (runtime.openPanel) runtime.openPanel();
        }
        const conversionNotes = [];
        if (textureNormalization) {
            const before = textureNormalization.beforeProject.join('x');
            const after = (textureNormalization.afterProject || []).join('x');
            if (textureNormalization.scaled) {
                conversionNotes.push('Texture "' + textureNormalization.name + '" UV space was rescaled from '
                    + before + ' to the atlas image ' + after + ' with all cube/mesh UVs updated; the atlas pixels '
                    + 'were not regenerated.');
            } else if (before !== after) {
                conversionNotes.push('Texture "' + textureNormalization.name + '" UV resolution was aligned from '
                    + before + ' to ' + after + ' without changing the atlas pixels.');
            }
            if (textureNormalization.warning) conversionNotes.push(textureNormalization.warning);
        }
        if (restoration) {
            conversionNotes.push(restoration.restoredCameras + ' camera element(s) preserved as editor-only metadata; '
                + 'excluded from Minecraft geometry.');
            if (restoration.missingCameras.length || restoration.missingElements.length) {
                conversionNotes.push('WARNING: ' + (restoration.missingCameras.length + restoration.missingElements.length)
                    + ' editor/plugin element(s) were not present after the native migration. Use Ctrl+Z or the '
                    + 'created copy to recover them.');
            }
            if (restoration.changedTextures.length) {
                conversionNotes.push('WARNING: texture metadata changed during migration: '
                    + restoration.changedTextures.map(texture => texture.name).join(', ')
                    + '. Verify the atlas before saving over the original.');
            }
            if (restoration.missingAnimations.length) {
                conversionNotes.push('WARNING: ' + restoration.missingAnimations.length
                    + ' animation clip(s) lost animator data during migration.');
            }
        }
        const convertedLine = convertedFrom
            ? '"' + analysis.projectName + '" was converted from ' + convertedFrom
                + ' to Bedrock Entity and is now an ARG Animated Model.'
            : '"' + analysis.projectName + '" is now an ARG Animated Model.';
        const copyLine = convertedFrom
            ? 'Blockbench\'s native migration performed the format change. Use Create Copy in File -> Convert Project '
                + 'when the original source-format project must be kept.'
            : 'The project format was not changed, so no copy was needed and nothing was overwritten.';
        const notes = conversionNotes.length ? '\n\nConversion notes:\n- ' + conversionNotes.join('\n- ') : '';
        showMessage('Converted to ARG Animated Model',
            convertedLine + '\n\n' + summaryText(analysis) + notes + '\n\n' + copyLine);
        return { ok: true, analysis, result, convertedFrom, textureNormalization, restoration };
    }



    /**
     * Explicit user command: ARG Weaponry -> Convert Project to ARG Animated Model.
     *
     * Bedrock Entity projects are marked in place. Source formats are first checked for data the
     * Bedrock Entity migration would discard; only compatible projects are then migrated through
     * Blockbench's own native conversion. The menu command asks before changing the format, while the
     * File -> Convert Project path skips that second question because the native dialog already asked.
     *
     * @param {object} [runtime] the plugin runtime, used to refresh the panels/editor
     * @param {object} [options] internal flags; {@code skipConfirmation} is used by the native dialog
     * @returns {object} the conversion result
     */
    function convert(runtime, options) {
        const settings = options || {};
        const project = global.Project || null;
        const analysis = inspect(project, global.Format);
        if (!analysis.hasProject) {
            showMessage('ARG Animated Model conversion', 'Open the Bedrock Entity project you want to convert first.');
            return { ok: false, analysis, reason: 'no-project' };
        }
        if (!analysis.supported) {
            showMessage('ARG Animated Model conversion',
                'This project cannot be converted without losing data.\n\n' + analysis.limitations.join('\n\n')
                + '\n\nNo changes were made to "' + analysis.projectName + '".');
            return { ok: false, analysis, reason: 'unsupported-format' };
        }
        if (analysis.alreadyArg) {
            showMessage('ARG Animated Model conversion',
                'This project is already an ARG Animated Model. Geometry, textures, bones, animations and display data were not modified.');
            return { ok: false, analysis, reason: 'already-arg' };
        }
        if (analysis.blocking.length) {
            showMessage('ARG Animated Model conversion',
                'This project cannot be converted without losing data.\n\n- '
                + analysis.blocking.join('\n\n- ')
                + '\n\nNo changes were made to "' + analysis.projectName + '".');
            return { ok: false, analysis, reason: 'blocked' };
        }
        if (analysis.requiresFormatConversion && !settings.skipConfirmation && !settings.confirmed) {
            showConfirm('Convert to ARG Animated Model?',
                'This will convert "' + analysis.projectName + '" from ' + analysis.formatName
                + ' to Bedrock Entity, then add the ARG project marker. Use Create Copy in File -> Convert Project '
                + 'first if the source format must be preserved.\n\n' + summaryText(analysis),
                () => convert(runtime, { confirmed: true }));
            return { ok: false, analysis, reason: 'confirmation-required' };
        }
        return performConversion(project, analysis, runtime);
    }

    ARGWO.projectConversion = Object.freeze({
        FORMATS,
        READY,
        UNKNOWN,
        formatInfo,
        countProject,
        meshyInfo,
        singleTextureInfo,
        normalizeTextureSpace,
        uvExtentInfo,
        captureInvariants,
        restoreInvariants,
        nativeDestinationAvailable,
        inspect,
        apply,
        summaryText,
        convert
    });
})(typeof globalThis !== 'undefined' ? globalThis : this);

// ---- src/ads/research.js ----
/*
 * ADS research contract.
 *
 * This records the exact rules the ARG ADS preview implements from the mod source. The preview
 * engine lives in src/ads/constraint.js (pure math) and src/ads/workspace.js (Blockbench Mode).
 */
(function (global) {
    'use strict';

    const ARGWO = global.ARGWO = global.ARGWO || {};

    const ADS = Object.freeze({
        bones: Object.freeze({
            master: 'base',
            retention: 'ads_offset',
            camera: 'camera',
            hipPlacement: 'default_view',
            aimPlacement: 'aiming_view'
        }),
        correction: Object.freeze({
            formula: 'corrected = animated + animated * (retention - 1) * adsProgress',
            progress: 'The actual eased ADS progress in [0, 1], not a raw key or a separate preview approximation.',
            masterChannels: 'Only animated rotation and position channels of base are corrected.',
            scale: 'ads_offset scale is not a retention channel in AdsConstraint.',
            rotationRetention: 'abs(authored rotation + animated rotation) clamped to [0, 1], per axis.',
            positionRetention: 'abs(animated position) clamped to [0, 1], per axis.',
            camera: 'camera may use camera_constraint_modifier for all six axes, or the ads_offset values when no override is declared.'
        }),
        interpolation: Object.freeze({
            linear: 'Linear segments interpolate component-wise between outgoing and incoming keyframe values.',
            catmullRom: 'Catmull-Rom is used when either end of a segment declares catmullrom.',
            endpoints: 'Before the first keyframe: first outgoing value. After the last: last outgoing value.',
            missingChannels: 'A channel the clip does not animate stays absent and keeps the authored transform.'
        }),
        reloadRule: Object.freeze({
            summary: 'A reload owns its authored ads_offset group, normal and empty alike.',
            entryOrder: 'Entering ADS before or during a reload must produce the same retention for the same clip time.',
            release: 'Releasing and re-engaging ADS during a reload must not latch a different idle retention.',
            returnFade: 'The cross-fade back to idle is part of the reload transition and keeps the authored reload retention until it resolves.',
            source: 'WeaponViewController.overlayMovement / preserveAdsRetention / reloadingAds'
        }),
        renderOrder: Object.freeze([
            'Base pose cross-fade (idle/walk/action)',
            'Movement overlay composition',
            'Aiming overlay composition',
            'ADS constraint on gameplay base/camera',
            'Camera-bone compensation',
            'Kickback and sustained-recoil pose transform',
            'Weapon sway',
            'ADS placement blend (default_view to aiming_view)',
            'WeaponRenderer submission'
        ]),
        sustainedRecoil: Object.freeze({
            independent: true,
            summary: 'WeaponRecoilPose only appends a camera-space pose-stack transform; it never reads or writes ads_offset, base animation channels or AdsConstraint retention.',
            visualNote: 'An active or recovering sustained burst can still add its own pose offset on top of a reload; that is composition, not an ADS-constraint interaction.'
        })
    });

    ARGWO.ads = Object.freeze({ ADS });
})(typeof globalThis !== 'undefined' ? globalThis : this);

// ---- src/animation/research.js ----
/*
 * Bedrock animation research contract.
 *
 * Source: AnimationSampler, WeaponPose, WeaponPoseBlend, WeaponViewController and the shipped
 * AK-74M/M100 DMR/SPAS-12 animation documents.
 */
(function (global) {
    'use strict';

    const ARGWO = global.ARGWO = global.ARGWO || {};

    const ANIMATION = Object.freeze({
        documentKeys: Object.freeze(['format_version', 'animations']),
        animationKeys: Object.freeze(['loop', 'animation_length', 'bones', 'particle_effects', 'sound_effects']),
        channelKinds: Object.freeze(['rotation', 'position', 'scale']),
        loopModes: Object.freeze({
            loop: true,
            hold: 'hold_on_last_frame',
            once: false
        }),
        interpolation: Object.freeze({
            linear: 'Default; component-wise linear interpolation.',
            catmullRom: 'Selected when either endpoint of a segment declares lerp_mode "catmullrom".',
            keyframeValue: 'Each keyframe may provide pre/post values; the outgoing value starts the next segment.',
            missingChannel: 'null, never an invented zero; authored transforms survive.'
        }),
        groups: Object.freeze({
            root: 'base',
            retention: 'ads_offset',
            camera: 'camera',
            arms: 'left_hand / right_hand (also recognised by ModelBoneNames.armSideOf)',
            actionTargets: 'magazine, bolt, charging_handle and other authored bones'
        }),
        reload: Object.freeze({
            normal: 'A normal reload clip is selected by the server reload sequence.',
            empty: 'An empty reload clip is selected by the server for the empty-magazine state.',
            retention: 'Both may author ads_offset; the ADS constraint reads the active clip sample.'
        }),
        referenceExamples: Object.freeze([
            'anim.model.aiming_offsets',
            'anim.model.idle',
            'anim.model.idle_empty',
            'anim.model.reload',
            'anim.model.reload_empty',
            'anim.model.fire',
            'anim.model.fire_last',
            'anim.model.walk_aiming'
        ])
    });

    ARGWO.animation = Object.freeze({ ANIMATION });
})(typeof globalThis !== 'undefined' ? globalThis : this);

// ---- src/exporter/export-plan.js ----
/*
 * Export architecture for the later phases. This module intentionally contains no writer.
 * It records the files and the native Blockbench codecs the exporter must reuse.
 */
(function (global) {
    'use strict';

    const ARGWO = global.ARGWO = global.ARGWO || {};

    const EXPORT = Object.freeze({
        phase: 'display-export-active; complete-export-planned',
        blocked: true,
        individual: Object.freeze([
            { id: 'geometry', suffix: '.json', source: 'Codecs.bedrock', note: 'Native Bedrock geometry exporter.' },
            { id: 'animations', suffix: '.animation.json', source: 'Bedrock AnimationCodec', note: 'All existing animation groups and keyframes.' },
            { id: 'texture', suffix: '.png', source: 'Blockbench texture save', note: 'Preserve the authored atlas; never silently overwrite.' },
            { id: 'display', suffix: '.json', source: 'ARG schema', note: 'model / texture / animations / slot / display_views.' }
        ]),
        complete: Object.freeze({
            archive: 'zip',
            layout: 'assets/<namespace>/{models,animations,textures,display}/...',
            note: 'Package only after individual files are validated and the user confirms a target.'
        }),
        safety: Object.freeze([
            'Never overwrite without an explicit confirmation.',
            'Never rewrite a source animation asset in place.',
            'Do not introduce a second model format.',
            'Preserve polygon mesh geometry through Blockbench\'s native Bedrock pipeline.',
            'Do not hardcode a weapon identifier.'
        ])
    });

    ARGWO.exporter = Object.freeze({ EXPORT });
})(typeof globalThis !== 'undefined' ? globalThis : this);

// ---- src/ui/styles.js ----
/* Scoped panel styling. Every selector is prefixed with argwo- so no Blockbench UI is touched. */
(function (global) {
    'use strict';

    const ARGWO = global.ARGWO = global.ARGWO || {};
    const CSS = `
.argwo-panel { display:flex; flex-direction:column; gap:8px; padding:10px; height:100%; box-sizing:border-box;
  color:var(--color-text,#e8e8e8); font-size:12px; background:var(--color-panel,#1c1c1c); overflow:auto; }
.argwo-hero { display:flex; flex-direction:column; gap:2px; padding:8px 10px; border:1px solid rgba(255,255,255,.1);
  border-radius:5px; background:linear-gradient(135deg,rgba(222,148,64,.16),rgba(60,90,120,.12)); }
.argwo-title { font-size:14px; font-weight:700; letter-spacing:.01em; }
.argwo-subtitle { font-size:11px; opacity:.68; }
.argwo-status { padding:8px 10px; border-radius:5px; border:1px solid rgba(255,255,255,.12); line-height:1.35; }
.argwo-status.good { border-color:rgba(90,210,120,.55); background:rgba(56,142,78,.18); }
.argwo-status.warn { border-color:rgba(250,180,80,.55); background:rgba(173,115,35,.18); }
.argwo-status.bad { border-color:rgba(230,90,90,.55); background:rgba(160,50,50,.18); }
.argwo-status.neutral { border-color:rgba(255,255,255,.14); background:rgba(255,255,255,.04); }
.argwo-status-title { font-weight:700; margin-bottom:2px; }
.argwo-status-message { opacity:.82; }
.argwo-section { margin-top:4px; font-size:11px; font-weight:700; text-transform:uppercase; letter-spacing:.06em; opacity:.62; }
.argwo-grid { display:grid; grid-template-columns:minmax(95px,auto) 1fr; gap:2px 8px; padding:6px 0;
  border-top:1px solid rgba(255,255,255,.08); border-bottom:1px solid rgba(255,255,255,.08); }
.argwo-key { opacity:.62; }
.argwo-value { overflow-wrap:anywhere; }
.argwo-actions { display:flex; gap:6px; flex-wrap:wrap; }
.argwo-actions button { border:1px solid rgba(255,255,255,.16); background:rgba(255,255,255,.06);
  color:inherit; border-radius:4px; padding:4px 8px; cursor:pointer; font:inherit; }
.argwo-actions button:hover { background:rgba(255,255,255,.12); }
.argwo-notes { padding:7px 9px; border-left:2px solid rgba(222,148,64,.75); background:rgba(255,255,255,.035);
  line-height:1.45; opacity:.8; }
.argwo-chip { display:inline-block; margin:2px 4px 2px 0; padding:1px 6px; border-radius:10px;
  background:rgba(255,255,255,.08); border:1px solid rgba(255,255,255,.1); font-size:10px; }
.argwo-muted { opacity:.55; font-size:11px; line-height:1.4; }
.argwo-display-panel { display:flex; flex-direction:column; gap:8px; padding:10px; height:100%; box-sizing:border-box;
  color:var(--color-text,#e8e8e8); font-size:12px; background:var(--color-panel,#1c1c1c); overflow:auto; }
.argwo-display-header { display:flex; align-items:flex-start; justify-content:space-between; gap:8px; padding:8px 10px;
  border:1px solid rgba(255,255,255,.1); border-radius:5px;
  background:linear-gradient(135deg,rgba(222,148,64,.16),rgba(60,90,120,.12)); }
.argwo-badge { display:inline-block; padding:2px 7px; border-radius:10px; font-size:10px; font-weight:700;
  letter-spacing:.08em; border:1px solid rgba(255,255,255,.18); opacity:.7; }
.argwo-badge.on { color:#9df0b4; border-color:rgba(90,210,120,.65); background:rgba(56,142,78,.2); opacity:1; }
.argwo-display-toolbar { display:flex; gap:5px; flex-wrap:wrap; }
.argwo-display-toolbar button, .argwo-actions button, .argwo-mini { border:1px solid rgba(255,255,255,.16);
  background:rgba(255,255,255,.06); color:inherit; border-radius:4px; padding:4px 8px; cursor:pointer; font:inherit; }
.argwo-display-toolbar button:hover, .argwo-actions button:hover, .argwo-mini:hover { background:rgba(255,255,255,.12); }
.argwo-display-toolbar button.active { border-color:rgba(222,148,64,.8); background:rgba(222,148,64,.2); }
.argwo-display-panel select, .argwo-display-panel input { color:inherit; font:inherit; }
.argwo-select, .argwo-text { width:100%; box-sizing:border-box; border:1px solid rgba(255,255,255,.16);
  background:rgba(0,0,0,.22); border-radius:4px; padding:4px 6px; }
.argwo-resource-grid { display:grid; grid-template-columns:78px 1fr; gap:4px 6px; align-items:center; }
.argwo-resource-grid label { opacity:.7; }
.argwo-context-list { display:flex; flex-wrap:wrap; gap:4px; }
.argwo-context-chip { border:1px solid rgba(255,255,255,.16); background:rgba(255,255,255,.05);
  color:inherit; border-radius:12px; padding:2px 8px; font:inherit; font-size:10px; cursor:pointer; opacity:.72; }
.argwo-context-chip:hover { background:rgba(255,255,255,.12); opacity:1; }
.argwo-context-chip.configured { border-color:rgba(222,148,64,.6); opacity:.95; }
.argwo-context-chip.active { border-color:rgba(90,210,120,.8); background:rgba(56,142,78,.22); color:#c8f5d5; opacity:1; }
.argwo-context-chip.hid { text-decoration:line-through; }
.argwo-readonly { display:flex; flex-direction:column; gap:3px; padding:6px 8px; border-radius:5px;
  border:1px solid rgba(255,255,255,.09); background:rgba(255,255,255,.025); }
.argwo-readonly-row { display:grid; grid-template-columns:80px 1fr auto; gap:6px; align-items:center; }
.argwo-ads-panel .argwo-ads-progress { display:grid; grid-template-columns:1fr 86px 16px; gap:6px; align-items:center; }
.argwo-ads-panel .argwo-ads-playback { grid-template-columns:auto auto 1fr; }
.argwo-ads-panel .argwo-ads-playback button { border:1px solid rgba(255,255,255,.16); background:rgba(255,255,255,.06);
  color:inherit; border-radius:4px; padding:3px 8px; cursor:pointer; font:inherit; }
.argwo-ads-panel .argwo-ads-playback button:hover { background:rgba(255,255,255,.12); }
.argwo-ads-panel input[type="range"] { width:100%; accent-color:#de9440; }
.argwo-ads-panel .argwo-number { width:100%; box-sizing:border-box; border:1px solid rgba(255,255,255,.16);
  background:rgba(0,0,0,.22); border-radius:4px; padding:3px 5px; color:inherit; font:inherit; }
.argwo-ads-panel select { width:100%; box-sizing:border-box; border:1px solid rgba(255,255,255,.16);
  background:rgba(0,0,0,.22); border-radius:4px; padding:4px 6px; color:inherit; font:inherit; }
.argwo-ads-bone { border:1px solid rgba(255,255,255,.09); border-radius:5px; padding:6px 8px;
  background:rgba(255,255,255,.025); display:flex; flex-direction:column; gap:3px; }
.argwo-ads-bone-title { display:flex; align-items:center; gap:6px; font-weight:700; }
.argwo-ads-readout { display:grid; grid-template-columns:92px 1fr; gap:2px 8px; }
.argwo-ads-readout > span:nth-child(odd) { opacity:.62; }
.argwo-ads-readout > span:nth-child(even) { overflow-wrap:anywhere; font-family:var(--font-monospace,monospace); }
.argwo-ads-warning { padding:7px 9px; border-left:2px solid rgba(230,90,90,.75); background:rgba(160,50,50,.12);
  line-height:1.45; border-radius:3px; }
.argwo-ads-quat { font-size:10px; opacity:.8; overflow-wrap:anywhere; }
`;
    let node = null;

    function injectStyles() {
        if (node && node.isConnected) return;
        node = document.createElement('style');
        node.id = ARGWO.STYLE_ID;
        node.textContent = CSS;
        document.head.append(node);
    }

    function removeStyles() {
        if (node) node.remove();
        node = null;
        document.getElementById(ARGWO.STYLE_ID)?.remove();
    }

    ARGWO.uiStyles = Object.freeze({ injectStyles, removeStyles, CSS });
})(typeof globalThis !== 'undefined' ? globalThis : this);

// ---- src/ui/about.js ----
/* Read-only reference dialogs. They do not mutate a project. */
(function (global) {
    'use strict';

    const ARGWO = global.ARGWO = global.ARGWO || {};

    function show(title, message, width) {
        if (typeof global.Blockbench === 'undefined') return;
        global.Blockbench.showMessageBox({
            title,
            message,
            width: width || 560,
            buttons: ['OK']
        });
    }

    function showAbout() {
        show(
            ARGWO.PLUGIN_TITLE + ' — Blockbench companion',
            'Version ' + ARGWO.VERSION + ' (ARG authoring workspace)\n\n'
            + 'This release adds the ARG Animated Model New Tab entry, which creates a native Bedrock Entity project with the ARG base root and display document, and the ARG ADS workspace, a real Blockbench mode that previews the actual AdsConstraint retention math on the loaded weapon with isolated preview transforms. Native Display synchronization, the seven ARG contexts and display JSON import/export remain available.\n\n'
            + 'The plugin changes the ARG display configuration, the seven ARG-owned native Display contexts and temporary preview clones only. It does not modify geometry, polygon meshes, bones, animations, UVs or textures. The complete weapon exporter remains planned.\n\n'
            + 'Official mod id: ' + ARGWO.MOD.id + '\n'
            + 'Target Minecraft: ' + ARGWO.MOD.minecraftVersion
        );
    }

    function showDisplayReference() {
        const lines = ARGWO.display.CONTEXTS.map(context =>
            '* ' + context.id + ' — ' + context.label + ' (' + context.renderMode + ')\n  ' + context.note
        );
        show(
            'Display JSON reference',
            'The mod reads display documents from assets/<namespace>/display/... and resolves model, texture and animations from the same content pack.\n\n'
            + 'Document keys: ' + ARGWO.display.DOCUMENT_KEYS.join(', ') + '\n'
            + 'Legacy alias: ' + ARGWO.display.LEGACY_DISPLAY_KEY + '\n'
            + 'Transform fields: ' + ARGWO.display.TRANSFORM_FIELDS.join(', ') + '\n\n'
            + 'Contexts:\n' + lines.join('\n')
            + '\n\nTranslation is in 1/16 block. Rotation is degrees, composed Z then Y then X. Scale is applied after rotation.'
        );
    }

    function showAdsReference() {
        const ads = ARGWO.ads.ADS;
        show(
            'ADS Constraint reference',
            'Master bone: ' + ads.bones.master + '\n'
            + 'Retention bone: ' + ads.bones.retention + '\n'
            + 'Camera bone: ' + ads.bones.camera + '\n'
            + 'Placement anchors: ' + ads.bones.hipPlacement + ' -> ' + ads.bones.aimPlacement + '\n\n'
            + ads.correction.formula + '\n'
            + ads.correction.progress + '\n\n'
            + 'Rotation retention: ' + ads.correction.rotationRetention + '\n'
            + 'Position retention: ' + ads.correction.positionRetention + '\n'
            + 'Scale: ' + ads.correction.scale + '\n\n'
            + 'Reload rule: ' + ads.reloadRule.summary + '\n'
            + ads.reloadRule.entryOrder + '\n'
            + ads.reloadRule.release + '\n'
            + ads.reloadRule.returnFade + '\n\n'
            + 'Sustained recoil: ' + ads.sustainedRecoil.summary
        );
    }

    function showAnimationReference() {
        const animation = ARGWO.animation.ANIMATION;
        show(
            'Animation reference',
            'The companion reads existing Bedrock animation groups; it never rewrites them.\n\n'
            + 'Animation keys: ' + animation.animationKeys.join(', ') + '\n'
            + 'Channels: ' + animation.channelKinds.join(', ') + '\n\n'
            + 'Interpolation:\n* ' + animation.interpolation.linear
            + '\n* ' + animation.interpolation.catmullRom
            + '\n* ' + animation.interpolation.keyframeValue
            + '\n* ' + animation.interpolation.missingChannel
            + '\n\nReload clips:\n* ' + animation.reload.normal + '\n* ' + animation.reload.empty
            + '\n* ' + animation.reload.retention
        );
    }

    function showExportPlan() {
        const plan = ARGWO.exporter.EXPORT;
        const outputs = plan.individual.map(item => '* ' + item.id + ' (' + item.suffix + ') — ' + item.source);
        show(
            'Complete weapon export plan',
            'Display JSON export is active in the ARG Display panel. The complete geometry/animation/texture/ZIP exporter is planned.\n\n'
            + outputs.join('\n')
            + '\n\nComplete export: ' + plan.complete.layout + ' packaged as ' + plan.complete.archive + ' after confirmation.\n\n'
            + 'Safety rules:\n* ' + plan.safety.join('\n* ')
        );
    }

    ARGWO.uiDialogs = Object.freeze({
        showAbout,
        showDisplayReference,
        showAdsReference,
        showAnimationReference,
        showExportPlan
    });
})(typeof globalThis !== 'undefined' ? globalThis : this);

// ---- src/ui/menu.js ----
/* Dedicated menu and its actions. */
(function (global) {
    'use strict';

    const ARGWO = global.ARGWO = global.ARGWO || {};

    function createActions(runtime) {
        const isArgProject = () => Boolean(ARGWO.argProject && ARGWO.argProject.isArgProject(global.Project));
        return [
            new global.Action('arg_weaponry_open_panel', {
                name: 'Open ARG Weaponry Panel',
                description: 'Show the ARG Weaponry Workshop Origins compatibility and research panel.',
                icon: 'view_in_ar',
                condition: isArgProject,
                click() { runtime.openPanel(); }
            }),
            new global.Action('arg_weaponry_hide_panel', {
                name: 'Hide ARG Weaponry Panel',
                description: 'Fold the ARG Weaponry Workshop Origins panel without touching the project.',
                icon: 'visibility_off',
                condition: isArgProject,
                click() { runtime.hidePanel(); }
            }),
            new global.Action('arg_weaponry_open_ads_workspace', {
                name: 'Open ARG ADS Workspace',
                description: 'Switch to the ARG ADS mode and inspect the live ADS constraint on the current weapon.',
                icon: ARGWO.ADS_ICON,
                condition: isArgProject,
                click() { runtime.openAdsWorkspace(); }
            }),
            new global.Action('arg_weaponry_new_arg_model', {
                name: 'New ARG Animated Model',
                description: 'Create a new Bedrock Entity weapon project configured for ARG Weaponry Workshop Origins.',
                icon: ARGWO.ADS_ICON,
                click() { runtime.newArgModel(); }
            }),
            new global.Action('arg_weaponry_convert_project', {
                name: 'Convert Project to ARG Animated Model',
                description: 'Mark the active Bedrock Entity project as an ARG Animated Model without changing geometry, textures, bones or animations.',
                icon: 'published_with_changes',
                condition: () => Boolean(global.Project && global.Format),
                click() { runtime.convertProject(); }
            }),
            new global.Action('arg_weaponry_import_display', {
                name: 'Import ARG Display JSON',
                description: 'Load an existing ARG Weaponry display document into the editor.',
                icon: 'file_upload',
                condition: isArgProject,
                click() { runtime.importDisplayJson(); }
            }),
            new global.Action('arg_weaponry_export_display', {
                name: 'Export ARG Display JSON',
                description: 'Export the current ARG display document without touching geometry or animations.',
                icon: 'file_download',
                condition: isArgProject,
                click() { runtime.exportDisplayJson(); }
            }),
            new global.Action('arg_weaponry_check_compatibility', {
                name: 'Check Weapon Project Compatibility',
                description: 'Inspect the current Bedrock project against the ARG model, animation and ADS contracts.',
                icon: 'fact_check',
                condition: isArgProject,
                click() { runtime.showCompatibilityDialog(); }
            }),
            new global.Action('arg_weaponry_copy_report', {
                name: 'Copy Compatibility Report',
                description: 'Copy the current compatibility report to the clipboard.',
                icon: 'content_copy',
                condition: isArgProject,
                click() { runtime.copyCompatibilityReport(); }
            }),
            new global.Action('arg_weaponry_display_reference', {
                name: 'Display JSON Reference',
                description: 'Show the actual ARG display contexts and transform rules.',
                icon: 'view_in_ar',
                click() { ARGWO.uiDialogs.showDisplayReference(); }
            }),
            new global.Action('arg_weaponry_ads_reference', {
                name: 'ADS / ads_offset Reference',
                description: 'Show the actual AdsConstraint rule and reload semantics.',
                icon: 'timeline',
                click() { ARGWO.uiDialogs.showAdsReference(); }
            }),
            new global.Action('arg_weaponry_animation_reference', {
                name: 'Animation Reference',
                description: 'Show the Bedrock animation and reload clip contract.',
                icon: 'animation',
                click() { ARGWO.uiDialogs.showAnimationReference(); }
            }),
            new global.Action('arg_weaponry_export_plan', {
                name: 'Export Plan',
                description: 'Show the planned individual and complete weapon export structure.',
                icon: 'archive',
                click() { ARGWO.uiDialogs.showExportPlan(); }
            }),
            new global.Action('arg_weaponry_about', {
                name: 'About ARG Weaponry Workshop Origins',
                description: 'Plugin version, phase scope and safety notes.',
                icon: 'info',
                click() { ARGWO.uiDialogs.showAbout(); }
            })
        ];
    }

    function createMenu(actions) {
        const byId = {};
        for (const action of actions) byId[action.id] = action;
        const menu = new global.BarMenu(ARGWO.MENU_ID, [
            byId.arg_weaponry_open_panel,
            byId.arg_weaponry_hide_panel,
            '_',
            byId.arg_weaponry_open_ads_workspace,
            byId.arg_weaponry_new_arg_model,
            byId.arg_weaponry_convert_project,
            '_',
            byId.arg_weaponry_import_display,
            byId.arg_weaponry_export_display,
            '_',
            byId.arg_weaponry_check_compatibility,
            byId.arg_weaponry_copy_report,
            '_',
            byId.arg_weaponry_display_reference,
            byId.arg_weaponry_ads_reference,
            byId.arg_weaponry_animation_reference,
            byId.arg_weaponry_export_plan,
            '_',
            byId.arg_weaponry_about
        ], {
            name: 'ARG Weaponry',
            icon: 'view_in_ar'
        });
        if (typeof global.MenuBar !== 'undefined' && global.MenuBar.addMenu) {
            global.MenuBar.addMenu(menu, 'tools');
        }
        return menu;
    }

    ARGWO.uiMenu = Object.freeze({ createActions, createMenu });
})(typeof globalThis !== 'undefined' ? globalThis : this);

// ---- src/ui/panel.js ----
/* The main native Blockbench panel. Presentation only; every decision belongs to core modules. */
(function (global) {
    'use strict';

    const ARGWO = global.ARGWO = global.ARGWO || {};

    function createPanelComponent(runtime) {
        return {
            data() {
                return { revision: runtime.revision };
            },
            computed: {
                report() {
                    this.revision;
                    return runtime.snapshot();
                },
                compatibility() {
                    return this.report.analysis;
                },
                snapshot() {
                    return this.report.snapshot;
                },
                settings() {
                    this.revision;
                    return runtime.settingValues();
                },
                showDetails() {
                    return this.settings.arg_weaponry_show_research_details !== false;
                },
                statusClass() {
                    return 'argwo-status ' + this.compatibility.tone;
                },
                contextChips() {
                    return ARGWO.display.EDITABLE_CONTEXT_IDS;
                },
                meshyStatus() {
                    this.revision;
                    return ARGWO.meshy ? ARGWO.meshy.status(global.Project) : null;
                },
                meshyLabel() {
                    return ARGWO.meshy ? ARGWO.meshy.label(global.Project) : 'Unavailable';
                },
                meshyMeshWarning() {
                    const status = this.meshyStatus;
                    if (!status || status.active || !status.polygonMeshCount) return '';
                    return status.polygonMeshCount + ' polygon mesh' + (status.polygonMeshCount === 1 ? '' : 'es')
                        + ' in this project depend on Meshy. ARG preserves the original mesh data and never deletes, '
                        + 'flattens or replaces it, but polygon mesh display, authoring and Bedrock poly_mesh export '
                        + 'require the meshy plugin.';
                }
            },
            methods: {
                refresh() {
                    runtime.refresh();
                },
                copyReport() {
                    runtime.copyCompatibilityReport();
                },
                checkCompatibility() {
                    runtime.showCompatibilityDialog();
                },
                openDisplay() {
                    ARGWO.uiDialogs.showDisplayReference();
                },
                openAdsWorkspace() {
                    runtime.openAdsWorkspace();
                },
                newArgModel() {
                    runtime.newArgModel();
                },
                openAds() {
                    ARGWO.uiDialogs.showAdsReference();
                },
                openAnimation() {
                    ARGWO.uiDialogs.showAnimationReference();
                },
                openExportPlan() {
                    ARGWO.uiDialogs.showExportPlan();
                },
                toggleRequireBase(event) {
                    runtime.setSetting('arg_weaponry_require_base_bone', event.target.checked);
                },
                toggleDetails(event) {
                    runtime.setSetting('arg_weaponry_show_research_details', event.target.checked);
                }
            },
            template: `
<div class="argwo-panel">
  <div class="argwo-hero">
    <div class="argwo-title">ARG Weaponry Workshop Origins</div>
    <div class="argwo-subtitle">Blockbench companion · native Display bridge ${ARGWO.VERSION}</div>
  </div>

  <div :class="statusClass">
    <div class="argwo-status-title">{{ compatibility.title }}</div>
    <div class="argwo-status-message">{{ compatibility.message }}</div>
  </div>

  <div class="argwo-section">Polygon meshes · Meshy</div>
  <div class="argwo-grid" v-if="meshyStatus">
    <div class="argwo-key">Meshy plugin</div>
    <div class="argwo-value">{{ meshyLabel }}</div>
    <div class="argwo-key">Plugin id</div>
    <div class="argwo-value">{{ meshyStatus.pluginId }}</div>
    <div class="argwo-key">Format.meshes</div>
    <div class="argwo-value">{{ meshyStatus.active ? 'enabled' : 'disabled' }}</div>
    <div class="argwo-key">Mesh elements</div>
    <div class="argwo-value">{{ meshyStatus.polygonMeshCount }}</div>
  </div>
  <div v-if="meshyStatus && !meshyStatus.active" class="argwo-notes">
    Meshy is optional for ARG core features but is required to author/export Bedrock polygon
    meshes. Install or enable the <b>meshy</b> plugin; ARG never toggles <b>Format.meshes</b> itself.
  </div>
  <div v-if="meshyMeshWarning" class="argwo-status warn">
    <div class="argwo-status-title">Meshy-dependent geometry</div>
    <div class="argwo-status-message">{{ meshyMeshWarning }}</div>
  </div>

  <div class="argwo-section">Project compatibility</div>
  <div class="argwo-grid">
    <template v-for="row in compatibility.details" :key="row[0]">
      <div class="argwo-key">{{ row[0] }}</div>
      <div class="argwo-value">{{ row[1] }}</div>
    </template>
  </div>

  <div v-if="compatibility.warnings.length" class="argwo-notes">
    <div v-for="warning in compatibility.warnings" :key="warning">{{ warning }}</div>
  </div>
  <div v-if="compatibility.missing.length" class="argwo-notes">
    Missing contract: <b>{{ compatibility.missing.join(', ') }}</b>
  </div>

  <div class="argwo-actions">
    <button @click="refresh">Refresh</button>
    <button @click="checkCompatibility">Check</button>
    <button @click="copyReport">Copy report</button>
  </div>

  <template v-if="showDetails">
    <div class="argwo-section">Display contexts</div>
    <div>
      <span v-for="id in contextChips" :key="id" class="argwo-chip">{{ id }}</span>
    </div>

    <div class="argwo-section">Project notes</div>
    <div class="argwo-notes">
      Bedrock entity models are read through Blockbench's native format. Polygon mesh geometry is preserved by that
      pipeline; this plugin does not introduce a second model format.
    </div>
    <div class="argwo-notes">
      ADS follows the mod's actual AdsConstraint: <b>ads_offset</b> is a retention value, and reload clips own their own
      authored retention. Open the ARG ADS workspace to preview the live constraint on the loaded weapon.
    </div>

    <div class="argwo-actions">
      <button @click="openAdsWorkspace">Open ARG ADS Workspace</button>
      <button @click="newArgModel">New ARG Animated Model</button>
      <button @click="openDisplay">Display reference</button>
      <button @click="openAds">ADS reference</button>
      <button @click="openAnimation">Animation reference</button>
      <button @click="openExportPlan">Export plan</button>
    </div>

    <div class="argwo-muted">
      ARG Display is the <b>ARG Display</b> workspace tab in the main toolbar. It opens Blockbench's native
      Display editor with the ARG companion panel; there is no second transform editor.
    </div>

    <label class="argwo-muted">
      <input type="checkbox" :checked="settings.arg_weaponry_require_base_bone !== false"
             @change="toggleRequireBase"> Require the ARG base bone
    </label>
    <label class="argwo-muted">
      <input type="checkbox" :checked="settings.arg_weaponry_show_research_details !== false"
             @change="toggleDetails"> Show research details
    </label>
    <div class="argwo-muted">
      Default namespace: <b>{{ settings.arg_weaponry_default_namespace || 'arg_pack' }}</b>
    </div>
  </template>

  <div class="argwo-muted">
    Scope: Blockbench's native Display panel is the display transform editor, ARG ADS previews the real AdsConstraint
    math on an isolated clone, and display JSON import/export is available. The complete weapon exporter remains planned.
  </div>
</div>`
        };
    }

    function createPanel(runtime) {
        return new global.Panel(ARGWO.PANEL_ID, {
            name: 'ARG Weaponry',
            icon: 'view_in_ar',
            optional: true,
            growable: true,
            resizable: true,
            min_height: 220,
            default_position: {
                slot: 'right_bar',
                height: 480
            },
            condition: () => Boolean(ARGWO.argProject && ARGWO.argProject.isArgProject(global.Project)),
            component: createPanelComponent(runtime)
        });
    }

    ARGWO.uiPanel = Object.freeze({ createPanel, createPanelComponent });
})(typeof globalThis !== 'undefined' ? globalThis : this);

// ---- src/ui/displayPanelTemplate.js ----
/* Template for the compact ARG Display companion panel. No transform inputs live here. */
(function (global) {
    'use strict';
    const ARGWO = global.ARGWO = global.ARGWO || {};
    ARGWO.displayPanelTemplate = `
<div class="argwo-display-panel">
  <div class="argwo-display-header">
    <div>
      <div class="argwo-title">ARG Display</div>
      <div class="argwo-subtitle">ARG Weaponry Workshop Origins · companion for the <b>ARG Display</b> workspace tab (native Blockbench Display editor)</div>
    </div>
    <span class="argwo-badge" :class="{on: badge.on}">{{ badge.text }}</span>
  </div>

  <div v-if="!hasProject" class="argwo-status neutral">
    <div class="argwo-status-title">No project open</div>
    <div class="argwo-status-message">Load an ARG Weaponry Bedrock Entity model first.</div>
  </div>
  <div v-else-if="!supported" class="argwo-status bad">
    <div class="argwo-status-title">Unsupported project</div>
    <div class="argwo-status-message">ARG display editing requires Blockbench's Bedrock Entity Model format. GeckoLib and converted projects are not accepted.</div>
  </div>

  <template v-if="hasProject && supported">
    <div class="argwo-display-toolbar">
      <button @click="alignNative">ARG &#8594; Display</button>
      <button @click="readNative">Use native values</button>
      <button @click="refreshViewport">Refresh view</button>
      <button @click="importFile">Import JSON</button>
      <button @click="exportFile">Export JSON</button>
    </div>

    <label class="argwo-muted">
      <input type="checkbox" :checked="syncEnabled" @change="toggleSync">
      Synchronize native Display edits into the ARG document
    </label>

    <div class="argwo-section">Native Display workspace</div>
    <div class="argwo-grid">
      <div class="argwo-key">Workspace</div>
      <div class="argwo-value">{{ nativeStatus.inDisplayMode ? 'Active · Blockbench Display' : 'Not open' }}</div>
      <div class="argwo-key">Native context</div>
      <div class="argwo-value">{{ nativeStatus.nativeSlot || '—' }}</div>
      <div class="argwo-key">ARG context</div>
      <div class="argwo-value">{{ nativeStatus.argContext || 'Not an ARG context' }}</div>
      <div class="argwo-key">Rotation order</div>
      <div class="argwo-value">{{ nativeStatus.rotationOrder }} · T · Rz · Ry · Rx · S</div>
    </div>
    <div class="argwo-muted">
      Translation, rotation and scale are edited only in Blockbench's native Display panel.
      This panel never duplicates those controls. While active, the native viewport uses the ARG
      Rz·Ry·Rx rotation order, the authored 1/16-block translation values and Blockbench's model
      origin (the block centre, (0, 8, 0) in the geometry).
    </div>

    <div class="argwo-section">ARG contexts</div>
    <div class="argwo-context-list">
      <button v-for="row in contexts" :key="row.id" class="argwo-context-chip"
              :class="{active: row.active, configured: row.configured, hid: row.collapsed}"
              :title="row.note" @click="goToContext(row.id)">{{ row.id }}</button>
    </div>
    <div class="argwo-muted">Click a context to switch Blockbench's own native context selector. Active context: <b>{{ selectedContext }}</b>. {{ contextInfo.note }}</div>

    <div class="argwo-readonly">
      <div v-for="row in summaryRows" :key="row.field" class="argwo-readonly-row">
        <span class="argwo-key">{{ row.label }}</span>
        <span :class="row.declared ? 'argwo-value' : 'argwo-muted'">{{ row.text }}</span>
        <span class="argwo-chip">{{ row.declared ? 'in ARG' : 'omitted' }}</span>
      </div>
    </div>
    <div class="argwo-muted">Read-only. Omitted fields stay omitted in the exported JSON; the native default is shown for reference.</div>

    <div v-if="collapsed" class="argwo-status warn">
      <div class="argwo-status-title">Zero scale</div>
      <div class="argwo-status-message">At least one scale axis is zero, so this context is hidden in ARG Weaponry. Blockbench draws it at a tiny scale in its viewport.</div>
    </div>

    <div v-if="warnings.length" class="argwo-notes">
      <div v-for="warning in warnings" :key="warning">{{ warning }}</div>
    </div>
    <div v-if="lastMessage" :class="'argwo-status ' + lastTone">
      <div class="argwo-status-message">{{ lastMessage }}</div>
    </div>

    <div class="argwo-section">Resource identifiers</div>
    <div class="argwo-resource-grid">
      <label>Animations</label><input class="argwo-text" :value="resource('animations')" @change="setResource('animations', $event)" placeholder="arg_pack:weapons/path/to/weapon">
      <label>Model</label><input class="argwo-text" :value="resource('model')" @change="setResource('model', $event)" placeholder="arg_pack:weapons/path/to/weapon">
      <label>Texture</label><input class="argwo-text" :value="resource('texture')" @change="setResource('texture', $event)" placeholder="arg_pack:weapons/path/to/weapon">
      <label>Slot texture</label><input class="argwo-text" :value="resource('slot')" @change="setResource('slot', $event)" placeholder="arg_pack:gui/hud/slots/weapon">
    </div>

    <div class="argwo-section">Configured contexts</div>
    <div>
      <span v-for="id in configuredContexts" :key="id" class="argwo-chip">{{ id }}</span>
      <span v-if="!configuredContexts.length" class="argwo-muted">None yet — edit a transform in the native Display panel or import JSON.</span>
    </div>

    <div class="argwo-muted">
      The ARG document is stored in the project property <b>arg_weaponry_display</b>. Geometry, polygon meshes, bones, UVs, textures and animations are never modified.
      Export writes exactly the seven ARG contexts and skips Blockbench-only metadata (rotation_pivot, scale_pivot, mirror).
    </div>
    <div class="argwo-muted">
      Native settings are Blockbench data. ARG owns the seven supported contexts while this plugin is active; first-person and embedded contexts are never mapped into ARG.
    </div>
  </template>
</div>`;
})(typeof globalThis !== 'undefined' ? globalThis : this);

// ---- src/ui/displayPanel.js ----
/*
 * Compact ARG companion panel for Blockbench's native Display editor.
 * Presentation only. It intentionally contains no transform sliders or numeric transform inputs:
 * Blockbench's native Display panel is the single transform editor.
 */
(function (global) {
    'use strict';

    const ARGWO = global.ARGWO = global.ARGWO || {};

    function createPanelComponent(runtime) {
        return {
            data() {
                return { revision: runtime.revision };
            },
            computed: {
                editor() { return runtime.displayEditor; },
                config() { this.revision; return this.editor.config; },
                hasProject() { this.revision; return Boolean(global.Project); },
                supported() {
                    this.revision;
                    return Boolean(global.Project && global.Format && global.Format.id === 'bedrock');
                },
                contexts() { this.revision; return this.editor.contexts(); },
                selectedContext() { this.revision; return this.editor.selectedContext; },
                contextInfo() { this.revision; return this.editor.contextInfo(); },
                nativeStatus() { this.revision; return this.editor.nativeStatus(); },
                summaryRows() { this.revision; return this.editor.fieldSummary(); },
                configuredContexts() { this.revision; return this.editor.configuredContexts(); },
                warnings() { this.revision; return this.editor.warnings(); },
                collapsed() { this.revision; return this.editor.collapsed(); },
                syncEnabled() { this.revision; return this.editor.syncEnabled; },
                lastMessage() { this.revision; return this.editor.lastMessage; },
                lastTone() { this.revision; return this.editor.lastTone; },
                badge() {
                    if (!this.syncEnabled) return { text: 'OFF', on: false };
                    if (this.nativeStatus.inDisplayMode) return { text: 'NATIVE', on: true };
                    return { text: 'SYNC', on: true };
                }
            },
            methods: {
                resource(key) { this.revision; return this.editor.resource(key); },
                setResource(key, event) { this.editor.setResource(key, event.target.value); },
                toggleSync(event) { this.editor.setSyncEnabled(event.target.checked); },
                goToContext(id) { this.editor.goToContext(id); },
                alignNative() { this.editor.alignNative(); },
                readNative() { this.editor.readNative(); },
                refreshViewport() { this.editor.refreshViewport(); },
                importFile() { this.editor.importFile(); },
                exportFile() { this.editor.exportFile(); }
            },
            template: ARGWO.displayPanelTemplate
        };
    }

    function createPanel(runtime) {
        return new global.Panel(ARGWO.DISPLAY_PANEL_ID, {
            name: 'ARG Display',
            icon: 'tune',
            optional: true,
            growable: true,
            resizable: true,
            min_height: 320,
            default_position: { slot: 'right_bar', height: 620 },
            condition: () => Boolean(ARGWO.argProject && ARGWO.argProject.isArgProject(global.Project)),
            component: createPanelComponent(runtime)
        });
    }

    ARGWO.uiDisplayPanel = Object.freeze({ createPanel, createPanelComponent });
})(typeof globalThis !== 'undefined' ? globalThis : this);

// ---- src/ui/adsPanelTemplate.js ----
/* Template for the ARG ADS workspace panel. */
(function (global) {
    'use strict';
    const ARGWO = global.ARGWO = global.ARGWO || {};
    ARGWO.adsPanelTemplate = `
<div class="argwo-display-panel argwo-ads-panel">
  <div class="argwo-display-header">
    <div>
      <div class="argwo-title">ARG ADS</div>
      <div class="argwo-subtitle">ARG Weaponry Workshop Origins · constrained aim preview</div>
    </div>
    <span class="argwo-badge" :class="{on: state.active}">{{ state.active ? 'PREVIEW' : 'IDLE' }}</span>
  </div>

  <div v-if="!hasProject" class="argwo-status neutral">
    <div class="argwo-status-title">No project open</div>
    <div class="argwo-status-message">Open an ARG Weaponry Bedrock Entity model to use the ARG ADS workspace.</div>
  </div>
  <div v-else-if="!supported" class="argwo-status bad">
    <div class="argwo-status-title">Unsupported project</div>
    <div class="argwo-status-message">ARG ADS requires Blockbench's Bedrock Entity Model format.</div>
  </div>

  <template v-if="hasProject && supported">
    <div class="argwo-display-toolbar">
      <button @click="hipFire" :class="{active: state.progress === 0}">Hip-fire</button>
      <button @click="ads" :class="{active: state.progress === 1}">ADS</button>
      <button @click="resetPreview">Reset preview</button>
      <button @click="defaultPose">Default pose</button>
      <button @click="refreshPreview">Refresh preview</button>
      <button @click="closeWorkspace">Return to Edit</button>
    </div>

    <div class="argwo-section">ADS progress · eased [0, 1]</div>
    <div class="argwo-ads-progress">
      <input type="range" min="0" max="100" step="0.1" :value="progressPercent" @input="onProgressRange">
      <input class="argwo-number" type="number" min="0" max="100" step="0.1" :value="progressPercent" @change="onProgressNumber">
      <span class="argwo-muted">%</span>
    </div>
    <div class="argwo-muted">
      This value is the actual eased ADS progress the Java constraint consumes. Hip-fire is 0, full ADS is 1.
    </div>

    <div class="argwo-section">Animation · native preview</div>
    <select :value="state.animationUuid" @change="onAnimation">
      <option value="">Default authored pose (no animation)</option>
      <option v-for="animation in state.animations" :key="animation.uuid" :value="animation.uuid">{{ animation.name }}</option>
    </select>
    <div v-if="state.animationUuid && state.animationLength > 0" class="argwo-ads-progress">
      <input type="range" min="0" :max="state.animationLength" step="0.01" :value="state.time" @input="onTimeRange">
      <input class="argwo-number" type="number" min="0" :max="state.animationLength" step="0.01" :value="state.time" @change="onTimeNumber">
      <span class="argwo-muted">s</span>
    </div>
    <div v-if="state.animationUuid && state.animationLength > 0" class="argwo-ads-progress argwo-ads-playback">
      <button @click="togglePlayback">{{ state.playing ? 'Pause' : 'Play' }}</button>
      <button @click="restartPlayback">Restart</button>
      <span class="argwo-muted">{{ timeText }}</span>
    </div>
    <div class="argwo-muted">
      Samples the selected authored clip with Blockbench's own animation interpolation. Play/Pause and timeline scrubbing
      update the ADS preview without changing keyframes or project data. The Java runtime's idle/reload/aim layer selection and
      cross-fades are not simulated in this preview; the retention and ADS correction are.
    </div>

    <div class="argwo-section">Camera · Link Camera to Preview</div>
    <div v-if="state.cameraLink.available" class="argwo-muted">
      <template v-if="state.cameraLink.linked">
        Linked to <b>{{ state.cameraLink.name || 'camera' }}</b> through the Cameras plugin. The ADS preview follows that
        camera's position, rotation and FOV; clearing the link restores the normal ADS framing.
      </template>
      <template v-else>
        No camera is linked to this preview. Select a camera and use <b>Link Camera to Preview</b> in the Cameras plugin;
        the ADS preview will follow it automatically.
      </template>
    </div>
    <div v-else class="argwo-muted">
      The Cameras plugin is not active. The ADS preview uses its normal framing.
    </div>

    <div v-if="report" class="argwo-section">Retention</div>
    <div v-if="report" class="argwo-grid">
      <div class="argwo-key">Clip kind</div>
      <div class="argwo-value">{{ report.animation.kind }} · {{ report.animation.name }}</div>
      <div class="argwo-key">Source</div>
      <div class="argwo-value">
        <select :value="state.retentionSource" @change="onRetention">
          <option value="auto">Auto · clip with ADS fallback</option>
          <option value="clip">Selected clip only</option>
          <option value="locked">Locked reload retention</option>
        </select>
      </div>
      <div class="argwo-key">Rotation</div>
      <div class="argwo-value">{{ vec(report.retentionRotation) }}</div>
      <div class="argwo-key">Position</div>
      <div class="argwo-value">{{ vec(report.retentionPosition) }}</div>
    </div>
    <div v-if="report" class="argwo-ads-readout">
      <span>ads_offset authored</span><span>{{ vec(report.adsOffsetAuthoredRotation) }}</span>
      <span>ads_offset sampled</span><span>{{ sampleText(report.offsetSample) }}</span>
      <span>Effective retention</span><span>{{ sampleText(report.effectiveOffset) }}</span>
    </div>
    <div v-if="report" class="argwo-actions">
      <button @click="lockReload">Lock reload retention</button>
      <button @click="clearLock">Clear lock</button>
    </div>
    <div v-if="report && report.animation.kind === 'reload'" class="argwo-status warn">
      <div class="argwo-status-title">Reload owns ads_offset</div>
      <div class="argwo-status-message">
        This reload clip's authored ads_offset is used directly. The idle-retention fallback is suspended, as in WeaponViewController.
        Use <b>Lock reload retention</b> and then switch to an idle/aim clip to inspect the return transition's retained value.
      </div>
    </div>
    <div v-if="report && report.animation.kind === 'action' && !report.offsetSample" class="argwo-status warn">
      <div class="argwo-status-title">Action without ads_offset</div>
      <div class="argwo-status-message">
        The selected action clip does not animate ads_offset. Auto mode uses the last sampled ADS retention, matching
        ViewController.preserveAdsRetention. A reload never uses this fallback.
      </div>
    </div>

    <div v-if="report" class="argwo-section">Bone inspection</div>
    <div v-if="report" class="argwo-ads-bone">
      <div class="argwo-ads-bone-title"><span>base</span><span class="argwo-chip">{{ report.base.present ? 'present' : 'missing' }}</span></div>
      <div class="argwo-ads-readout" v-if="report.base.present">
        <span>Authored rot</span><span>{{ vec(report.base.authoredRotation) }}</span>
        <span>Animated</span><span>{{ sampleText(report.base.animated) }}</span>
        <span>Corrected</span><span>{{ sampleText(report.base.corrected) }}</span>
        <span>Constraint</span><span>{{ report.base.changed ? 'applied' : 'unchanged' }}</span>
      </div>
    </div>
    <div v-if="report" class="argwo-ads-bone">
      <div class="argwo-ads-bone-title"><span>ads_offset</span><span class="argwo-chip">{{ report.adsOffset.present ? 'present' : 'missing' }}</span></div>
      <div class="argwo-ads-readout" v-if="report.adsOffset.present">
        <span>Authored rot</span><span>{{ vec(report.adsOffset.authoredRotation) }}</span>
        <span>Sampled</span><span>{{ sampleText(report.adsOffset.animated) }}</span>
        <span>Effective</span><span>{{ sampleText(report.adsOffset.effective) }}</span>
      </div>
    </div>
    <div v-if="report" class="argwo-ads-bone">
      <div class="argwo-ads-bone-title"><span>camera</span><span class="argwo-chip">{{ report.camera.present ? 'present' : 'missing' }}</span></div>
      <div v-if="report.camera.present" class="argwo-ads-readout">
        <span>Animated</span><span>{{ sampleText(report.camera.animated) }}</span>
        <span>Corrected</span><span>{{ sampleText(report.camera.corrected) }}</span>
        <span>Orientation D</span><span class="argwo-ads-quat">{{ quat(report.camera.orientation ? report.camera.orientation.orientationChange : null) }}</span>
        <span>View rotation</span><span class="argwo-ads-quat">{{ quat(report.camera.orientation ? report.camera.orientation.viewRotation : null) }}</span>
        <span>Position model</span><span>{{ report.camera.position ? vec(report.camera.position.model) : '—' }}</span>
        <span>Position blocks</span><span>{{ report.camera.position ? vec(report.camera.position.blocks) : '—' }}</span>
      </div>
      <div class="argwo-muted" v-if="report.camera.present">
        Camera correction drives the Minecraft camera, not weapon geometry. The preview exposes the same corrected values and
        quaternions without moving Blockbench's inspection camera.
      </div>
    </div>

    <div v-if="report" class="argwo-section">Camera constraint</div>
    <div v-if="report" class="argwo-grid">
      <div class="argwo-key">Enabled</div>
      <div class="argwo-value"><input type="checkbox" :checked="state.cameraEnabled" @change="onCameraEnabled"> {{ state.cameraEnabled ? 'yes' : 'no' }}</div>
      <div class="argwo-key">Retention</div>
      <div class="argwo-value">
        <select :value="state.cameraRetentionMode" @change="onCameraMode">
          <option value="ads_offset">Use ads_offset values</option>
          <option value="modifier">Use camera_constraint_modifier</option>
        </select>
      </div>
      <div class="argwo-key">Modifier</div>
      <div class="argwo-value">
        <input class="argwo-number" type="number" min="0" max="1" step="0.01"
               :value="state.cameraModifier" :disabled="state.cameraRetentionMode !== 'modifier'" @change="onCameraModifier">
      </div>
    </div>
    <div v-if="report" class="argwo-muted">
      With the ads_offset mode, the camera uses the same per-axis retention as the base bone. The modifier mode reproduces
      camera_constraint_modifier (for example the AK-74M weapon definition declares 0.5). Scale is never applied to the camera.
    </div>

    <div v-if="report" class="argwo-section">Placement anchors</div>
    <div v-if="report" class="argwo-grid">
      <div class="argwo-key">default_view</div>
      <div class="argwo-value">{{ anchorLine(report.placement.defaultView) }}</div>
      <div class="argwo-key">aiming_view</div>
      <div class="argwo-value">{{ anchorLine(report.placement.aimingView) }}</div>
      <div class="argwo-key">View scale</div>
      <div class="argwo-value">{{ report.placement.scale.toFixed(3) }} · ViewBoneTransform.SCALE</div>
      <div class="argwo-key">Blend move</div>
      <div class="argwo-value">{{ vec(report.placement.blended.translation) }}</div>
      <div class="argwo-key">Blend rot</div>
      <div class="argwo-value argwo-ads-quat">{{ quat(report.placement.blended.quaternion) }}</div>
    </div>

    <div v-if="report && report.warnings.length" class="argwo-notes">
      <div v-for="warning in report.warnings" :key="warning">{{ warning }}</div>
    </div>
    <div v-else-if="state.warnings.length" class="argwo-notes">
      <div v-for="warning in state.warnings" :key="warning">{{ warning }}</div>
    </div>
    <div v-if="state.lastMessage" :class="'argwo-status ' + state.lastTone">
      <div class="argwo-status-message">{{ state.lastMessage }}</div>
    </div>

    <div class="argwo-muted">
      ARG ADS uses an isolated clone of <b>Project.model_3d</b>. Original geometry, bones, UVs, textures and animation files are
      never modified. The authored + animated pose is copied from Blockbench's animators; the ADS correction is applied only to
      the preview clone.
    </div>
  </template>
</div>`;
})(typeof globalThis !== 'undefined' ? globalThis : this);

// ---- src/ui/adsPanel.js ----
/* ARG ADS workspace panel. Presentation only; all preview state lives in ads/workspace.js. */
(function (global) {
    'use strict';

    const ARGWO = global.ARGWO = global.ARGWO || {};

    function createPanelComponent(runtime) {
        return {
            data() {
                return { revision: runtime.revision };
            },
            computed: {
                editor() { return runtime.adsWorkspace; },
                state() { this.revision; return this.editor.inspect(); },
                report() { return this.state.report; },
                hasProject() { this.revision; return Boolean(global.Project); },
                supported() {
                    this.revision;
                    return Boolean(global.Project && global.Format && global.Format.id === 'bedrock');
                },
                progressPercent() {
                    return Math.round(this.state.progress * 1000) / 10;
                },
                retentionLabel() {
                    if (this.state.retentionSource === 'locked') return 'Locked reload retention';
                    if (this.state.retentionSource === 'clip') return 'Selected clip only';
                    return 'Auto · clip with ADS fallback';
                },
                timeText() {
                    const time = Number(this.state.time) || 0;
                    const length = Number(this.state.animationLength) || 0;
                    return time.toFixed(2) + ' / ' + length.toFixed(2) + ' s';
                }
            },
            methods: {
                vec(value) {
                    if (!Array.isArray(value) || value.length < 3) return '—';
                    return '[' + value.slice(0, 3).map(number =>
                        (Math.round(Number(number) * 1000) / 1000).toString()).join(', ') + ']';
                },
                sampleText(sample) {
                    if (!sample) return '—';
                    const parts = [];
                    if (sample.rotation) parts.push('R ' + this.vec(sample.rotation));
                    if (sample.position) parts.push('P ' + this.vec(sample.position));
                    if (sample.scale) parts.push('S ' + this.vec(sample.scale));
                    return parts.length ? parts.join(' · ') : '—';
                },
                quat(value) {
                    if (!Array.isArray(value) || value.length < 4) return '—';
                    return '[' + value.map(number => (Math.round(Number(number) * 10000) / 10000).toString()).join(', ') + ']';
                },
                anchorLine(anchor) {
                    if (!anchor || !anchor.exists) return 'missing';
                    return (anchor.loaded ? 'loaded' : 'not loaded')
                        + ' · pivot ' + this.vec(anchor.pivot)
                        + ' · rot ' + this.vec(anchor.rotationDegrees);
                },
                onProgressRange(event) { this.editor.setProgress(Number(event.target.value) / 100); },
                onProgressNumber(event) { this.editor.setProgress(Number(event.target.value) / 100); },
                onTimeRange(event) { this.editor.setTime(Number(event.target.value)); },
                onTimeNumber(event) { this.editor.setTime(Number(event.target.value)); },
                onAnimation(event) { this.editor.setAnimation(event.target.value); },
                togglePlayback() { this.editor.togglePlayback(); },
                restartPlayback() { this.editor.restartPlayback(); },
                onRetention(event) { this.editor.setRetentionSource(event.target.value); },
                onCameraEnabled(event) { this.editor.setCameraEnabled(event.target.checked); },
                onCameraMode(event) { this.editor.setCameraRetentionMode(event.target.value); },
                onCameraModifier(event) { this.editor.setCameraModifier(Number(event.target.value)); },
                hipFire() { this.editor.setHipFire(); },
                ads() { this.editor.setAds(); },
                resetPreview() { this.editor.resetPreview(); },
                defaultPose() { this.editor.returnToDefaultPose(); },
                refreshPreview() { this.editor.refreshPreview(); },
                lockReload() { this.editor.lockReloadRetention(); },
                clearLock() { this.editor.clearLockedRetention(); },
                closeWorkspace() { this.editor.close(); }
            },
            template: ARGWO.adsPanelTemplate
        };
    }

    function createPanel(runtime) {
        return new global.Panel(ARGWO.ADS_PANEL_ID, {
            name: 'ARG ADS',
            icon: ARGWO.ADS_ICON,
            optional: true,
            growable: true,
            resizable: true,
            min_height: 340,
            default_position: { slot: 'right_bar', height: 680 },
            condition: () => Boolean(ARGWO.argProject && ARGWO.argProject.isArgProject(global.Project)
                && global.Modes && global.Modes[ARGWO.ADS_MODE_ID]),
            component: createPanelComponent(runtime)
        });
    }

    ARGWO.uiAdsPanel = Object.freeze({ createPanel, createPanelComponent });
})(typeof globalThis !== 'undefined' ? globalThis : this);

// ---- src/core/runtime.js ----
/* Plugin lifecycle and the small amount of shared runtime state. */
(function (global) {
    'use strict';

    const ARGWO = global.ARGWO = global.ARGWO || {};

    const runtime = {
        loaded: false,
        revision: 0,
        settings: [],
        settingsById: {},
        actions: [],
        menu: null,
        panel: null,
        displayEditor: null,
        displayPanel: null,
        adsWorkspace: null,
        adsPanel: null,
        displayToolbar: null,
        listeners: [],

        load() {
            if (this.loaded) this.unload();
            ARGWO.uiStyles.injectStyles();
            ARGWO.argProject.register();
            ARGWO.newProjectEntry.register(this);
            this.displayEditor = ARGWO.createDisplayEditor(this);
            this.displayEditor.init();
            this.adsWorkspace = ARGWO.createAdsWorkspace(this);
            this.adsWorkspace.register();
            this.displayToolbar = ARGWO.displayToolbar.create(this);
            this.displayToolbar.install();
            this.settings = ARGWO.settings.createSettings((id, value) => this.onSettingChanged(id, value));
            this.settingsById = {};
            for (const setting of this.settings) this.settingsById[setting.id] = setting;
            this.actions = ARGWO.uiMenu.createActions(this);
            this.menu = ARGWO.uiMenu.createMenu(this.actions);
            this.panel = ARGWO.uiPanel.createPanel(this);
            this.displayPanel = ARGWO.uiDisplayPanel.createPanel(this);
            this.adsPanel = ARGWO.uiAdsPanel.createPanel(this);
            this.bindEvents();
            this.loaded = true;
            this.revision = 0;
            this.refresh();
            if (this.setting('arg_weaponry_open_panel_on_start') === true && this.isArgProject()) {
                setTimeout(() => this.openPanel(), 250);
            }
            console.log('[ARGWO] ' + ARGWO.PLUGIN_TITLE + ' v' + ARGWO.VERSION + ' loaded');
        },

        unload() {
            if (this.displayToolbar) {
                try { this.displayToolbar.dispose(); } catch (ignored) { /* modes may be closing */ }
            }
            if (this.adsWorkspace) {
                try { this.adsWorkspace.dispose(); } catch (ignored) { /* workspace may be closing */ }
            }
            if (this.displayEditor) {
                try { this.displayEditor.dispose(); } catch (ignored) { /* editor may be closing */ }
            }
            ARGWO.newProjectEntry.unregister();
            for (const handle of this.listeners) {
                try { handle.delete(); } catch (ignored) { /* already removed */ }
            }
            this.listeners = [];
            if (this.menu) {
                try { this.menu.delete(); } catch (ignored) { /* already removed */ }
            }
            for (const action of this.actions) {
                try { action.delete(); } catch (ignored) { /* already removed */ }
            }
            if (this.panel) {
                try { this.panel.delete(); } catch (ignored) { /* already removed */ }
            }
            if (this.displayPanel) {
                try { this.displayPanel.delete(); } catch (ignored) { /* already removed */ }
            }
            if (this.adsPanel) {
                try { this.adsPanel.delete(); } catch (ignored) { /* already removed */ }
            }
            for (const setting of this.settings) {
                try { setting.delete(); } catch (ignored) { /* already removed */ }
            }
            this.menu = null;
            this.panel = null;
            this.displayEditor = null;
            this.displayPanel = null;
            this.adsWorkspace = null;
            this.adsPanel = null;
            this.displayToolbar = null;
            this.actions = [];
            this.settings = [];
            this.settingsById = {};
            ARGWO.uiStyles.removeStyles();
            this.loaded = false;
            console.log('[ARGWO] ' + ARGWO.PLUGIN_TITLE + ' unloaded');
        },

        bindEvents() {
            if (typeof global.Blockbench === 'undefined' || !global.Blockbench.on) return;
            const refresh = () => {
                if (this.setting('arg_weaponry_auto_refresh_panel') !== false) this.refresh();
            };
            const events = 'select_project new_project close_project select_format update_project_settings add_group add_cube add_mesh finish_edit undo redo';
            this.listeners.push(global.Blockbench.on(events, refresh));
            this.listeners.push(global.Blockbench.on('select_project new_project close_project', () => {
                if (this.displayEditor) this.displayEditor.projectChanged();
            }));
            // The toolbar tab must follow the active project even when the optional panel
            // auto-refresh setting is off, so it is refreshed independently of that setting.
            this.listeners.push(global.Blockbench.on('select_project new_project close_project select_format', () => {
                if (!this.displayToolbar) return;
                try { this.displayToolbar.refresh(); } catch (ignored) { /* modes may be changing */ }
            }));
        },

        setting(id) {
            const setting = this.settingsById[id];
            return setting ? setting.value : undefined;
        },

        settingValues() {
            return ARGWO.settings.values(this.settings);
        },

        setSetting(id, value) {
            const setting = this.settingsById[id];
            if (setting) setting.set(value);
            this.refresh();
        },

        onSettingChanged() {
            this.refresh();
        },

        snapshot() {
            const requireBase = this.setting('arg_weaponry_require_base_bone') !== false;
            return ARGWO.compatibility.currentAnalysis({ requireBase });
        },

        refresh() {
            this.revision++;
            if (this.displayToolbar) {
                try { this.displayToolbar.refresh(); } catch (ignored) { /* modes may be changing */ }
            }
            const apply = () => {
                for (const panel of [this.panel, this.displayPanel, this.adsPanel]) {
                    if (!panel) continue;
                    try {
                        // Panel.update refreshes the host panel, while the companion component needs its
                        // declared revision touched so its computed report is re-evaluated. Do not unfold a
                        // panel the player explicitly hid.
                        if (!panel.folded) panel.update(true);
                        if (panel.vue) {
                            panel.vue.revision = this.revision;
                            if (panel.vue.$forceUpdate) panel.vue.$forceUpdate();
                        }
                    } catch (ignored) { /* panel may be closing */ }
                }
            };
            apply();
            // Vue can be between mount and render during a project/format event; apply once more on
            // the next task so the panel cannot stay on the previous project's status.
            if (typeof setTimeout === 'function') setTimeout(apply, 0);
        },

        isArgProject(project) {
            return Boolean(ARGWO.argProject && ARGWO.argProject.isArgProject(project || global.Project));
        },

        openPanel() {
            if (!this.panel || !this.isArgProject()) return;
            if (this.panel.folded) this.panel.fold(false);
            this.panel.update(true);
            if (typeof global.setActivePanel === 'function') global.setActivePanel(this.panel.id);
            if (this.panel.moveToFront) this.panel.moveToFront();
            this.refresh();
        },

        hidePanel() {
            if (!this.panel) return;
            this.panel.fold(true);
        },

        openDisplayPanel() {
            if (!this.displayPanel || !this.isArgProject()) return;
            if (this.displayPanel.folded) this.displayPanel.fold(false);
            this.displayPanel.update(true);
            if (typeof global.setActivePanel === 'function') global.setActivePanel(this.displayPanel.id);
            if (this.displayPanel.moveToFront) this.displayPanel.moveToFront();
            this.refresh();
        },

        openAdsPanel() {
            if (!this.adsPanel || !this.isArgProject()) return;
            if (this.adsPanel.folded) this.adsPanel.fold(false);
            this.adsPanel.update(true);
            if (typeof global.setActivePanel === 'function') global.setActivePanel(this.adsPanel.id);
            if (this.adsPanel.moveToFront) this.adsPanel.moveToFront();
            this.refresh();
        },

        openAdsWorkspace() {
            if (!this.isArgProject()) {
                global.Blockbench.showMessageBox({
                    title: 'ARG ADS',
                    message: 'This is not an ARG Weaponry project. Open an ARG Animated Model or an existing ARG weapon project.',
                    buttons: ['OK'],
                    width: 460
                });
                return;
            }
            if (!global.Project || !global.Format || global.Format.id !== 'bedrock') {
                global.Blockbench.showMessageBox({
                    title: 'ARG ADS',
                    message: 'Open a Bedrock Entity weapon project before starting the ARG ADS workspace.',
                    buttons: ['OK'],
                    width: 460
                });
                return;
            }
            if (this.adsWorkspace) this.adsWorkspace.open();
            this.openAdsPanel();
        },

        newArgModel() {
            if (ARGWO.newProjectEntry) ARGWO.newProjectEntry.create(this);
        },

        convertProject() {
            if (ARGWO.projectConversion) ARGWO.projectConversion.convert(this);
        },

        importDisplayJson() {
            if (this.displayEditor) this.displayEditor.importFile();
        },

        exportDisplayJson() {
            if (this.displayEditor) this.displayEditor.exportFile();
        },

        showCompatibilityDialog() {
            if (!this.isArgProject()) return;
            const current = this.snapshot();
            const message = ARGWO.compatibility.reportText(current.snapshot, current.analysis);
            global.Blockbench.showMessageBox({
                title: 'ARG Weaponry — project compatibility',
                message,
                width: 620,
                buttons: ['OK']
            });
        },

        copyCompatibilityReport() {
            if (!this.isArgProject()) return;
            const current = this.snapshot();
            const text = ARGWO.compatibility.reportText(current.snapshot, current.analysis);
            const done = () => {
                if (global.Blockbench && global.Blockbench.showQuickMessage) {
                    global.Blockbench.showQuickMessage('Compatibility report copied', 1200);
                }
            };
            if (global.navigator && global.navigator.clipboard && global.navigator.clipboard.writeText) {
                global.navigator.clipboard.writeText(text).then(done).catch(() => fallbackCopy(text, done));
            } else {
                fallbackCopy(text, done);
            }
        }
    };

    function fallbackCopy(text, done) {
        const area = document.createElement('textarea');
        area.value = text;
        area.style.position = 'fixed';
        area.style.opacity = '0';
        document.body.append(area);
        area.select();
        try { document.execCommand('copy'); } catch (ignored) { /* clipboard unavailable */ }
        area.remove();
        done();
    }

    ARGWO.runtime = runtime;
})(typeof globalThis !== 'undefined' ? globalThis : this);

// ---- src/plugin-main.js ----
/*
 * Blockbench entry point. Build output is the repository-root plugin.js file.
 * Scope: registration, lifecycle, menu, settings, compatibility panel, research dialogs, native
 * Display synchronization, the ARG Animated Model New Tab entry, the ARG ADS workspace,
 * explicit ARG-project isolation and optional Meshy detection.
 */
(function (global) {
    'use strict';

    const ARGWO = global.ARGWO;
    if (!ARGWO) {
        console.error('[ARGWO] Modules were not loaded before the plugin entry point.');
        return;
    }

    global.Plugin.register(ARGWO.PLUGIN_ID, {
        title: ARGWO.PLUGIN_TITLE,
        author: 'ARG Studios',
        description: 'Official Blockbench companion for ARG Weaponry Workshop Origins: marked ARG project isolation, explicit project conversion into an ARG Animated Model, Bedrock weapon compatibility, the ARG Display workspace in the main toolbar, the ARG ADS constraint workspace, display JSON import/export and optional Meshy polygon-mesh detection.',
        about: 'Weapon authoring release. Adds persistent ARG project identity so ordinary Bedrock/Meshy projects are untouched, explicit conversion of existing Bedrock Entity projects into ARG Animated Models, an empty ARG Animated Model starter with no generated bones, the ARG Display workspace in the main toolbar, the ARG ADS workspace that previews the actual AdsConstraint math, ARG display JSON import/export and optional Meshy capability reporting. The complete asset exporter remains a later phase.',
        icon: 'view_in_ar',
        tags: ['Minecraft: Bedrock Edition', 'Utility', 'Animation'],
        version: ARGWO.VERSION,
        variant: 'both',
        min_version: '5.0.0',
        creation_date: '2026-11-17',
        onload() {
            ARGWO.runtime.load();
        },
        onunload() {
            ARGWO.runtime.unload();
        },
        oninstall() {
            console.log('[ARGWO] Installed ' + ARGWO.PLUGIN_TITLE + ' v' + ARGWO.VERSION);
        },
        onuninstall() {
            console.log('[ARGWO] Uninstalled ' + ARGWO.PLUGIN_TITLE);
        }
    });
})(typeof globalThis !== 'undefined' ? globalThis : this);
