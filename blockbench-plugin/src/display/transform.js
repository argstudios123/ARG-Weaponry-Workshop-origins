/*
 * ARG display transform mathematics.
 *
 * Authoritative order: T * Rz * Ry * Rx * S.
 * - composeForArg() uses translation / 16, matching DisplayTransformMatrix.
 * - composeForViewport() uses raw translation because Blockbench's display_base
 *   operates in model units where 16 units = 1 block; the visual result is the same.
 * - composeForStaticItem() additionally applies Blockbench's model-group position
 *   (0, -8, 0) model units, i.e. the centre of the 16-unit block is the item origin.
 *   The Minecraft mod applies that same alignment in ViewBoneTransform.staticItemPlacement().
 *
 * Matrices are Three.js/WebGL column-major 4x4 arrays and are pure data.
 */
(function (global) {
    'use strict';

    const ARGWO = global.ARGWO = global.ARGWO || {};

    const IDENTITY = Object.freeze([1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1]);
    const UNITS_PER_BLOCK = 16;

    /*
     * Where the item origin sits in the model space, in model units. A Bedrock model is authored on
     * Blockbench's centred grid: X and Z are already centred on zero and the nominal 16-unit block spans
     * Y 0..16, so the centre of the block is (0, 8, 0). Blockbench's Display mode puts the model group at
     * (0, -8, 0) inside display_base (`Project.model_3d.position.y = -8`), and the mod reproduces that in
     * ViewBoneTransform.staticItemPlacement(). Display values are measured from that item origin, so this
     * offset is model normalisation, never part of the authored transform.
     */
    const MODEL_ORIGIN = Object.freeze([0, 8, 0]);

    function finite(value, fallback) {
        return typeof value === 'number' && Number.isFinite(value) ? value : fallback;
    }

    function vector(value, fallback) {
        if (!Array.isArray(value) || value.length < 3) return fallback();
        return [finite(value[0], fallback()[0]), finite(value[1], fallback()[1]), finite(value[2], fallback()[2])];
    }

    function multiply(a, b) {
        const out = new Array(16);
        for (let col = 0; col < 4; col++) {
            for (let row = 0; row < 4; row++) {
                let sum = 0;
                for (let k = 0; k < 4; k++) sum += a[k * 4 + row] * b[col * 4 + k];
                out[col * 4 + row] = sum;
            }
        }
        return out;
    }

    function translation(x, y, z) {
        return [1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, x, y, z, 1];
    }

    function rotationX(degrees) {
        const angle = degrees * Math.PI / 180;
        const c = Math.cos(angle), s = Math.sin(angle);
        return [1, 0, 0, 0, 0, c, s, 0, 0, -s, c, 0, 0, 0, 0, 1];
    }

    function rotationY(degrees) {
        const angle = degrees * Math.PI / 180;
        const c = Math.cos(angle), s = Math.sin(angle);
        return [c, 0, -s, 0, 0, 1, 0, 0, s, 0, c, 0, 0, 0, 0, 1];
    }

    function rotationZ(degrees) {
        const angle = degrees * Math.PI / 180;
        const c = Math.cos(angle), s = Math.sin(angle);
        return [c, s, 0, 0, -s, c, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1];
    }

    function scaling(x, y, z) {
        return [x, 0, 0, 0, 0, y, 0, 0, 0, 0, z, 0, 0, 0, 0, 1];
    }

    function compose(transform) {
        const source = transform || {};
        const t = vector(source.translation, () => [0, 0, 0]);
        const r = vector(source.rotation, () => [0, 0, 0]);
        const s = vector(source.scale, () => [1, 1, 1]);
        let matrix = multiply(translation(t[0] / UNITS_PER_BLOCK, t[1] / UNITS_PER_BLOCK, t[2] / UNITS_PER_BLOCK),
            rotationZ(r[2]));
        matrix = multiply(matrix, rotationY(r[1]));
        matrix = multiply(matrix, rotationX(r[0]));
        matrix = multiply(matrix, scaling(s[0], s[1], s[2]));
        return matrix;
    }

    function composeForArg(transform) {
        return compose(transform);
    }

    /*
     * The static item-model matrix: the authored display transform applied to a model whose item origin is
     * the centre of the 16-unit block. Equivalent to the mod's
     * DisplayTransformMatrix.of(transform) * ViewBoneTransform.staticItemPlacement() once the Bedrock X
     * mirror and the 1/16 conversion are accounted for. Used by parity tests and by any future in-editor
     * projection; the native Display viewport already applies the same model-group offset itself.
     */
    function composeForStaticItem(transform) {
        return multiply(compose(transform),
            translation(0, -MODEL_ORIGIN[1] / UNITS_PER_BLOCK, 0));
    }

    function composeForViewport(transform) {
        const source = transform || {};
        const t = vector(source.translation, () => [0, 0, 0]);
        const r = vector(source.rotation, () => [0, 0, 0]);
        const s = vector(source.scale, () => [1, 1, 1]);
        let matrix = multiply(translation(t[0], t[1], t[2]), rotationZ(r[2]));
        matrix = multiply(matrix, rotationY(r[1]));
        matrix = multiply(matrix, rotationX(r[0]));
        matrix = multiply(matrix, scaling(s[0], s[1], s[2]));
        return matrix;
    }

    function apply(matrix, point) {
        const x = finite(point && point[0], 0), y = finite(point && point[1], 0), z = finite(point && point[2], 0);
        return [
            matrix[0] * x + matrix[4] * y + matrix[8] * z + matrix[12],
            matrix[1] * x + matrix[5] * y + matrix[9] * z + matrix[13],
            matrix[2] * x + matrix[6] * y + matrix[10] * z + matrix[14]
        ];
    }

    function isCollapsed(matrix) {
        if (!Array.isArray(matrix) || matrix.length !== 16) return true;
        const eps = 1.0E-6;
        const x = matrix[0] * matrix[0] + matrix[1] * matrix[1] + matrix[2] * matrix[2];
        const y = matrix[4] * matrix[4] + matrix[5] * matrix[5] + matrix[6] * matrix[6];
        const z = matrix[8] * matrix[8] + matrix[9] * matrix[9] + matrix[10] * matrix[10];
        return x <= eps || y <= eps || z <= eps;
    }

    function normalize(transform) {
        const source = transform || {};
        return {
            translation: vector(source.translation, () => [0, 0, 0]),
            rotation: vector(source.rotation, () => [0, 0, 0]),
            scale: vector(source.scale, () => [1, 1, 1])
        };
    }

    ARGWO.displayTransform = Object.freeze({
        UNITS_PER_BLOCK,
        MODEL_ORIGIN,
        IDENTITY,
        multiply,
        translation,
        rotationX,
        rotationY,
        rotationZ,
        scaling,
        composeForArg,
        composeForStaticItem,
        composeForViewport,
        apply,
        isCollapsed,
        normalize,
        order: Object.freeze(['T', 'Rz', 'Ry', 'Rx', 'S'])
    });
})(typeof globalThis !== 'undefined' ? globalThis : this);
