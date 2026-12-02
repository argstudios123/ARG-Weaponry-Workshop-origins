/*
 * ADS research contract.
 *
 * This records the exact rules the ARG ADS preview implements from the mod source. The preview
 * engine lives in src/ads/constraint.js (pure math) and src/ads/workspace.js (Blockbench Mode).
 */
(function (global) {
    'use strict';

    const ARGWO = global.ARGWO = global.ARGWO || {};

    const ADS = Object.freeze({
        bones: Object.freeze({
            master: 'base',
            retention: 'ads_offset',
            camera: 'camera',
            hipPlacement: 'default_view',
            aimPlacement: 'aiming_view'
        }),
        correction: Object.freeze({
            formula: 'corrected = animated + animated * (retention - 1) * adsProgress',
            progress: 'The actual eased ADS progress in [0, 1], not a raw key or a separate preview approximation.',
            masterChannels: 'Only animated rotation and position channels of base are corrected.',
            scale: 'ads_offset scale is not a retention channel in AdsConstraint.',
            rotationRetention: 'abs(authored rotation + animated rotation) clamped to [0, 1], per axis.',
            positionRetention: 'abs(animated position) clamped to [0, 1], per axis.',
            camera: 'camera may use camera_constraint_modifier for all six axes, or the ads_offset values when no override is declared.'
        }),
        interpolation: Object.freeze({
            linear: 'Linear segments interpolate component-wise between outgoing and incoming keyframe values.',
            catmullRom: 'Catmull-Rom is used when either end of a segment declares catmullrom.',
            endpoints: 'Before the first keyframe: first outgoing value. After the last: last outgoing value.',
            missingChannels: 'A channel the clip does not animate stays absent and keeps the authored transform.'
        }),
        reloadRule: Object.freeze({
            summary: 'A reload owns its authored ads_offset group, normal and empty alike.',
            entryOrder: 'Entering ADS before or during a reload must produce the same retention for the same clip time.',
            release: 'Releasing and re-engaging ADS during a reload must not latch a different idle retention.',
            returnFade: 'The cross-fade back to idle is part of the reload transition and keeps the authored reload retention until it resolves.',
            source: 'WeaponViewController.overlayMovement / preserveAdsRetention / reloadingAds'
        }),
        renderOrder: Object.freeze([
            'Base pose cross-fade (idle/walk/action)',
            'Movement overlay composition',
            'Aiming overlay composition',
            'ADS constraint on gameplay base/camera',
            'Camera-bone compensation',
            'Kickback and sustained-recoil pose transform',
            'Weapon sway',
            'ADS placement blend (default_view to aiming_view)',
            'WeaponRenderer submission'
        ]),
        sustainedRecoil: Object.freeze({
            independent: true,
            summary: 'WeaponRecoilPose only appends a camera-space pose-stack transform; it never reads or writes ads_offset, base animation channels or AdsConstraint retention.',
            visualNote: 'An active or recovering sustained burst can still add its own pose offset on top of a reload; that is composition, not an ADS-constraint interaction.'
        })
    });

    ARGWO.ads = Object.freeze({ ADS });
})(typeof globalThis !== 'undefined' ? globalThis : this);
