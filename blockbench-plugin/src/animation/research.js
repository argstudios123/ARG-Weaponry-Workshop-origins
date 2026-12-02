/*
 * Bedrock animation research contract.
 *
 * Source: AnimationSampler, WeaponPose, WeaponPoseBlend, WeaponViewController and the shipped
 * AK-74M/M100 DMR/SPAS-12 animation documents.
 */
(function (global) {
    'use strict';

    const ARGWO = global.ARGWO = global.ARGWO || {};

    const ANIMATION = Object.freeze({
        documentKeys: Object.freeze(['format_version', 'animations']),
        animationKeys: Object.freeze(['loop', 'animation_length', 'bones', 'particle_effects', 'sound_effects']),
        channelKinds: Object.freeze(['rotation', 'position', 'scale']),
        loopModes: Object.freeze({
            loop: true,
            hold: 'hold_on_last_frame',
            once: false
        }),
        interpolation: Object.freeze({
            linear: 'Default; component-wise linear interpolation.',
            catmullRom: 'Selected when either endpoint of a segment declares lerp_mode "catmullrom".',
            keyframeValue: 'Each keyframe may provide pre/post values; the outgoing value starts the next segment.',
            missingChannel: 'null, never an invented zero; authored transforms survive.'
        }),
        groups: Object.freeze({
            root: 'base',
            retention: 'ads_offset',
            camera: 'camera',
            arms: 'left_hand / right_hand (also recognised by ModelBoneNames.armSideOf)',
            actionTargets: 'magazine, bolt, charging_handle and other authored bones'
        }),
        reload: Object.freeze({
            normal: 'A normal reload clip is selected by the server reload sequence.',
            empty: 'An empty reload clip is selected by the server for the empty-magazine state.',
            retention: 'Both may author ads_offset; the ADS constraint reads the active clip sample.'
        }),
        referenceExamples: Object.freeze([
            'anim.model.aiming_offsets',
            'anim.model.idle',
            'anim.model.idle_empty',
            'anim.model.reload',
            'anim.model.reload_empty',
            'anim.model.fire',
            'anim.model.fire_last',
            'anim.model.walk_aiming'
        ])
    });

    ARGWO.animation = Object.freeze({ ANIMATION });
})(typeof globalThis !== 'undefined' ? globalThis : this);
