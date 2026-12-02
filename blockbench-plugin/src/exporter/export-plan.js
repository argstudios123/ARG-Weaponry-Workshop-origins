/*
 * Export architecture for the later phases. This module intentionally contains no writer.
 * It records the files and the native Blockbench codecs the exporter must reuse.
 */
(function (global) {
    'use strict';

    const ARGWO = global.ARGWO = global.ARGWO || {};

    const EXPORT = Object.freeze({
        phase: 'display-export-active; complete-export-planned',
        blocked: true,
        individual: Object.freeze([
            { id: 'geometry', suffix: '.json', source: 'Codecs.bedrock', note: 'Native Bedrock geometry exporter.' },
            { id: 'animations', suffix: '.animation.json', source: 'Bedrock AnimationCodec', note: 'All existing animation groups and keyframes.' },
            { id: 'texture', suffix: '.png', source: 'Blockbench texture save', note: 'Preserve the authored atlas; never silently overwrite.' },
            { id: 'display', suffix: '.json', source: 'ARG schema', note: 'model / texture / animations / slot / display_views.' }
        ]),
        complete: Object.freeze({
            archive: 'zip',
            layout: 'assets/<namespace>/{models,animations,textures,display}/...',
            note: 'Package only after individual files are validated and the user confirms a target.'
        }),
        safety: Object.freeze([
            'Never overwrite without an explicit confirmation.',
            'Never rewrite a source animation asset in place.',
            'Do not introduce a second model format.',
            'Preserve polygon mesh geometry through Blockbench\'s native Bedrock pipeline.',
            'Do not hardcode a weapon identifier.'
        ])
    });

    ARGWO.exporter = Object.freeze({ EXPORT });
})(typeof globalThis !== 'undefined' ? globalThis : this);
