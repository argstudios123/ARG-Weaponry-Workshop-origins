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
