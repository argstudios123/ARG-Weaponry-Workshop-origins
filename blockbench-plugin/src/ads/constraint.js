/*
 * Java-parity ADS mathematics for the Blockbench preview.
 *
 * Ported from the actual mod sources:
 * - weapon/aiming/AdsConstraint.java
 * - client/camera/CameraBoneAnimation.java
 * - client/render/ViewBoneTransform.java and ViewPlacement.java
 * - weapon/model/RotationConvention.java, BoneTransformPolicy.java
 *
 * Values passed in and returned here are Blockbench authoring-space values (model units, degrees).
 * Blockbench's Bedrock import converts the file into the same space its viewport, Minecraft's model
 * space and the renderer's camera space use (X mirrored once), so the formulas below are the Java
 * formulas expressed in that space. See docs/RESEARCH.md for the derivation.
 */
(function (global) {
    'use strict';

    const ARGWO = global.ARGWO = global.ARGWO || {};

    const BASE_BONE = 'base';
    const ADS_OFFSET_BONE = 'ads_offset';
    const CAMERA_BONE = 'camera';
    const DEFAULT_VIEW_BONE = 'default_view';
    const AIMING_VIEW_BONE = 'aiming_view';
    const UNITS_PER_BLOCK = 16;
    /* ViewBoneTransform.SCALE. In Blockbench units a model unit is 1/16 block, so the scale is
     * 0.42 instead of the Java 0.42/16 block-space scale. The physical size is identical. */
    const VIEW_SCALE = 0.42;

    function finite(value, fallback) {
        return typeof value === 'number' && Number.isFinite(value) ? value : fallback;
    }

    function vector(value) {
        if (!Array.isArray(value) || value.length < 3) return null;
        const x = finite(value[0], NaN);
        const y = finite(value[1], NaN);
        const z = finite(value[2], NaN);
        return Number.isNaN(x) || Number.isNaN(y) || Number.isNaN(z) ? null : [x, y, z];
    }

    function clamp01(value) {
        return Math.max(0, Math.min(1, finite(value, 0)));
    }

    /* AdsConstraint.retention: abs(value), clamped to [0, 1]. */
    function retention(value) {
        return Math.max(0.0, Math.min(1.0, Math.abs(finite(value, 0))));
    }

    /* AdsConstraint.rotationRetention: authored + animated, then abs/clamp. */
    function rotationRetention(authoredRotation, animatedRotation) {
        const authored = vector(authoredRotation) || [0, 0, 0];
        const animated = vector(animatedRotation);
        return [0, 1, 2].map(axis => retention(authored[axis] + (animated ? animated[axis] : 0)));
    }

    /* AdsConstraint.positionRetention: animated position only; a missing channel is zero. */
    function positionRetention(animatedPosition) {
        const animated = vector(animatedPosition);
        if (!animated) return [0, 0, 0];
        return [0, 1, 2].map(axis => retention(animated[axis]));
    }

    /* AdsConstraint.correct(double, double, double). */
    function correctValue(animated, axisRetention, weight) {
        if (!Number.isFinite(animated) || axisRetention >= 1.0 || weight <= 0.0) return animated;
        return animated + animated * (axisRetention - 1.0) * weight;
    }

    function correctVector(value, retentionVector, weight) {
        if (!value) return null;
        return [0, 1, 2].map(axis => correctValue(value[axis], retentionVector[axis], weight));
    }

    /* AdsConstraint.correct(...) for one sampled bone. Scale is deliberately untouched. */
    function correctSample(sample, rotationRetentionVector, positionRetentionVector, weight) {
        if (!sample) return null;
        const rotation = sample.rotation ? correctVector(sample.rotation, rotationRetentionVector, weight) : null;
        const position = sample.position ? correctVector(sample.position, positionRetentionVector, weight) : null;
        if (!rotation && !position) return null;
        // AdsConstraint.correct returns false when the corrected channels are identical, so a
        // retention of 1 must not be reported as a change.
        if (sameVector(rotation, sample.rotation || null) && sameVector(position, sample.position || null)) {
            return null;
        }
        return {
            rotation,
            position,
            scale: sample.scale ? sample.scale.slice() : null
        };
    }

    function sameVector(a, b) {
        if (!a || !b) return a === b;
        return a[0] === b[0] && a[1] === b[1] && a[2] === b[2];
    }

    /*
     * AdsConstraint.apply.
     *
     * model: { hasBase, hasAdsOffset, adsOffsetAuthoredRotation }
     * pose:  { bones: { name: { rotation, position, scale } } }
     * options: {
     *   progress, cameraEnabled,
     *   cameraRetention: 'ads_offset' | number,
     *   offsetOverride: sample|null|undefined
     * }
     *
     * offsetOverride reproduces ViewController.preserveAdsRetention: while an action plays and the
     * action clip does not author ads_offset, the last evaluated ADS retention is overlaid. A reload
     * must pass undefined so it always keeps its own authored sample.
     */
    function applyConstraint(pose, model, options) {
        const bones = pose && pose.bones || {};
        const weight = clamp01(options && options.progress);
        const result = {
            bones: Object.assign({}, bones),
            changed: false,
            baseChanged: false,
            cameraChanged: false,
            offsetOverlaid: false,
            rotationRetention: [1, 1, 1],
            positionRetention: [1, 1, 1],
            effectiveOffset: null,
            cameraRetention: null
        };
        if (Object.keys(bones).length === 0 || !model) return result;

        const hasBase = Boolean(model.hasBase);
        const hasOffset = Boolean(model.hasAdsOffset);
        const cameraEnabled = Boolean(options && options.cameraEnabled);
        const explicitCamera = options && typeof options.cameraRetention === 'number'
            && Number.isFinite(options.cameraRetention);
        if (!hasBase && !hasOffset && !(cameraEnabled && explicitCamera)) return result;
        if (weight <= 0) return result;

        let offset = null;
        if (options && Object.prototype.hasOwnProperty.call(options, 'offsetOverride')) {
            offset = options.offsetOverride || null;
        } else {
            offset = bones[ADS_OFFSET_BONE] || null;
        }
        result.effectiveOffset = offset;
        // WeaponPoseLayers.overlayBone: preserveAdsRetention overlays the last ADS retention on
        // an action pose. Missing channels keep the current clip's value and scale is never taken
        // from the overlay, exactly like the Java layer.
        if (offset && options
            && Object.prototype.hasOwnProperty.call(options, 'offsetOverride')) {
            const existing = bones[ADS_OFFSET_BONE] || null;
            const overlaid = {
                rotation: offset.rotation || (existing && existing.rotation) || null,
                position: offset.position || (existing && existing.position) || null,
                scale: existing && existing.scale ? existing.scale.slice() : null
            };
            if ((overlaid.rotation && (!existing || !sameVector(overlaid.rotation, existing.rotation)))
                || (overlaid.position && (!existing || !sameVector(overlaid.position, existing.position)))) {
                result.bones[ADS_OFFSET_BONE] = overlaid;
                result.offsetOverlaid = true;
            }
        }
        result.rotationRetention = hasOffset
            ? rotationRetention(model.adsOffsetAuthoredRotation, offset && offset.rotation)
            : [1, 1, 1];
        result.positionRetention = hasOffset
            ? positionRetention(offset && offset.position)
            : [1, 1, 1];

        if (hasBase && hasOffset) {
            const corrected = correctSample(bones[BASE_BONE], result.rotationRetention,
                result.positionRetention, weight);
            if (corrected) {
                result.bones[BASE_BONE] = corrected;
                result.changed = true;
                result.baseChanged = true;
            }
        }

        if (cameraEnabled && CAMERA_BONE !== BASE_BONE) {
            let rotationRetentionVector;
            let positionRetentionVector;
            if (explicitCamera) {
                const value = clamp01(options.cameraRetention);
                rotationRetentionVector = [value, value, value];
                positionRetentionVector = [value, value, value];
            } else {
                rotationRetentionVector = result.rotationRetention;
                positionRetentionVector = result.positionRetention;
            }
            result.cameraRetention = explicitCamera ? clamp01(options.cameraRetention) : null;
            const correctedCamera = correctSample(bones[CAMERA_BONE], rotationRetentionVector,
                positionRetentionVector, weight);
            if (correctedCamera) {
                result.bones[CAMERA_BONE] = correctedCamera;
                result.changed = true;
                result.cameraChanged = true;
            }
        }
        return result;
    }


    /* ---------- quaternion helpers (column-vector convention) ---------- */

    function quatMultiply(a, b) {
        return [
            a[3] * b[0] + a[0] * b[3] + a[1] * b[2] - a[2] * b[1],
            a[3] * b[1] - a[0] * b[2] + a[1] * b[3] + a[2] * b[0],
            a[3] * b[2] + a[0] * b[1] - a[1] * b[0] + a[2] * b[3],
            a[3] * b[3] - a[0] * b[0] - a[1] * b[1] - a[2] * b[2]
        ];
    }

    function quatNormalize(q) {
        const length = Math.hypot(q[0], q[1], q[2], q[3]) || 1;
        return [q[0] / length, q[1] / length, q[2] / length, q[3] / length];
    }

    function quatInverse(q) {
        const normalized = quatNormalize(q);
        return [-normalized[0], -normalized[1], -normalized[2], normalized[3]];
    }

    function quatFromAxisAngle(axis, degrees) {
        const half = degrees * Math.PI / 360;
        const sine = Math.sin(half);
        return [axis[0] * sine, axis[1] * sine, axis[2] * sine, Math.cos(half)];
    }

    /* Rz * Ry * Rx, matching Format.euler_order ZYX and BoneTransformPolicy. */
    function quatFromEulerZYX(rotation) {
        const value = vector(rotation) || [0, 0, 0];
        return quatNormalize(quatMultiply(
            quatMultiply(quatFromAxisAngle([0, 0, 1], value[2]),
                quatFromAxisAngle([0, 1, 0], value[1])),
            quatFromAxisAngle([1, 0, 0], value[0])));
    }

    function quatRotate(q, point) {
        const p = [point[0], point[1], point[2], 0];
        const rotated = quatMultiply(quatMultiply(q, p), quatInverse(q));
        return [rotated[0], rotated[1], rotated[2]];
    }

    function quatSlerp(a, b, t) {
        const qa = quatNormalize(a);
        const qb = quatNormalize(b);
        let dot = qa[0] * qb[0] + qa[1] * qb[1] + qa[2] * qb[2] + qa[3] * qb[3];
        let target = qb.slice();
        if (dot < 0) {
            dot = -dot;
            target = [-qb[0], -qb[1], -qb[2], -qb[3]];
        }
        if (dot > 0.9995) {
            return quatNormalize([
                qa[0] + (target[0] - qa[0]) * t,
                qa[1] + (target[1] - qa[1]) * t,
                qa[2] + (target[2] - qa[2]) * t,
                qa[3] + (target[3] - qa[3]) * t
            ]);
        }
        const theta = Math.acos(Math.max(-1, Math.min(1, dot)));
        const sinTheta = Math.sin(theta);
        const wa = Math.sin((1 - t) * theta) / sinTheta;
        const wb = Math.sin(t * theta) / sinTheta;
        return quatNormalize([
            qa[0] * wa + target[0] * wb,
            qa[1] * wa + target[1] * wb,
            qa[2] * wa + target[2] * wb,
            qa[3] * wa + target[3] * wb
        ]);
    }

    function rotateAround(point, pivot, rotation) {
        const local = [point[0] - pivot[0], point[1] - pivot[1], point[2] - pivot[2]];
        const rotated = quatRotate(quatFromEulerZYX(rotation), local);
        return [rotated[0] + pivot[0], rotated[1] + pivot[1], rotated[2] + pivot[2]];
    }

    /*
     * ViewBoneTransform.pivotInModelSpace + anchor orientation, in Blockbench space.
     * chain is root -> anchor, each { origin, rotation } in model units/degrees.
     */
    function anchorPlacement(chain) {
        if (!Array.isArray(chain) || chain.length === 0) {
            return {
                quaternion: [0, 0, 0, 1],
                translation: [0, 0, 0],
                scale: VIEW_SCALE,
                pivot: [0, 0, 0],
                rotation: [0, 0, 0],
                loaded: false
            };
        }
        let pivot = (chain[chain.length - 1].origin || [0, 0, 0]).slice();
        for (let index = 0; index < chain.length - 1; index++) {
            pivot = rotateAround(pivot, chain[index].origin || [0, 0, 0], chain[index].rotation || [0, 0, 0]);
        }
        let orientation = [0, 0, 0, 1];
        for (const bone of chain) {
            orientation = quatMultiply(orientation, quatFromEulerZYX(bone.rotation || [0, 0, 0]));
        }
        const inverse = quatInverse(orientation);
        const rotatedPivot = quatRotate(inverse, [-pivot[0], -pivot[1], -pivot[2]]);
        return {
            quaternion: inverse,
            translation: [
                rotatedPivot[0] * VIEW_SCALE,
                rotatedPivot[1] * VIEW_SCALE,
                rotatedPivot[2] * VIEW_SCALE
            ],
            scale: VIEW_SCALE,
            pivot,
            rotation: orientation,
            loaded: true
        };
    }

    /* ViewPlacement.blend: translation lerp, quaternion slerp, uniform scale lerp. */
    function blendPlacements(hip, aiming, progress) {
        if (!hip) return aiming ? Object.assign({}, aiming) : null;
        if (!aiming) return Object.assign({}, hip);
        const t = clamp01(progress);
        if (t <= 0) return Object.assign({}, hip);
        if (t >= 1) return Object.assign({}, aiming);
        return {
            quaternion: quatSlerp(hip.quaternion, aiming.quaternion, t),
            translation: [0, 1, 2].map(axis => hip.translation[axis] + (aiming.translation[axis] - hip.translation[axis]) * t),
            scale: hip.scale + (aiming.scale - hip.scale) * t,
            loaded: true
        };
    }


    /*
     * CameraBoneAnimation.boneOrientation / cameraSpaceRotation, expressed in Blockbench space.
     * chain is root -> camera, each { name, rotation } (authored, degrees).
     * correctedPose is { bones: {...} } after AdsConstraint.apply.
     */
    function cameraOrientation(chain, correctedPose) {
        if (!Array.isArray(chain) || chain.length === 0) return null;
        const bones = correctedPose && correctedPose.bones || {};
        let rest = [0, 0, 0, 1];
        let animated = [0, 0, 0, 1];
        for (const bone of chain) {
            const authored = vector(bone.rotation) || [0, 0, 0];
            rest = quatMultiply(rest, quatFromEulerZYX(authored));
            const sample = bones[bone.name];
            const delta = sample && sample.rotation ? sample.rotation : [0, 0, 0];
            animated = quatMultiply(animated, quatFromEulerZYX([
                authored[0] + delta[0],
                authored[1] + delta[1],
                authored[2] + delta[2]
            ]));
        }
        const orientationChange = quatMultiply(animated, quatInverse(rest));
        const viewRotation = quatInverse(orientationChange);
        return {
            orientationChange,
            viewRotation,
            restRotation: rest,
            animatedRotation: animated
        };
    }

    function cameraPosition(sample) {
        if (!sample || !sample.position) return null;
        const position = sample.position;
        const scale = VIEW_SCALE / UNITS_PER_BLOCK;
        return {
            model: position.slice(),
            blocks: [position[0] * scale, position[1] * scale, position[2] * scale]
        };
    }

    function clipKind(name) {
        const value = String(name || '').toLowerCase();
        if (value.includes('reload')) return 'reload';
        if (/(fire|shot|shoot|melee)/.test(value)) return 'action';
        if (/(inspect|draw|holster|equip)/.test(value)) return 'action';
        if (/(idle|aim|walk|run|sprint)/.test(value)) return 'ads';
        return 'other';
    }

    ARGWO.adsMath = Object.freeze({
        BASE_BONE,
        ADS_OFFSET_BONE,
        CAMERA_BONE,
        DEFAULT_VIEW_BONE,
        AIMING_VIEW_BONE,
        UNITS_PER_BLOCK,
        VIEW_SCALE,
        clamp01,
        retention,
        rotationRetention,
        positionRetention,
        correctValue,
        correctVector,
        correctSample,
        sameVector,
        applyConstraint,
        quatMultiply,
        quatNormalize,
        quatInverse,
        quatFromEulerZYX,
        quatRotate,
        quatSlerp,
        anchorPlacement,
        blendPlacements,
        cameraOrientation,
        cameraPosition,
        clipKind
    });
})(typeof globalThis !== 'undefined' ? globalThis : this);

