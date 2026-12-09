/*
 * Pure optical-alignment planning.
 *
 * The optical axis is an infinite line through the camera's world position, along its world-space
 * forward direction. Aligning a component means translating it so that its measured geometric
 * centre lies on that line. Only the component of the offset that is perpendicular to the axis is
 * removed: the axial (depth) position is preserved, so lens order, reticle depth and housing
 * thickness are never altered.
 */
(function (global) {
    'use strict';

    const OAT = global.OAT = global.OAT || {};
    const M = OAT.math3;
    const G = OAT.geometry;
    const C = OAT.constants;

    /**
     * Plans one translation.
     * @param {number[]} center measured world-space geometric centre
     * @param {{origin:number[], direction:number[]}} axis
     * @param {number} tolerance
     */
    function planTranslation(center, axis, tolerance) {
        const limit = Number.isFinite(tolerance) ? tolerance : C.DEFAULT_TOLERANCE;
        const projection = G.projectOnAxis(center, axis);
        if (!projection) {
            return { ok: false, error: 'A component has no measurable geometry centre.' };
        }
        const correction = M.negate(projection.perpendicular);
        return {
            ok: true,
            center: projection.point,
            along: projection.along,
            onAxis: projection.onAxis,
            offset: projection.perpendicular,
            distance: projection.distance,
            correction,
            magnitude: M.length(correction),
            aligned: projection.distance <= limit,
            actionable: M.maxAbs(correction) > C.ZERO_EPSILON
        };
    }

    /**
     * Verifies a planned correction: the centre moved by the correction must land on the axis and
     * its axial position must be unchanged.
     */
    function verifyTranslation(center, correction, originalAlong, axis, tolerance) {
        const limit = Number.isFinite(tolerance) ? tolerance : C.DEFAULT_TOLERANCE;
        const moved = M.add(center, correction);
        const projection = G.projectOnAxis(moved, axis);
        if (!projection) return { ok: false, residual: Infinity };
        const axialDrift = Math.abs(projection.along - originalAlong);
        return {
            ok: projection.distance <= limit && axialDrift <= limit,
            residual: projection.distance,
            axialDrift,
            movedCenter: moved
        };
    }

    /**
     * Builds a full plan for the requested components.
     * @param {{axis: object, tolerance: number, targets: Array<{role: string, center: number[]}>}} options
     */
    function planAlignment(options) {
        const axis = options && options.axis;
        const targets = options && Array.isArray(options.targets) ? options.targets : [];
        const tolerance = options && Number.isFinite(options.tolerance) ? options.tolerance : C.DEFAULT_TOLERANCE;
        if (!axis) return { ok: false, error: 'No optical axis was found.', targets: [] };

        const planned = targets.map(target => {
            const plan = planTranslation(target.center, axis, tolerance);
            return Object.assign({
                role: target.role,
                label: target.label || target.role,
                elementIds: target.elementIds || []
            }, plan);
        });

        const failing = planned.filter(plan => !plan.ok);
        if (failing.length) {
            return { ok: false, error: 'A component has no measurable geometry centre.', targets: planned };
        }
        return {
            ok: true,
            axis,
            tolerance,
            targets: planned,
            actionable: planned.some(plan => plan.actionable),
            aligned: planned.every(plan => plan.aligned),
            maxDistance: planned.reduce((value, plan) => Math.max(value, plan.distance), 0)
        };
    }

    OAT.optics = Object.freeze({ planTranslation, verifyTranslation, planAlignment });
})(typeof globalThis !== 'undefined' ? globalThis : this);
