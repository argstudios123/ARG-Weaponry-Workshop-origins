/*
 * Project compatibility detection.
 *
 * The pure half (analyze) accepts a plain snapshot and is unit tested without Blockbench.
 * The adapter half (collectSnapshot) reads Blockbench 5.2.2 globals and performs no decisions.
 */
(function (global) {
    'use strict';

    const ARGWO = global.ARGWO = global.ARGWO || {};

    const STATUS = Object.freeze({
        NO_PROJECT: Object.freeze({
            id: 'NO_PROJECT', tone: 'neutral', title: 'No project open',
            message: 'Open a Bedrock entity model to inspect compatibility.'
        }),
        UNSUPPORTED_FORMAT: Object.freeze({
            id: 'UNSUPPORTED_FORMAT', tone: 'bad', title: 'Not a Bedrock entity model',
            message: 'ARG weapon models are Bedrock entity geometry with a base bone and animation clips.'
        }),
        BEDROCK_INCOMPLETE: Object.freeze({
            id: 'BEDROCK_INCOMPLETE', tone: 'warn', title: 'Bedrock model — ARG bones incomplete',
            message: 'The model can be edited and exported, but the ADS contract needs the missing ARG bones.'
        }),
        BEDROCK_READY: Object.freeze({
            id: 'BEDROCK_READY', tone: 'good', title: 'ARG weapon model ready',
            message: 'Bedrock entity geometry, base root and ads_offset retention bone are present.'
        }),
        BEDROCK_PARTIAL_OPTIONAL: Object.freeze({
            id: 'BEDROCK_PARTIAL_OPTIONAL', tone: 'warn', title: 'Bedrock model — optional ARG contract incomplete',
            message: 'The project is compatible, but the ADS contract is not fully authored.'
        })
    });

    function normalizeBoneNames(snapshot) {
        const source = snapshot && Array.isArray(snapshot.groupNames) ? snapshot.groupNames : [];
        const unique = new Set();
        for (const name of source) {
            if (typeof name === 'string' && name.length) unique.add(name);
        }
        return Array.from(unique);
    }

    /**
     * Analyze a plain project snapshot.
     *
     * @param {object} snapshot
     * @param {{requireBase?: boolean}} [options]
     * @returns {object}
     */
    function analyze(snapshot, options) {
        const input = snapshot || {};
        const opts = options || {};
        const requireBase = opts.requireBase !== false;
        const formatId = typeof input.formatId === 'string' ? input.formatId : '';
        const bones = normalizeBoneNames(input);
        const boneSet = new Set(bones);
        const hasBase = boneSet.has(ARGWO.BONES.base);
        const hasAdsOffset = boneSet.has(ARGWO.BONES.adsOffset);
        const hasDefaultView = boneSet.has(ARGWO.BONES.defaultView);
        const hasAimingView = boneSet.has(ARGWO.BONES.aimingView);
        const hasCamera = boneSet.has(ARGWO.BONES.camera);
        const isBedrock = formatId === 'bedrock';

        const contract = {
            hasBase,
            hasAdsOffset,
            hasDefaultView,
            hasAimingView,
            hasCamera,
            requireBase
        };

        if (!input.hasProject) {
            return result(STATUS.NO_PROJECT, contract, {
                projectName: '', formatId, formatName: '', bones, missing: [], warnings: []
            });
        }
        if (!isBedrock) {
            return result(STATUS.UNSUPPORTED_FORMAT, contract, {
                projectName: input.projectName || '',
                formatId,
                formatName: input.formatName || formatId || 'unknown',
                bones,
                missing: [],
                warnings: ['Use Blockbench\'s Bedrock Entity Model format (Format.id = "bedrock").']
            });
        }

        const missing = [];
        if (requireBase && !hasBase) missing.push(ARGWO.BONES.base);
        if (!hasAdsOffset) missing.push(ARGWO.BONES.adsOffset);

        const warnings = [];
        if (!hasDefaultView) warnings.push('default_view is missing; first-person placement falls back to the model origin.');
        if (!hasAimingView) warnings.push('aiming_view is missing; aim-down-sights placement is unavailable.');

        if (!missing.length) {
            return result(STATUS.BEDROCK_READY, contract, {
                projectName: input.projectName || '', formatId, formatName: input.formatName || 'Bedrock Entity',
                bones, missing, warnings
            });
        }

        const onlyOptionalMissing = !requireBase && !hasAdsOffset;
        const status = requireBase ? STATUS.BEDROCK_INCOMPLETE : STATUS.BEDROCK_PARTIAL_OPTIONAL;
        return result(status, contract, {
            projectName: input.projectName || '',
            formatId,
            formatName: input.formatName || 'Bedrock Entity',
            bones,
            missing,
            warnings,
            onlyOptionalMissing
        });
    }

    function result(status, contract, data) {
        const details = [
            ['Project', data.projectName || '(none)'],
            ['Format', data.formatName || '(none)'],
            ['Bones', String(data.bones.length)],
            ['base', contract.hasBase ? 'present' : 'missing'],
            ['ads_offset', contract.hasAdsOffset ? 'present' : 'missing'],
            ['default_view', contract.hasDefaultView ? 'present' : 'missing'],
            ['aiming_view', contract.hasAimingView ? 'present' : 'missing'],
            ['camera', contract.hasCamera ? 'present' : 'missing']
        ];
        return {
            id: status.id,
            tone: status.tone,
            title: status.title,
            message: status.message,
            contract,
            projectName: data.projectName || '',
            formatId: data.formatId || '',
            formatName: data.formatName || '',
            bones: data.bones,
            missing: data.missing || [],
            warnings: data.warnings || [],
            details,
            readyForArgWeapons: status.id === STATUS.BEDROCK_READY.id
        };
    }

    /**
     * Adapter: read the current Blockbench project. No decisions are made here.
     */
    function collectSnapshot() {
        const hasBlockbench = typeof global.Project !== 'undefined';
        const project = hasBlockbench ? global.Project : null;
        const format = typeof global.Format !== 'undefined' ? global.Format : (project && project.format) || null;
        const groups = typeof global.Group !== 'undefined' && Array.isArray(global.Group.all) ? global.Group.all : [];
        const projectGroups = project ? groups.filter(group => !group.project || group.project === project) : groups;
        const animations = typeof global.Animation !== 'undefined' && Array.isArray(global.Animation.all)
            ? global.Animation.all : [];
        const textures = typeof global.Texture !== 'undefined' && Array.isArray(global.Texture.all)
            ? global.Texture.all : [];
        return {
            hasProject: Boolean(project),
            projectName: project && (project.name || project.geometry_name) || '',
            formatId: format && format.id || '',
            formatName: format && (format.name || format.target) || '',
            groupNames: projectGroups.map(group => group.name).filter(Boolean),
            animationNames: animations.map(animation => animation.name).filter(Boolean),
            textureCount: textures.length,
            textureWidth: project && project.texture_width || 0,
            textureHeight: project && project.texture_height || 0,
            formatVersion: project && (project.format_version || project.bedrock_format_version) || ''
        };
    }

    function currentAnalysis(options) {
        const snapshot = collectSnapshot();
        return { snapshot, analysis: analyze(snapshot, options) };
    }

    function reportText(snapshot, analysis) {
        const lines = [
            'ARG Weaponry Workshop Origins — compatibility report',
            'Project: ' + (snapshot.projectName || '(none)'),
            'Format: ' + (snapshot.formatName || '(none)') + ' [' + (snapshot.formatId || 'none') + ']',
            'Result: ' + analysis.title,
            'Detail: ' + analysis.message,
            'Bones: ' + snapshot.groupNames.length,
            'Animations: ' + (snapshot.animationNames ? snapshot.animationNames.length : 0),
            'Textures: ' + (snapshot.textureCount || 0),
            'Contract: base=' + analysis.contract.hasBase
                + ' ads_offset=' + analysis.contract.hasAdsOffset
                + ' default_view=' + analysis.contract.hasDefaultView
                + ' aiming_view=' + analysis.contract.hasAimingView
                + ' camera=' + analysis.contract.hasCamera
        ];
        if (analysis.missing.length) lines.push('Missing: ' + analysis.missing.join(', '));
        if (analysis.warnings.length) lines.push('Warnings: ' + analysis.warnings.join(' | '));
        return lines.join('\n');
    }

    ARGWO.compatibility = Object.freeze({
        STATUS,
        analyze,
        collectSnapshot,
        currentAnalysis,
        reportText,
        normalizeBoneNames
    });
})(typeof globalThis !== 'undefined' ? globalThis : this);
