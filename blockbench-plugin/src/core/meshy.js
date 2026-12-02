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
