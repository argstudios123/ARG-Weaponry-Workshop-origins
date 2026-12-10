/*
 * Optic Alignment Tool — shared constants.
 *
 * Everything in src/core is pure JavaScript: no Blockbench, no THREE, no DOM. That keeps the
 * alignment mathematics unit testable outside the application and keeps the Blockbench adapter
 * in src/bench/ the only place that touches host objects.
 */
(function (global) {
    'use strict';

    const OAT = global.OAT = global.OAT || {};

    OAT.constants = Object.freeze({
        PLUGIN_ID: 'optic_alignment_tool',
        PLUGIN_TITLE: 'Optic Alignment Tool',
        VERSION: '1.0.0',
        MIN_VERSION: '5.2.0',
        PANEL_ID: 'optic_alignment_tool_panel',
        PREVIEW_ROOT_NAME: 'oat_optical_axis_preview',
        PREVIEW_OBJECTS: Object.freeze({
            AXIS: 'oat_axis_line',
            CAMERA: 'oat_camera_marker',
            CENTER_PREFIX: 'oat_center_'
        }),
        /** World-space forward axis of a Blockbench camera element (see docs/API-RESEARCH.md). */
        DEFAULT_FORWARD_AXIS: Object.freeze([0, 0, -1]),
        /** Maximum accepted residual after applying corrections, in model units. */
        DEFAULT_TOLERANCE: 0.0005,
        /** Corrections below this magnitude are treated as "already aligned". */
        ZERO_EPSILON: 1e-7,
        /** Axis sample length used by the viewport preview, in model units. */
        PREVIEW_AXIS_BACK: 2,
        PREVIEW_AXIS_FORWARD: 16,
        ROLES: Object.freeze(['overlay', 'reticle', 'aperture', 'ring']),
        ROLE_LABELS: Object.freeze({
            camera: 'Scope Camera',
            view: 'Scope View',
            overlay: 'Scope Overlay',
            reticle: 'Reticle',
            aperture: 'Aperture',
            ring: 'Aperture Ring'
        })
    });
})(typeof globalThis !== 'undefined' ? globalThis : this);
