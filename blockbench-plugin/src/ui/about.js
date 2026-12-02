/* Read-only reference dialogs. They do not mutate a project. */
(function (global) {
    'use strict';

    const ARGWO = global.ARGWO = global.ARGWO || {};

    function show(title, message, width) {
        if (typeof global.Blockbench === 'undefined') return;
        global.Blockbench.showMessageBox({
            title,
            message,
            width: width || 560,
            buttons: ['OK']
        });
    }

    function showAbout() {
        show(
            ARGWO.PLUGIN_TITLE + ' — Blockbench companion',
            'Version ' + ARGWO.VERSION + ' (ARG authoring workspace)\n\n'
            + 'This release adds the ARG Animated Model New Tab entry, which creates a native Bedrock Entity project with the ARG base root and display document, and the ARG ADS workspace, a real Blockbench mode that previews the actual AdsConstraint retention math on the loaded weapon with isolated preview transforms. Native Display synchronization, the seven ARG contexts and display JSON import/export remain available.\n\n'
            + 'The plugin changes the ARG display configuration, the seven ARG-owned native Display contexts and temporary preview clones only. It does not modify geometry, polygon meshes, bones, animations, UVs or textures. The complete weapon exporter remains planned.\n\n'
            + 'Official mod id: ' + ARGWO.MOD.id + '\n'
            + 'Target Minecraft: ' + ARGWO.MOD.minecraftVersion
        );
    }

    function showDisplayReference() {
        const lines = ARGWO.display.CONTEXTS.map(context =>
            '* ' + context.id + ' — ' + context.label + ' (' + context.renderMode + ')\n  ' + context.note
        );
        show(
            'Display JSON reference',
            'The mod reads display documents from assets/<namespace>/display/... and resolves model, texture and animations from the same content pack.\n\n'
            + 'Document keys: ' + ARGWO.display.DOCUMENT_KEYS.join(', ') + '\n'
            + 'Legacy alias: ' + ARGWO.display.LEGACY_DISPLAY_KEY + '\n'
            + 'Transform fields: ' + ARGWO.display.TRANSFORM_FIELDS.join(', ') + '\n\n'
            + 'Contexts:\n' + lines.join('\n')
            + '\n\nTranslation is in 1/16 block. Rotation is degrees, composed Z then Y then X. Scale is applied after rotation.'
        );
    }

    function showAdsReference() {
        const ads = ARGWO.ads.ADS;
        show(
            'ADS Constraint reference',
            'Master bone: ' + ads.bones.master + '\n'
            + 'Retention bone: ' + ads.bones.retention + '\n'
            + 'Camera bone: ' + ads.bones.camera + '\n'
            + 'Placement anchors: ' + ads.bones.hipPlacement + ' -> ' + ads.bones.aimPlacement + '\n\n'
            + ads.correction.formula + '\n'
            + ads.correction.progress + '\n\n'
            + 'Rotation retention: ' + ads.correction.rotationRetention + '\n'
            + 'Position retention: ' + ads.correction.positionRetention + '\n'
            + 'Scale: ' + ads.correction.scale + '\n\n'
            + 'Reload rule: ' + ads.reloadRule.summary + '\n'
            + ads.reloadRule.entryOrder + '\n'
            + ads.reloadRule.release + '\n'
            + ads.reloadRule.returnFade + '\n\n'
            + 'Sustained recoil: ' + ads.sustainedRecoil.summary
        );
    }

    function showAnimationReference() {
        const animation = ARGWO.animation.ANIMATION;
        show(
            'Animation reference',
            'The companion reads existing Bedrock animation groups; it never rewrites them.\n\n'
            + 'Animation keys: ' + animation.animationKeys.join(', ') + '\n'
            + 'Channels: ' + animation.channelKinds.join(', ') + '\n\n'
            + 'Interpolation:\n* ' + animation.interpolation.linear
            + '\n* ' + animation.interpolation.catmullRom
            + '\n* ' + animation.interpolation.keyframeValue
            + '\n* ' + animation.interpolation.missingChannel
            + '\n\nReload clips:\n* ' + animation.reload.normal + '\n* ' + animation.reload.empty
            + '\n* ' + animation.reload.retention
        );
    }

    function showExportPlan() {
        const plan = ARGWO.exporter.EXPORT;
        const outputs = plan.individual.map(item => '* ' + item.id + ' (' + item.suffix + ') — ' + item.source);
        show(
            'Complete weapon export plan',
            'Display JSON export is active in the ARG Display panel. The complete geometry/animation/texture/ZIP exporter is planned.\n\n'
            + outputs.join('\n')
            + '\n\nComplete export: ' + plan.complete.layout + ' packaged as ' + plan.complete.archive + ' after confirmation.\n\n'
            + 'Safety rules:\n* ' + plan.safety.join('\n* ')
        );
    }

    ARGWO.uiDialogs = Object.freeze({
        showAbout,
        showDisplayReference,
        showAdsReference,
        showAnimationReference,
        showExportPlan
    });
})(typeof globalThis !== 'undefined' ? globalThis : this);
