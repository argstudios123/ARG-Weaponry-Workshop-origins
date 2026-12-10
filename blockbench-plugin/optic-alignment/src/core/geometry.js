/*
 * Pure geometry helpers: bounds, geometric centres and optical-axis projections.
 */
(function (global) {
    'use strict';

    const OAT = global.OAT = global.OAT || {};
    const M = OAT.math3;

    /**
     * Bounding box of world-space points.
     * The centre of the axis-aligned bounds is the geometric centre reported to the user; it is
     * computed from real vertices, never from a bone pivot.
     */
    function bounds(points) {
        if (!Array.isArray(points) || points.length === 0) return null;
        const min = [Infinity, Infinity, Infinity];
        const max = [-Infinity, -Infinity, -Infinity];
        let count = 0;
        for (const point of points) {
            if (!M.isVec(point)) continue;
            for (let axis = 0; axis < 3; axis++) {
                if (point[axis] < min[axis]) min[axis] = point[axis];
                if (point[axis] > max[axis]) max[axis] = point[axis];
            }
            count++;
        }
        if (count === 0) return null;
        return {
            min,
            max,
            center: [(min[0] + max[0]) / 2, (min[1] + max[1]) / 2, (min[2] + max[2]) / 2],
            size: [max[0] - min[0], max[1] - min[1], max[2] - min[2]],
            count
        };
    }

    function centroid(points) {
        if (!Array.isArray(points) || points.length === 0) return null;
        const sum = [0, 0, 0];
        let count = 0;
        for (const point of points) {
            if (!M.isVec(point)) continue;
            sum[0] += point[0];
            sum[1] += point[1];
            sum[2] += point[2];
            count++;
        }
        if (count === 0) return null;
        return [sum[0] / count, sum[1] / count, sum[2] / count];
    }

    /** Validates and normalises an {origin, direction} optical axis description. */
    function makeAxis(origin, direction) {
        if (!M.isVec(origin) || !M.isVec(direction)) return null;
        const unit = M.normalize(direction);
        if (M.isZero(unit)) return null;
        return { origin: M.clone(origin), direction: unit };
    }

    /**
     * Projects a point onto the optical axis.
     *   along         signed distance along the direction
     *   perpendicular vector from the axis to the point (zero when exactly on the axis)
     *   distance      length of the perpendicular vector
     *   onAxis        closest point on the axis
     */
    function projectOnAxis(point, axis) {
        if (!M.isVec(point) || !axis) return null;
        const relative = M.sub(point, axis.origin);
        const along = M.dot(relative, axis.direction);
        const onAxis = M.add(axis.origin, M.scale(axis.direction, along));
        const perpendicular = M.sub(point, onAxis);
        return {
            point: M.clone(point),
            along,
            onAxis,
            perpendicular,
            distance: M.length(perpendicular)
        };
    }

    /** Distance from a point to the line, without building the projection result. */
    function axisDistance(point, axis) {
        const projection = projectOnAxis(point, axis);
        return projection ? projection.distance : Infinity;
    }

    OAT.geometry = Object.freeze({ bounds, centroid, makeAxis, projectOnAxis, axisDistance });
})(typeof globalThis !== 'undefined' ? globalThis : this);
