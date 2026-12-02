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
