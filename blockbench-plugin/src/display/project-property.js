/* Project-scoped storage for the ARG display document. It never stores geometry or animation data. */
(function (global) {
    'use strict';

    const ARGWO = global.ARGWO = global.ARGWO || {};
    const PROPERTY = 'arg_weaponry_display';

    let property = null;

    function register() {
        if (property || typeof global.ModelProject === 'undefined' || typeof global.Property === 'undefined') return;
        property = new global.Property(global.ModelProject, 'object', PROPERTY, {
            default: {},
            exposed: false,
            label: 'ARG Display'
        });
        // Ordinary Bedrock projects receive the property's empty default in memory, but must not
        // gain an ARG field when saved. ARG identity comes from the explicit ARG project marker or
        // persisted ARG display data.
        property.copy = function copyArgDisplay(instance, target) {
            const value = instance && instance[PROPERTY];
            if (!value || typeof value !== 'object') return;
            const isArg = ARGWO.argProject
                ? ARGWO.argProject.isArgProject(instance)
                : Object.keys(value).length > 0;
            if (!isArg && !(ARGWO.argProject && ARGWO.argProject.hasArgDisplayData(instance))) return;
            target[PROPERTY] = structuredClone(value);
        };
    }

    function ensure(project) {
        if (!project) return null;
        if (ARGWO.argProject && !ARGWO.argProject.isArgProject(project)) {
            return project[PROPERTY] && typeof project[PROPERTY] === 'object' ? project[PROPERTY] : null;
        }
        if (project[PROPERTY] === undefined || project[PROPERTY] === null || typeof project[PROPERTY] !== 'object') {
            project[PROPERTY] = {};
        }
        return project[PROPERTY];
    }

    function unregister() {
        if (property) property.delete();
        property = null;
    }

    ARGWO.displayProjectProperty = Object.freeze({
        PROPERTY,
        register,
        ensure,
        unregister,
        isRegistered() {
            return Boolean(property);
        }
    });
})(typeof globalThis !== 'undefined' ? globalThis : this);
