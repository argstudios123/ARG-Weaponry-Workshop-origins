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
