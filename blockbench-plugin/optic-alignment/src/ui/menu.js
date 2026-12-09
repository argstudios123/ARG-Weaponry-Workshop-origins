/*
 * Menu entries. Blockbench removes plugin actions on unload automatically; the runtime also calls
 * delete() explicitly so a disabled/re-enabled plugin never shows duplicates.
 */
(function (global) {
    'use strict';

    const OAT = global.OAT = global.OAT || {};

    function register() {
        const Action = global.Action;
        const MenuBar = global.MenuBar;
        const actions = [];
        if (!Action || !MenuBar) return actions;

        const hasProject = () => Boolean(global.Project);

        function add(action, path) {
            actions.push(action);
            try {
                MenuBar.addAction(action, path);
            } catch (error) {
                console.warn('[Optic Alignment Tool] could not add menu action', error);
            }
            return action;
        }

        add(new Action('optic_alignment_open_panel', {
            name: 'Optic Alignment Tool',
            description: 'Open the Optic Alignment Tool panel',
            icon: 'center_focus',
            category: 'view',
            click() {
                OAT.runtime.openPanel();
            }
        }), 'view');

        add(new Action('optic_alignment_analyze', {
            name: 'Analyze Optic',
            description: 'Measure the optic components against the camera optical axis',
            icon: 'search',
            category: 'tools',
            condition: hasProject,
            click() {
                OAT.runtime.openPanel();
                OAT.runtime.analyzeNow();
            }
        }), 'tools');

        add(new Action('optic_alignment_align', {
            name: 'Auto Align Optic',
            description: 'Translate the optic components onto the camera optical axis (single undo step)',
            icon: 'align_horizontal_center',
            category: 'tools',
            condition: hasProject,
            click() {
                OAT.runtime.alignNow();
            }
        }), 'tools');

        return actions;
    }

    OAT.uiMenu = Object.freeze({ register });
})(typeof globalThis !== 'undefined' ? globalThis : this);
