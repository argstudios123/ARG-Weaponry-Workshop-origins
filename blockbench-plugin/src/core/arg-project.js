/*
 * Persistent ARG project identity.
 *
 * Normal Bedrock projects must stay completely outside ARG functionality. Identity is therefore an
 * explicit project marker, never a bone/mesh/geometry heuristic. The marker property is persisted in
 * the .bbmodel only when it is true, so ordinary projects do not gain an ARG field when saved.
 *
 * Legacy ARG projects from before the marker are recognized only from persisted ARG data:
 * - a non-empty arg_weaponry_display document, or
 * - the legacy ARG Animated Model geometry identifier / name.
 * Bones, mesh counts and edited geometry are deliberately not consulted.
 */
(function (global) {
    'use strict';

    const ARGWO = global.ARGWO = global.ARGWO || {};
    const PROPERTY = 'arg_weaponry_project';
    const DISPLAY_PROPERTY = 'arg_weaponry_display';
    const LEGACY_GEOMETRY_NAME = 'arg_weapon';
    const LEGACY_PROJECT_NAME = 'arg_animated_model';
    let property = null;

    function register() {
        if (property || typeof global.ModelProject === 'undefined' || typeof global.Property === 'undefined') return;
        property = new global.Property(global.ModelProject, 'boolean', PROPERTY, {
            default: false,
            exposed: false,
            label: 'ARG Project'
        });
        // Never write "arg_weaponry_project: false" into ordinary projects. Only an explicit true
        // marker is part of an ARG project's saved data.
        property.copy = function copyArgMarker(instance, target) {
            if (instance && instance[PROPERTY] === true) target[PROPERTY] = true;
        };
    }

    function isObject(value) {
        return value !== null && typeof value === 'object' && !Array.isArray(value);
    }

    function hasArgDisplayData(project) {
        const document = project && project[DISPLAY_PROPERTY];
        if (!isObject(document)) return false;
        const views = isObject(document.display_views) ? document.display_views
            : isObject(document.display) ? document.display : null;
        if (views && Object.keys(views).length) return true;
        for (const key of ['animations', 'model', 'texture', 'slot']) {
            if (typeof document[key] === 'string' && document[key].trim()) return true;
        }
        return false;
    }

    function isLegacyArgProject(project) {
        if (!project) return false;
        if (hasArgDisplayData(project)) return true;
        // The ARG Animated Model creator has always set this explicit identifier (or name). It is
        // project metadata written by ARG, not evidence read from bones or geometry.
        return project.geometry_name === LEGACY_GEOMETRY_NAME
            || project.name === LEGACY_PROJECT_NAME;
    }

    function isExplicitlyMarked(project) {
        return Boolean(project && project[PROPERTY] === true);
    }

    function isArgProject(project) {
        return isExplicitlyMarked(project) || isLegacyArgProject(project);
    }

    function mark(project) {
        if (!project) return false;
        if (project[PROPERTY] !== true) {
            project[PROPERTY] = true;
            if (project.saved) project.saved = false;
        }
        return true;
    }

    function unmark(project) {
        if (!project) return false;
        if (project[PROPERTY] !== false) {
            project[PROPERTY] = false;
            if (project.saved) project.saved = false;
        }
        return true;
    }

    function status(project) {
        return {
            marker: isExplicitlyMarked(project),
            legacy: !isExplicitlyMarked(project) && isLegacyArgProject(project),
            argProject: isArgProject(project),
            displayData: hasArgDisplayData(project)
        };
    }

    ARGWO.argProject = Object.freeze({
        PROPERTY,
        DISPLAY_PROPERTY,
        LEGACY_GEOMETRY_NAME,
        LEGACY_PROJECT_NAME,
        register,
        unregister() {
            if (property) property.delete();
            property = null;
        },
        isRegistered() {
            return Boolean(property);
        },
        isObject,
        hasArgDisplayData,
        isLegacyArgProject,
        isExplicitlyMarked,
        isArgProject,
        mark,
        unmark,
        status
    });
})(typeof globalThis !== 'undefined' ? globalThis : this);
