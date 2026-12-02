/*
 * ARG display JSON contract, mirrored from the Minecraft mod.
 *
 * Source: WeaponDisplayLoader.KNOWN_CONTEXTS and StaticWeaponContexts.
 * The mod accepts more contexts than the seven requested for editing; all ten are documented here
 * so the future editor cannot silently drop valid authored data.
 */
(function (global) {
    'use strict';

    const ARGWO = global.ARGWO = global.ARGWO || {};

    const CONTEXTS = Object.freeze([
        context('thirdperson_righthand', 'Third Person — Right Hand', true, 'static', 'Rendered from the weapon geometry.'),
        context('thirdperson_lefthand', 'Third Person — Left Hand', true, 'static', 'Rendered from the weapon geometry.'),
        context('gui', 'GUI / Inventory', true, 'vanilla', 'Vanilla item/icon path; the HUD slot texture is separate.'),
        context('ground', 'Ground', true, 'static', 'Rendered from the weapon geometry.'),
        context('head', 'Head', true, 'static', 'Commonly hidden with scale [0, 0, 0].'),
        context('fixed', 'Item Frame / Fixed', true, 'static', 'Rendered from the weapon geometry.'),
        context('on_shelf', 'Shelf', true, 'static', 'Rendered from the weapon geometry.'),
        context('firstperson_righthand', 'First Person — Right Hand', false, 'animated', 'Owned by the animated first-person renderer.'),
        context('firstperson_lefthand', 'First Person — Left Hand', false, 'animated', 'Owned by the animated first-person renderer.'),
        context('none', 'None / Fallback', false, 'static', 'Fallback display context.')
    ]);

    function context(id, label, editable, renderMode, note) {
        return Object.freeze({ id, label, editable, renderMode, note });
    }

    const BY_ID = Object.freeze(CONTEXTS.reduce((map, entry) => {
        map[entry.id] = entry;
        return map;
    }, {}));

    ARGWO.display = Object.freeze({
        CONTEXTS,
        EDITABLE_CONTEXT_IDS: Object.freeze(CONTEXTS.filter(entry => entry.editable).map(entry => entry.id)),
        TRANSFORM_FIELDS: Object.freeze(['translation', 'rotation', 'scale']),
        DOCUMENT_KEYS: Object.freeze(['animations', 'model', 'texture', 'slot', 'display_views']),
        LEGACY_DISPLAY_KEY: 'display',
        byId(id) {
            return BY_ID[id] || null;
        },
        emptyTransform() {
            return {
                translation: [0, 0, 0],
                rotation: [0, 0, 0],
                scale: [1, 1, 1]
            };
        }
    });
})(typeof globalThis !== 'undefined' ? globalThis : this);
