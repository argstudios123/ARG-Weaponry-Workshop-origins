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
