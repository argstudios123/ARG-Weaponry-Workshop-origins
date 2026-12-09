/*
 * Plugin entry point.
 *
 * Registration only. All behaviour lives in the modules above; onload starts the runtime and
 * onunload tears down every listener, panel, action, setting and preview object it created.
 */
(function (global) {
    'use strict';

    const OAT = global.OAT;
    if (!OAT) {
        console.error('[Optic Alignment Tool] modules were not loaded before the entry point.');
        return;
    }
    const C = OAT.constants;

    const plugin = global.Plugin || global.BBPlugin;
    if (!plugin || typeof plugin.register !== 'function') {
        console.error('[Optic Alignment Tool] Blockbench plugin API is unavailable.');
        return;
    }

    plugin.register(C.PLUGIN_ID, {
        title: C.PLUGIN_TITLE,
        author: 'ARG Studios',
        description: 'Aligns weapon optic components (camera, overlay, reticle, aperture, aperture ring) to '
            + 'the camera optical axis using measured world-space geometry, with a diagnostic panel and a '
            + 'non-destructive, single-step undo.',
        about: 'Measures the real world-space geometry of the scope camera, overlay, reticle, aperture and '
            + 'aperture ring, then translates the geometry so each measured centre lies on the camera '
            + 'optical axis. Only positions and their pivots are modified: UVs, cube sizes, mesh topology, '
            + 'materials and the camera itself are never touched. Every alignment is one undo step and can '
            + 'also be reverted from the panel.',
        icon: 'center_focus',
        tags: ['Minecraft: Bedrock Edition', 'Utility'],
        version: C.VERSION,
        variant: 'both',
        min_version: C.MIN_VERSION,
        creation_date: '2026-12-06',
        onload() {
            OAT.runtime.load();
        },
        onunload() {
            OAT.runtime.unload();
        },
        oninstall() {
            console.log('[Optic Alignment Tool] installed v' + C.VERSION);
        },
        onuninstall() {
            OAT.runtime.unload();
            console.log('[Optic Alignment Tool] uninstalled');
        }
    });

    if (!global.OpticAlignmentTool) {
        global.OpticAlignmentTool = OAT;
    }
})(typeof globalThis !== 'undefined' ? globalThis : this);
