/*
 * Alignment workflow: analysis, guarded write, verification and revert.
 *
 * Measurement happens on the live scene (world space), planning happens in the pure modules, and a
 * world-space correction is converted back into each element's parent space before it is written.
 * Nothing is written until the whole plan validates; if the post-write verification fails the
 * change is rolled back through Blockbench's own undo system.
 */
(function (global) {
    'use strict';

    const OAT = global.OAT = global.OAT || {};
    const C = OAT.constants;
    const M = OAT.math3;
    const G = OAT.geometry;
    const S = OAT.scene;

    const APPLY_ORDER = Object.freeze(['reticle', 'overlay', 'aperture', 'ring']);

    /**
     * Blockbench elements expose coordinates through getters/setters backed by internal state
     * (Cube.from/to/origin live in `_static.properties`, Mesh.origin and camera `position` are data
     * properties). Reading the property and checking for an array covers every case; arrays are
     * mutated in place so the internal references stay valid.
     */
    function arrayField(element, key) {
        if (!element) return null;
        let value;
        try {
            value = element[key];
        } catch (error) {
            return null;
        }
        return Array.isArray(value) && value.length >= 3 ? value : null;
    }

    function captureElement(element) {
        const record = { uuid: element.uuid, name: S.nodeName(element), fields: {} };
        for (const key of ['from', 'to', 'origin', 'position']) {
            const value = arrayField(element, key);
            if (value) record.fields[key] = value.slice();
        }
        return record;
    }

    function canTranslate(element) {
        if (!element) return false;
        if (typeof element.getUndoCopy !== 'function') return false;
        return Boolean(arrayField(element, 'from') || arrayField(element, 'position') || arrayField(element, 'origin'));
    }

    /** Applies a parent-space delta using the fields the element type actually owns. */
    function translateElementFields(element, localDelta) {
        const from = arrayField(element, 'from');
        const to = arrayField(element, 'to');
        if (from && to) {
            const origin = arrayField(element, 'origin');
            for (let axis = 0; axis < 3; axis++) {
                from[axis] += localDelta[axis];
                to[axis] += localDelta[axis];
                if (origin) origin[axis] += localDelta[axis];
            }
            return 'box';
        }
        const position = arrayField(element, 'position');
        if (position) {
            for (let axis = 0; axis < 3; axis++) position[axis] += localDelta[axis];
            return 'position';
        }
        const origin = arrayField(element, 'origin');
        if (origin) {
            for (let axis = 0; axis < 3; axis++) origin[axis] += localDelta[axis];
            return 'origin';
        }
        return null;
    }

    function restoreElementFields(element, record) {
        for (const key of Object.keys(record.fields)) {
            const target = arrayField(element, key);
            const saved = record.fields[key];
            if (!target || !saved) continue;
            for (let axis = 0; axis < 3; axis++) target[axis] = saved[axis];
        }
    }

    function refresh(elements) {
        const Canvas = global.Canvas;
        if (Canvas && typeof Canvas.updateView === 'function') {
            Canvas.updateView({
                elements,
                element_aspects: { transform: true, geometry: true }
            });
            return;
        }
        for (const element of elements) {
            const controller = element.constructor && element.constructor.preview_controller;
            if (!controller) continue;
            if (typeof controller.updateTransform === 'function') controller.updateTransform(element);
            if (typeof controller.updateGeometry === 'function') controller.updateGeometry(element);
        }
    }

    function geometrySignature(element) {
        const from = arrayField(element, 'from');
        const to = arrayField(element, 'to');
        const mesh = element.mesh;
        const attribute = mesh && mesh.geometry && mesh.geometry.attributes
            ? mesh.geometry.attributes.position
            : null;
        const uv = mesh && mesh.geometry && mesh.geometry.attributes && mesh.geometry.attributes.uv
            ? Array.from(mesh.geometry.attributes.uv.array.slice(0, 24))
            : null;
        return {
            size: from && to ? [to[0] - from[0], to[1] - from[1], to[2] - from[2]] : null,
            vertexCount: attribute ? attribute.count : 0,
            faces: element.faces ? Object.keys(element.faces).sort().join(',') : null,
            uv
        };
    }

    function signaturesMatch(before, after) {
        if (before.vertexCount !== after.vertexCount) return 'vertex count changed';
        if (before.faces !== after.faces) return 'faces changed';
        if (JSON.stringify(before.uv) !== JSON.stringify(after.uv)) return 'UVs changed';
        if (before.size && after.size) {
            for (let axis = 0; axis < 3; axis++) {
                if (Math.abs(before.size[axis] - after.size[axis]) > 1e-9) return 'cube size changed';
            }
        }
        return null;
    }

    function emptyReport(kind, tone, message) {
        return {
            kind,
            tone,
            message,
            messages: message ? [message] : [],
            blocking: message ? [message] : [],
            warnings: [],
            components: [],
            canAlign: false,
            plan: null,
            axis: null,
            roles: null,
            ownership: null
        };
    }

    /**
     * Reads the current model and returns a full diagnostic report. Nothing is modified here.
     */
    function analyze(options) {
        const opts = options || {};
        const tolerance = Number.isFinite(opts.tolerance) ? opts.tolerance : C.DEFAULT_TOLERANCE;
        const forwardAxis = M.isVec(opts.forwardAxis) ? opts.forwardAxis : C.DEFAULT_FORWARD_AXIS;

        if (!global.Project || !global.Outliner) {
            return emptyReport('no_project', 'neutral', 'Open a Blockbench project to analyze an optic.');
        }

        const snapshot = S.buildSnapshot();
        if (!snapshot.nodes.length) {
            return emptyReport('empty', 'neutral', 'This project has no outliner nodes to analyze.');
        }

        const selection = S.selectedIds(snapshot);
        const resolution = OAT.roles.resolveAlignmentRoles(snapshot, { selectedIds: selection });
        const roles = resolution.roles;
        const report = {
            kind: 'blocked',
            tone: 'bad',
            message: '',
            project: { uuid: snapshot.projectUuid, name: snapshot.projectName },
            selectionUsed: selection.length > 0,
            roles,
            blocking: resolution.blocking.slice(),
            warnings: resolution.warnings.slice(),
            tolerance,
            forwardAxis: forwardAxis.slice(),
            axis: null,
            anchor: null,
            ownership: null,
            plan: null,
            components: [],
            canAlign: false
        };

        if (resolution.axisAnchorId) {
            const anchor = snapshot.live[resolution.axisAnchorId];
            report.anchor = {
                id: resolution.axisAnchorId,
                name: roles.camera.name,
                kind: roles.camera.kind || 'unknown'
            };
            if (anchor) {
                report.axis = S.axisFor(anchor, forwardAxis);
                if (!report.axis) {
                    report.blocking.push('The camera anchor has no usable world rotation.');
                }
            }
        }

        const ownership = OAT.ownership.assignGeometry(snapshot.nodes, roles);
        report.ownership = {
            reticle: ownership.ownership.reticle.slice(),
            overlay: ownership.ownership.overlay.slice(),
            aperture: ownership.ownership.aperture.slice(),
            ring: ownership.ownership.ring.slice(),
            conflicts: ownership.conflicts.slice()
        };
        const index = OAT.roles.createIndex(snapshot.nodes);
        const byRole = {};

        for (const role of APPLY_ORDER) {
            const entry = roles[role] || { status: 'missing' };
            const component = {
                role,
                label: C.ROLE_LABELS[role],
                status: entry.status,
                name: entry.name || null,
                path: entry.path || null,
                via: entry.via || null,
                reason: entry.reason || null,
                elementIds: (ownership.ownership[role] || []).slice(),
                center: null,
                size: null,
                vertexCount: 0,
                distance: null,
                aligned: false,
                sharedWith: null,
                note: null
            };
            if (component.elementIds.length) {
                const vertices = [];
                for (const id of component.elementIds) {
                    vertices.push(...S.componentWorldVertices(snapshot.live[id]));
                }
                const bounds = G.bounds(vertices);
                if (bounds) {
                    component.center = bounds.center;
                    component.size = bounds.size;
                    component.vertexCount = bounds.count;
                }
            }
            byRole[role] = component;
            report.components.push(component);
        }

        // Shared geometry: a role whose only geometry is owned by a higher-priority role.
        for (const role of APPLY_ORDER) {
            const component = byRole[role];
            const entry = roles[role];
            if (component.elementIds.length || !entry || entry.status !== 'found' || !entry.id) continue;
            const inside = Object.keys(ownership.ownerOf)
                .filter(id => OAT.roles.isInsideSubtree(index, id, entry.id));
            if (!inside.length) continue;
            const owner = ownership.ownerOf[inside[0]];
            const ownerComponent = byRole[owner];
            if (ownerComponent && ownerComponent.center) {
                component.sharedWith = owner;
                component.center = ownerComponent.center.slice();
                component.size = ownerComponent.size ? ownerComponent.size.slice() : null;
                component.vertexCount = ownerComponent.vertexCount;
                component.note = 'Shares the ' + C.ROLE_LABELS[owner].toLowerCase()
                    + ' geometry, so it moves with it.';
            }
        }

        if (report.axis) {
            const targets = APPLY_ORDER
                .filter(role => byRole[role].center && !byRole[role].sharedWith)
                .map(role => ({
                    role,
                    label: C.ROLE_LABELS[role],
                    center: byRole[role].center,
                    elementIds: byRole[role].elementIds.slice()
                }));
            report.plan = OAT.optics.planAlignment({ axis: report.axis, tolerance, targets });
            if (!report.plan.ok) report.blocking.push(report.plan.error);
            for (const target of report.plan.targets || []) {
                const component = byRole[target.role];
                if (!component) continue;
                component.distance = target.distance;
                component.aligned = target.aligned;
                component.correction = target.correction;
                component.along = target.along;
                component.onAxis = target.onAxis;
            }
            for (const role of APPLY_ORDER) {
                const component = byRole[role];
                if (!component.sharedWith) continue;
                const owner = byRole[component.sharedWith];
                component.distance = owner.distance;
                component.aligned = owner.aligned;
            }
        }

        for (const role of ['overlay', 'reticle']) {
            if (!byRole[role].center) {
                report.blocking.push(C.ROLE_LABELS[role] + ' has no measurable geometry to align.');
            }
        }

        report.canAlign = report.blocking.length === 0
            && Boolean(report.axis)
            && Boolean(report.plan && report.plan.ok);

        const measured = report.components.filter(component => Number.isFinite(component.distance));
        report.maxDistance = measured.reduce((value, component) => Math.max(value, component.distance), 0);
        report.kind = report.canAlign ? (report.plan.actionable ? 'ready' : 'aligned') : 'blocked';
        report.tone = report.canAlign ? (report.plan.actionable ? 'warn' : 'good') : 'bad';
        report.message = report.canAlign
            ? (report.plan.actionable
                ? 'Ready to align: ' + report.plan.targets.filter(target => target.actionable).length
                    + ' component(s) need a correction.'
                : 'All optical components are already aligned.')
            : (report.blocking[0] || 'The optic could not be resolved.');
        return report;
    }

    /**
     * Applies the planned corrections as a single undoable edit and verifies the result.
     * The function refuses to write anything when a component is missing, ambiguous or not
     * translatable, and rolls back through undo when the post-write verification fails.
     */
    function performAlignment(options) {
        const report = analyze(options);
        if (!report.canAlign) {
            return { ok: false, report, message: report.blocking[0] || 'Nothing can be aligned safely.' };
        }
        if (!report.plan.actionable) {
            return { ok: true, report, applied: 0, message: 'Everything is already aligned; nothing was changed.' };
        }

        const snapshot = S.buildSnapshot();
        const byRole = {};
        for (const component of report.components) byRole[component.role] = component;

        const work = [];
        for (const target of report.plan.targets) {
            if (!target.actionable) continue;
            const component = byRole[target.role];
            if (!component || component.sharedWith) continue;
            for (const id of component.elementIds) {
                const element = snapshot.live[id];
                if (!canTranslate(element)) {
                    const name = element ? S.nodeName(element) : id;
                    return {
                        ok: false,
                        report,
                        message: 'The element "' + name + '" cannot be translated safely, so nothing was changed.'
                    };
                }
                work.push({ role: target.role, element, correction: target.correction });
            }
        }
        if (!work.length) {
            return { ok: true, report, applied: 0, message: 'Nothing needed to move.' };
        }

        const captures = work.map(entry => captureElement(entry.element));
        const signatures = work.map(entry => geometrySignature(entry.element));
        const elements = work.map(entry => entry.element);
        const Undo = global.Undo;
        if (!Undo) {
            return { ok: false, report, message: 'The undo system is unavailable, so nothing was changed.' };
        }

        Undo.initEdit({ elements, outliner: false });
        try {
            for (const entry of work) {
                const parent = S.parentWorldTransform(entry.element);
                const rotationOnly = { position: [0, 0, 0], quaternion: parent.quaternion };
                const local = M.transformInverseVector(rotationOnly, entry.correction);
                const scaled = [
                    local[0] / parent.scale[0],
                    local[1] / parent.scale[1],
                    local[2] / parent.scale[2]
                ];
                translateElementFields(entry.element, scaled);
            }
            refresh(elements);
            Undo.finishEdit('Optic Alignment: align to camera axis');
        } catch (error) {
            try { Undo.cancelEdit(true); } catch (ignored) { /* already rolled back */ }
            try { refresh(elements); } catch (ignored) { /* nothing else to do */ }
            return {
                ok: false,
                report,
                message: 'Alignment failed and was rolled back: ' + (error && error.message || error)
            };
        }

        const after = analyze(options);
        const afterByRole = {};
        for (const component of after.components) afterByRole[component.role] = component;
        const problems = [];
        for (const role of APPLY_ORDER) {
            const component = afterByRole[role];
            if (!component || !Number.isFinite(component.distance)) continue;
            if (component.distance > Math.max(after.tolerance, 1e-6)) {
                problems.push(C.ROLE_LABELS[role] + ' is still ' + M.formatNumber(component.distance, 6)
                    + ' away from the axis');
            }
        }
        for (let index = 0; index < work.length; index++) {
            const issue = signaturesMatch(signatures[index], geometrySignature(work[index].element));
            if (issue) problems.push(S.nodeName(work[index].element) + ': ' + issue);
        }
        if (problems.length) {
            try { Undo.undo(); } catch (ignored) { /* best effort rollback */ }
            return {
                ok: false,
                report: after,
                rolledBack: true,
                message: 'Verification failed, so the changes were rolled back: ' + problems.join('; ')
            };
        }

        return {
            ok: true,
            report: after,
            applied: work.length,
            captures,
            projectUuid: snapshot.projectUuid,
            roles: work.map(entry => entry.role).filter((role, index, list) => list.indexOf(role) === index),
            message: 'Aligned ' + work.length + ' geometry element(s) to the camera axis.'
        };
    }

    /** Restores the element values captured before the last alignment, as one undoable edit. */
    function revertAlignment(state) {
        if (!state || !Array.isArray(state.captures) || !state.captures.length) {
            return { ok: false, message: 'There is no recorded alignment to revert.' };
        }
        const snapshot = S.buildSnapshot();
        if (state.projectUuid && snapshot.projectUuid && state.projectUuid !== snapshot.projectUuid) {
            return { ok: false, message: 'A different project is open; the recorded alignment was discarded.' };
        }
        const elements = [];
        const records = [];
        for (const capture of state.captures) {
            const element = snapshot.live[capture.uuid];
            if (!element) {
                return {
                    ok: false,
                    message: 'An aligned element no longer exists, so the revert was cancelled.'
                };
            }
            elements.push(element);
            records.push(capture);
        }
        const Undo = global.Undo;
        if (!Undo) return { ok: false, message: 'The undo system is unavailable.' };
        Undo.initEdit({ elements, outliner: false });
        try {
            records.forEach((record, index) => restoreElementFields(elements[index], record));
            refresh(elements);
            Undo.finishEdit('Optic Alignment: revert last alignment');
        } catch (error) {
            try { Undo.cancelEdit(true); } catch (ignored) { /* already rolled back */ }
            return { ok: false, message: 'Revert failed: ' + (error && error.message || error) };
        }
        return {
            ok: true,
            message: 'Restored the state before the last alignment (' + elements.length + ' element(s)).'
        };
    }

    OAT.align = Object.freeze({
        analyze,
        performAlignment,
        revertAlignment,
        captureElement,
        restoreElementFields,
        translateElementFields,
        canTranslate,
        geometrySignature
    });
})(typeof globalThis !== 'undefined' ? globalThis : this);
