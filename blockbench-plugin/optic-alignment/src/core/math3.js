/*
 * Pure 3D math used by every calculation in the Optic Alignment Tool.
 *
 * Representations:
 *   vector     -> [x, y, z]
 *   quaternion -> [x, y, z, w]   (identical to THREE.Quaternion#toArray)
 *   transform  -> { position: [x, y, z], quaternion: [x, y, z, w] }
 *
 * No Blockbench or THREE object is referenced here. The Blockbench adapter feeds real
 * world-space transforms into these functions, and tests exercise them directly.
 */
(function (global) {
    'use strict';

    const OAT = global.OAT = global.OAT || {};

    const EPSILON = 1e-9;

    function vec(x, y, z) {
        return [x || 0, y || 0, z || 0];
    }

    function isVec(value) {
        return Array.isArray(value) && value.length === 3
            && Number.isFinite(value[0]) && Number.isFinite(value[1]) && Number.isFinite(value[2]);
    }

    function clone(value) {
        return [value[0], value[1], value[2]];
    }

    function add(a, b) {
        return [a[0] + b[0], a[1] + b[1], a[2] + b[2]];
    }

    function sub(a, b) {
        return [a[0] - b[0], a[1] - b[1], a[2] - b[2]];
    }

    function scale(a, factor) {
        return [a[0] * factor, a[1] * factor, a[2] * factor];
    }

    function mulComponents(a, b) {
        return [a[0] * b[0], a[1] * b[1], a[2] * b[2]];
    }

    function negate(a) {
        return [-a[0], -a[1], -a[2]];
    }

    function dot(a, b) {
        return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
    }

    function cross(a, b) {
        return [
            a[1] * b[2] - a[2] * b[1],
            a[2] * b[0] - a[0] * b[2],
            a[0] * b[1] - a[1] * b[0]
        ];
    }

    function lengthSquared(a) {
        return dot(a, a);
    }

    function length(a) {
        return Math.sqrt(lengthSquared(a));
    }

    function distance(a, b) {
        return length(sub(a, b));
    }

    function normalize(a) {
        const len = length(a);
        if (!Number.isFinite(len) || len < EPSILON) return [0, 0, 0];
        return [a[0] / len, a[1] / len, a[2] / len];
    }

    function isZero(a, epsilon) {
        const limit = Number.isFinite(epsilon) ? epsilon : EPSILON;
        return Math.abs(a[0]) <= limit && Math.abs(a[1]) <= limit && Math.abs(a[2]) <= limit;
    }

    function maxAbs(a) {
        return Math.max(Math.abs(a[0]), Math.abs(a[1]), Math.abs(a[2]));
    }

    function formatNumber(value, digits) {
        if (!Number.isFinite(value)) return String(value);
        const places = Number.isInteger(digits) ? digits : 4;
        const rounded = Number(value.toFixed(places));
        return String(Object.is(rounded, -0) ? 0 : rounded);
    }

    function describe(a, digits) {
        const places = Number.isInteger(digits) ? digits : 4;
        return '[' + a.map(value => formatNumber(value, places)).join(', ') + ']';
    }

    // ---- quaternions -------------------------------------------------------------------

    function quatIdentity() {
        return [0, 0, 0, 1];
    }

    function isQuat(value) {
        return Array.isArray(value) && value.length === 4
            && value.every(component => Number.isFinite(component));
    }

    function quatFromAxisAngle(axis, radians) {
        const unit = normalize(axis);
        if (isZero(unit)) return quatIdentity();
        const half = radians / 2;
        const sin = Math.sin(half);
        return [unit[0] * sin, unit[1] * sin, unit[2] * sin, Math.cos(half)];
    }

    function quatMultiply(a, b) {
        // Hamilton product, matching THREE.Quaternion#multiplyQuaternions argument order.
        const ax = a[0], ay = a[1], az = a[2], aw = a[3];
        const bx = b[0], by = b[1], bz = b[2], bw = b[3];
        return [
            ax * bw + aw * bx + ay * bz - az * by,
            ay * bw + aw * by + az * bx - ax * bz,
            az * bw + aw * bz + ax * by - ay * bx,
            aw * bw - ax * bx - ay * by - az * bz
        ];
    }

    function quatConjugate(q) {
        return [-q[0], -q[1], -q[2], q[3]];
    }

    function quatNormalize(q) {
        const len = Math.sqrt(q[0] * q[0] + q[1] * q[1] + q[2] * q[2] + q[3] * q[3]);
        if (!Number.isFinite(len) || len < EPSILON) return quatIdentity();
        return [q[0] / len, q[1] / len, q[2] / len, q[3] / len];
    }

    /** Rotates a vector by a unit quaternion: v + 2w(q x v) + 2q x (q x v). */
    function quatRotate(q, v) {
        const qx = q[0], qy = q[1], qz = q[2], qw = q[3];
        const tx = 2 * (qy * v[2] - qz * v[1]);
        const ty = 2 * (qz * v[0] - qx * v[2]);
        const tz = 2 * (qx * v[1] - qy * v[0]);
        return [
            v[0] + qw * tx + (qy * tz - qz * ty),
            v[1] + qw * ty + (qz * tx - qx * tz),
            v[2] + qw * tz + (qx * ty - qy * tx)
        ];
    }

    /** Rotates a vector by the inverse of q. */
    function quatRotateInverse(q, v) {
        return quatRotate(quatConjugate(q), v);
    }

    // ---- transforms --------------------------------------------------------------------

    function transformIdentity() {
        return { position: [0, 0, 0], quaternion: quatIdentity() };
    }

    /**
     * Composes two rigid transforms: world = parent * child.
     * Position is expressed in the parent's local space, exactly like a scene graph node.
     */
    function transformCompose(parent, child) {
        return {
            position: add(parent.position, quatRotate(parent.quaternion, child.position)),
            quaternion: quatNormalize(quatMultiply(parent.quaternion, child.quaternion))
        };
    }

    function transformApply(transform, point) {
        return add(transform.position, quatRotate(transform.quaternion, point));
    }

    /** Converts a world-space offset into the local space of a transform (rotation only). */
    function transformInverseVector(transform, worldVector) {
        return quatRotateInverse(transform.quaternion, worldVector);
    }

    function transformInversePoint(transform, worldPoint) {
        return quatRotateInverse(transform.quaternion, sub(worldPoint, transform.position));
    }

    OAT.math3 = Object.freeze({
        EPSILON,
        vec, isVec, clone, add, sub, scale, mulComponents, negate, dot, cross,
        lengthSquared, length, distance, normalize, isZero, maxAbs, describe, formatNumber,
        quatIdentity, isQuat, quatFromAxisAngle, quatMultiply, quatConjugate, quatNormalize,
        quatRotate, quatRotateInverse,
        transformIdentity, transformCompose, transformApply, transformInverseVector, transformInversePoint
    });
})(typeof globalThis !== 'undefined' ? globalThis : this);
