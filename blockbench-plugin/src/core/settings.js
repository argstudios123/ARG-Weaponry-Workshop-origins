/*
 * Plugin settings. Descriptors are pure data so they can be tested without Blockbench.
 * Values are stored by Blockbench in its normal settings store and survive disable/enable.
 */
(function (global) {
    'use strict';

    const ARGWO = global.ARGWO = global.ARGWO || {};

    const DESCRIPTORS = Object.freeze([
        Object.freeze({
            id: 'arg_weaponry_open_panel_on_start',
            type: 'toggle',
            value: false,
            category: 'export',
            name: 'Open ARG Weaponry panel on load',
            description: 'Unfold the companion panel when the plugin loads.'
        }),
        Object.freeze({
            id: 'arg_weaponry_require_base_bone',
            type: 'toggle',
            value: true,
            category: 'export',
            name: 'Require the base root bone',
            description: 'Treat a Bedrock model without the ARG base bone as incomplete.'
        }),
        Object.freeze({
            id: 'arg_weaponry_show_research_details',
            type: 'toggle',
            value: true,
            category: 'export',
            name: 'Show research details in the panel',
            description: 'Display the detected bone contract and project notes.'
        }),
        Object.freeze({
            id: 'arg_weaponry_default_namespace',
            type: 'text',
            value: 'arg_pack',
            category: 'export',
            name: 'Default asset namespace',
            description: 'Namespace used by display and asset dialogs. Never written without confirmation.'
        }),
        Object.freeze({
            id: 'arg_weaponry_auto_refresh_panel',
            type: 'toggle',
            value: true,
            category: 'export',
            name: 'Auto-refresh compatibility panel',
            description: 'Refresh compatibility when a project, format or group changes.'
        })
    ]);

    function descriptor(id) {
        return DESCRIPTORS.find(entry => entry.id === id) || null;
    }

    function createSettings(onChange) {
        const created = [];
        for (const data of DESCRIPTORS) {
            const setting = new global.Setting(data.id, {
                type: data.type,
                value: data.value,
                category: data.category,
                name: data.name,
                description: data.description,
                onChange(value) {
                    if (typeof onChange === 'function') onChange(data.id, value);
                }
            });
            created.push(setting);
        }
        return created;
    }

    function values(created) {
        const map = {};
        for (const setting of created || []) {
            map[setting.id] = setting.value;
        }
        return map;
    }

    ARGWO.settings = Object.freeze({
        DESCRIPTORS,
        descriptor,
        createSettings,
        values
    });
})(typeof globalThis !== 'undefined' ? globalThis : this);
