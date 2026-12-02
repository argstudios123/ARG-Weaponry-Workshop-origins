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
