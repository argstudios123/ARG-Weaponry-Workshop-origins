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

