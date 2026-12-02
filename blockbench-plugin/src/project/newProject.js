/*
 * Stage A: the "ARG Animated Model" entry in Blockbench's New Tab.
 *
 * Blockbench creates new projects from ModelFormat instances: the start screen renders every entry in
 * Formats whose show_on_start_screen is not false, and calls entry.new() when the create button is
 * pressed. This module registers a lightweight launcher format. Its new() delegates to the native
 * Bedrock Entity format (newProject('bedrock')), so the created project is a genuine Bedrock project
 * with the native codec, polygon mesh support, animation mode, display mode and Bedrock manager. The
 * launcher format is never assigned to a project and cannot be converted to.
 *
 * A new project starts empty: no bones are created, and the project can be converted into an ARG
 * Animated Model later with "Convert Project to ARG Animated Model".
 */
(function (global) {
    'use strict';

    const ARGWO = global.ARGWO = global.ARGWO || {};
    let format = null;

    function ensureArgStorage(project) {
        if (!project) return;
        if (ARGWO.argProject) {
            ARGWO.argProject.register();
            ARGWO.argProject.mark(project);
        }
        if (ARGWO.displayProjectProperty) {
            ARGWO.displayProjectProperty.register();
            ARGWO.displayProjectProperty.ensure(project);
        }
        if (!project.arg_weaponry_display || typeof project.arg_weaponry_display !== 'object') {
            project.arg_weaponry_display = {};
        }
    }

    function createArgProject(runtime) {
        if (typeof global.newProject !== 'function') {
            global.Blockbench.showMessageBox({
                title: 'ARG Animated Model',
                message: 'This Blockbench build does not expose project creation to plugins.',
                buttons: ['OK'],
                width: 460
            });
            return false;
        }
        if (!global.newProject('bedrock')) return false;

        const project = global.Project;
        if (project) {
            project.name = 'arg_animated_model';
            project.geometry_name = 'arg_weapon';
            ensureArgStorage(project);
            // No bones are created. The old starter created a "base" root, but ARG must not invent
            // geometry: a new project starts empty and the author decides which bones exist. ADS and
            // the compatibility panel report a missing base/ads_offset contract instead of relying on
            // an automatically generated one.
            project.saved = false;
        }

        if (global.Modes && global.Modes.options && global.Modes.options.edit) {
            global.Modes.options.edit.select();
        }
        if (runtime && runtime.displayEditor) runtime.displayEditor.projectChanged(true);
        if (runtime && runtime.openPanel) runtime.openPanel();
        if (runtime && runtime.refresh) runtime.refresh();
        if (global.Blockbench && global.Blockbench.showQuickMessage) {
            const meshy = ARGWO.meshy && ARGWO.meshy.active();
            global.Blockbench.showQuickMessage(meshy
                ? 'Created an ARG Animated Model (Bedrock Entity; Meshy polygon meshes active)'
                : 'Created an ARG Animated Model. Meshy is not enabled; polygon mesh authoring/export is unavailable.', 3200);
        }
        return true;
    }

    /*
     * ARG Animated Model is Bedrock Entity + ARG identity, so it is not a second model format.
     * Blockbench's native Convert Project dialog only knows formats in `Formats` with
     * `can_convert_to`; there is no separate destination API. This existing launcher format is
     * therefore exposed as a destination for projects whose cubes/meshes can survive Bedrock Entity
     * migration. `convertTo()` runs the shared conversion command and lets it perform Blockbench's
     * native format migration for non-Bedrock sources. It never selects the launcher format.
     */
    function installConversionDestination(instance, runtime) {
        if (!instance) return instance;
        try {
            Object.defineProperty(instance, 'can_convert_to', {
                configurable: true,
                enumerable: true,
                get() {
                    return Boolean(ARGWO.projectConversion
                        && ARGWO.projectConversion.nativeDestinationAvailable(global.Project));
                }
            });
        } catch (ignored) {
            // A future Blockbench version may make the field non-configurable; the launcher and the
            // explicit ARG command keep working, but the native entry is then unavailable.
        }
        instance.convertTo = function convertToArgAnimatedModel() {
            return ARGWO.projectConversion
                ? ARGWO.projectConversion.convert(runtime, { skipConfirmation: true })
                : false;
        };
        return instance;
    }

    function register(runtime) {
        if (format) return format;
        if (typeof global.ModelFormat !== 'function') return null;
        if (global.Formats && global.Formats[ARGWO.ARG_FORMAT_ID]) {
            format = installConversionDestination(global.Formats[ARGWO.ARG_FORMAT_ID], runtime);
            return format;
        }
        format = new global.ModelFormat(ARGWO.ARG_FORMAT_ID, {
            name: 'ARG Animated Model',
            description: 'Create or convert a Bedrock Entity weapon project with the ARG project marker and display document. No bones are added; the project stays a native Bedrock Entity project.',
            icon: ARGWO.ADS_ICON,
            category: 'minecraft',
            target: 'Minecraft: Bedrock Edition',
            show_on_start_screen: true,
            show_in_new_list: false,
            format_page: {
                content: [
                    { type: 'h3', text: 'ARG Weaponry Workshop Origins' },
                    {
                        type: 'p',
                        text: 'Creates a native Bedrock Entity project with the persistent ARG project marker and the project-persisted ARG display document. No bones are generated: build the bone hierarchy your weapon needs. Polygon meshes, animations, Bedrock display views and all native Blockbench tools stay available because the project uses the real Bedrock format.'
                    },
                    {
                        type: 'p',
                        text: 'Author base and ads_offset for the ADS contract, default_view and aiming_view for first-person placement, and camera for camera animation. Existing Bedrock projects can be converted from File → Convert Project (ARG Animated Model) or ARG Weaponry → Convert Project to ARG Animated Model. Meshy (plugin id meshy) is optional for ARG core features and required only for polygon mesh authoring/Bedrock poly_mesh export.'
                    }
                ],
                button_text: 'Create ARG Animated Model'
            },
            new() {
                return createArgProject(runtime);
            }
        });
        installConversionDestination(format, runtime);
        // The start screen's Vue instance captured the Formats object before the plugin loaded.
        if (global.StartScreen && global.StartScreen.vue && global.StartScreen.vue.$set) {
            global.StartScreen.vue.$set(global.Formats, ARGWO.ARG_FORMAT_ID, format);
        }
        return format;
    }

    function unregister() {
        if (!format) return;
        const vue = global.StartScreen && global.StartScreen.vue;
        if (vue) {
            if (vue.selected_format_id === ARGWO.ARG_FORMAT_ID) vue.selected_format_id = '';
            if (vue.$delete && global.Formats) vue.$delete(global.Formats, ARGWO.ARG_FORMAT_ID);
        }
        try { format.delete(); } catch (ignored) { /* already removed */ }
        format = null;
    }

    ARGWO.newProjectEntry = Object.freeze({
        register,
        unregister,
        create: createArgProject,
        current() {
            return format;
        }
    });
})(typeof globalThis !== 'undefined' ? globalThis : this);
