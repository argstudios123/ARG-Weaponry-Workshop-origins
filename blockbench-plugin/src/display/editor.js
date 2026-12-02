/*
 * ARG display controller.
 *
 * Blockbench's native Display editor is the only transform editor. This controller:
 * - keeps the durable ARG document in Project.arg_weaponry_display;
 * - projects that document onto the seven ARG-owned native DisplaySlots;
 * - observes native edits and copies them back into the ARG document;
 * - runs ARG display JSON import/export.
 *
 * It never writes display_base.matrix, Project.model_3d, cubes, meshes, bones, UVs, textures or
 * animations. Preview ownership belongs entirely to the native Display mode.
 */
(function (global) {
    'use strict';

    const ARGWO = global.ARGWO = global.ARGWO || {};

    function create(runtime) {
        return {
            revision: 0,
            config: ARGWO.displayConfig.emptyConfig(),
            selectedContext: 'thirdperson_righthand',
            syncEnabled: true,
            lastMessage: '',
            lastTone: 'neutral',
            lastWarnings: [],
            projectUuid: null,
            argProject: false,
            baseline: {},
            handles: [],
            displayModePrepared: false,
            syncing: false,

            init() {
                ARGWO.displayProjectProperty.register();
                this.bindEvents();
                this.projectChanged(true);
            },

            bindEvents() {
                const Blockbench = global.Blockbench;
                if (!Blockbench || typeof Blockbench.on !== 'function') return;
                const keep = handle => { if (handle) this.handles.push(handle); };
                keep(Blockbench.on('select_project new_project close_project', () => this.projectChanged()));
                keep(Blockbench.on('select_mode', event => {
                    if (event && event.mode && event.mode.id === 'display') this.onDisplayModeEntered();
                }));
                keep(Blockbench.on('unselect_mode', event => {
                    if (event && event.mode && event.mode.id === 'display') this.onDisplayModeExited();
                }));
                keep(Blockbench.on('finish_edit', event => this.onEditCommitted(event)));
                keep(Blockbench.on('undo redo', () => this.onHistoryChanged()));
                // select_project fires before a codec has parsed the project data and before
                // ModelProject properties are merged, so the durable ARG document is re-read after
                // the codecs report a completed parse.
                const codecs = global.Codecs || {};
                ['project', 'bedrock', 'bedrock_old'].forEach(id => {
                    const codec = codecs[id];
                    if (codec && typeof codec.on === 'function') {
                        keep(codec.on('parsed', () => this.projectLoaded()));
                    }
                });
            },

            projectLoaded() {
                const project = global.Project || null;
                if (!project) return;
                this.argProject = Boolean(ARGWO.argProject && ARGWO.argProject.isArgProject(project));
                if (!this.argProject) {
                    this.releaseNativeWorkspace();
                    this.baseline = {};
                    this.config = ARGWO.displayConfig.emptyConfig();
                    this.changed();
                    return;
                }
                this.config = ARGWO.displayConfig.readProject(project);
                this.ensureProjectStorage(project);
                this.baseline = {};
                if (ARGWO.displayNative.inDisplayMode()) {
                    this.displayModePrepared = false;
                    this.onDisplayModeEntered();
                } else if (project) {
                    this.prepareNative(project, false);
                }
                this.changed();
            },

            projectChanged(initial) {
                const project = global.Project || null;
                const uuid = project && project.uuid || null;
                this.argProject = Boolean(project && ARGWO.argProject && ARGWO.argProject.isArgProject(project));
                if (!this.argProject) {
                    this.releaseNativeWorkspace();
                    this.projectUuid = uuid;
                    this.baseline = {};
                    this.config = ARGWO.displayConfig.emptyConfig();
                    this.selectedContext = ARGWO.displayConfig.CONTEXTS[0];
                    this.changed();
                    return;
                }
                if (uuid !== this.projectUuid) {
                    this.releaseNativeWorkspace();
                    this.projectUuid = uuid;
                    this.baseline = {};
                    this.config = ARGWO.displayConfig.readProject(project);
                    this.ensureProjectStorage(project);
                    const configured = ARGWO.displayConfig.configuredContexts(this.config);
                    const nativeContext = ARGWO.displayNative.argContextFor(ARGWO.displayNative.activeNativeSlot());
                    if (nativeContext) this.selectedContext = nativeContext;
                    else if (configured.length) this.selectedContext = configured[0];
                    else this.selectedContext = ARGWO.displayConfig.CONTEXTS[0];
                    if (!initial && project) {
                        this.lastMessage = 'Loaded the ARG display configuration from the project.';
                        this.lastTone = 'neutral';
                    }
                    if (project) this.prepareNative(project, false);
                } else if (project) {
                    this.ensureProjectStorage(project);
                    if (ARGWO.displayNative.inDisplayMode()) this.onDisplayModeEntered();
                }
                this.changed();
            },

            isArgProject(project) {
                return Boolean(ARGWO.argProject && ARGWO.argProject.isArgProject(project || global.Project));
            },

            ensureProjectStorage(project) {
                if (project && this.isArgProject(project) && global.Format && global.Format.id === 'bedrock') {
                    ARGWO.displayProjectProperty.ensure(project);
                }
            },

            /* ---------- native workspace ---------- */

            prepareNative(project, clearUndeclared) {
                if (!this.isArgProject(project) || !ARGWO.displayNative.isBedrockProject(project)) return null;
                const result = ARGWO.displayNativeSync.mute(() =>
                    ARGWO.displayNative.projectToNative(project, this.config, {
                        clearUndeclared: Boolean(clearUndeclared),
                        resetUnsupported: true
                    }));
                this.baseline = ARGWO.displayNative.nativeSnapshot(project);
                return result;
            },

            onDisplayModeEntered() {
                if (this.displayModePrepared) {
                    this.changed();
                    return;
                }
                const project = global.Project;
                if (!this.isArgProject(project) || !ARGWO.displayNative.isBedrockProject(project)) return;
                ARGWO.displayNativeSync.applyRotationOrder();
                ARGWO.displayNativeSync.install({
                    onChanged: slotId => this.onNativeChanged(slotId)
                });
                this.prepareNative(project, false);
                this.displayModePrepared = true;
                const nativeContext = ARGWO.displayNative.argContextFor(ARGWO.displayNative.activeNativeSlot());
                if (nativeContext) this.selectedContext = nativeContext;
                this.onNativeChanged(ARGWO.displayNative.activeNativeSlot());
            },

            onDisplayModeExited() {
                ARGWO.displayNativeSync.uninstall();
                ARGWO.displayNativeSync.restoreRotationOrder();
                this.displayModePrepared = false;
                this.baseline = {};
                this.changed();
            },

            releaseNativeWorkspace() {
                ARGWO.displayNativeSync.uninstall();
                ARGWO.displayNativeSync.restoreRotationOrder();
                this.displayModePrepared = false;
                this.baseline = {};
            },

            onNativeChanged(slotId) {
                if (!this.syncEnabled || this.syncing) {
                    this.changed();
                    return;
                }
                const project = global.Project;
                if (!this.isArgProject(project) || !ARGWO.displayNative.isBedrockProject(project)) return;
                const argContext = ARGWO.displayNative.argContextFor(slotId);
                if (!argContext) {
                    // firstperson_* and embedded are native-only. Never map them onto ARG data.
                    this.changed();
                    return;
                }
                this.selectedContext = argContext;
                this.syncContext(argContext);
                this.changed();
            },

            onEditCommitted(event) {
                if (!this.isArgProject(global.Project)) return;
                if (!event || !event.aspects || !event.aspects.display_slots) return;
                const slots = Array.isArray(event.aspects.display_slots) ? event.aspects.display_slots : [];
                slots.forEach(slotId => {
                    const argContext = ARGWO.displayNative.argContextFor(slotId);
                    if (argContext && this.syncEnabled) this.syncContext(argContext);
                });
                this.changed();
            },

            onHistoryChanged() {
                if (!this.isArgProject(global.Project)) return;
                if (!this.syncEnabled) {
                    this.changed();
                    return;
                }
                this.syncAll(false);
                this.changed();
            },

            syncContext(argContext) {
                const project = global.Project;
                if (!project || !this.isArgProject(project)) return { changed: false };
                if (!this.baseline[argContext]) {
                    // First observation of this native slot: record it instead of overwriting ARG
                    // with values that were never edited by the user.
                    const snapshot = ARGWO.displayNative.nativeSnapshot(project, [argContext]);
                    if (snapshot[argContext]) this.baseline[argContext] = snapshot[argContext];
                    return { changed: false };
                }
                const baseline = {};
                baseline[argContext] = this.baseline[argContext];
                let result;
                this.syncing = true;
                try {
                    result = ARGWO.displayNative.readIntoConfig(this.config, project, {
                        contexts: [argContext],
                        baseline
                    });
                } finally {
                    this.syncing = false;
                }
                const snapshot = ARGWO.displayNative.nativeSnapshot(project, [argContext]);
                if (snapshot[argContext]) this.baseline[argContext] = snapshot[argContext];
                if (result.changed) {
                    this.config = result.config;
                    this.persist();
                }
                return result;
            },

            syncAll(force) {
                const project = global.Project;
                if (!project || !this.isArgProject(project)) return { changed: false, changedContexts: [] };
                let result;
                this.syncing = true;
                try {
                    result = ARGWO.displayNative.readIntoConfig(this.config, project, {
                        contexts: ARGWO.displayConfig.CONTEXTS,
                        baseline: this.baseline,
                        force: Boolean(force)
                    });
                } finally {
                    this.syncing = false;
                }
                this.baseline = ARGWO.displayNative.nativeSnapshot(project);
                if (result.changed) {
                    this.config = result.config;
                    this.persist();
                }
                return result;
            },


            openWorkspace() {
                if (!global.Project || !global.Format) {
                    this.notify('Open a Bedrock weapon project first.', 'bad');
                    return false;
                }
                if (!this.isArgProject(global.Project)) {
                    this.notify('This project is not marked as an ARG Weaponry project.', 'bad');
                    return false;
                }
                if (global.Format.id !== 'bedrock') {
                    this.notify('This project is not a Bedrock Entity model. ARG display editing is unavailable.', 'bad');
                    return false;
                }
                const entered = ARGWO.displayNative.enterWorkspace();
                if (!entered.ok) {
                    this.notify(entered.message, 'bad');
                    return false;
                }
                this.onDisplayModeEntered();
                const argContext = ARGWO.displayNative.argContextFor(ARGWO.displayNative.activeNativeSlot());
                if (argContext) this.selectedContext = argContext;
                this.notify('Blockbench native Display controls are the ARG transform editor.', 'good');
                this.changed();
                return true;
            },

            goToContext(argContext) {
                if (!ARGWO.displayConfig.CONTEXTS.includes(argContext)) return false;
                const project = global.Project;
                if (!this.isArgProject(project) || !ARGWO.displayNative.isBedrockProject(project)) {
                    this.notify('Open a Bedrock Entity weapon project first.', 'bad');
                    return false;
                }
                const entered = ARGWO.displayNative.enterWorkspace();
                if (!entered.ok) {
                    this.notify(entered.message, 'bad');
                    return false;
                }
                this.onDisplayModeEntered();
                const result = ARGWO.displayNative.selectNativeContext(argContext);
                if (!result.ok) {
                    this.notify(result.message, 'bad');
                    return false;
                }
                this.selectedContext = argContext;
                this.changed();
                return true;
            },

            alignNative() {
                const project = global.Project;
                if (!this.isArgProject(project) || !ARGWO.displayNative.isBedrockProject(project)) {
                    this.notify('Open a Bedrock Entity weapon project first.', 'bad');
                    return false;
                }
                if (!ARGWO.displayNative.inDisplayMode()) {
                    const entered = ARGWO.displayNative.enterWorkspace();
                    if (!entered.ok) {
                        this.notify(entered.message, 'bad');
                        return false;
                    }
                }
                this.onDisplayModeEntered();
                const report = this.prepareNative(project, false);
                ARGWO.displayNative.refreshViewport();
                const count = report ? report.written.length + report.created.length : 0;
                this.notify('Wrote ' + count + ' ARG context(s) into Blockbench Display settings.', 'good');
                this.changed();
                return true;
            },

            readNative() {
                const project = global.Project;
                if (!this.isArgProject(project) || !ARGWO.displayNative.isBedrockProject(project)) {
                    this.notify('Open a Bedrock Entity weapon project first.', 'bad');
                    return false;
                }
                const result = this.syncAll(true);
                this.notify(result.changedContexts.length
                    ? 'Adopted native Display values for ' + result.changedContexts.length + ' context(s).'
                    : 'No native Display values needed to be adopted.',
                    result.changedContexts.length ? 'good' : 'neutral');
                this.changed();
                return true;
            },

            refreshViewport() {
                if (!this.isArgProject(global.Project)) return;
                if (ARGWO.displayNative.refreshViewport()) {
                    this.notify('Native Display viewport refreshed.', 'neutral');
                } else {
                    this.notify('Open Blockbench Display mode to refresh the viewport.', 'bad');
                }
            },

            setSyncEnabled(value) {
                this.syncEnabled = Boolean(value);
                this.notify(this.syncEnabled
                    ? 'Native Display edits are synchronized into the ARG document.'
                    : 'Synchronization is off: native edits are not written to the ARG document.', 'neutral');
            },


            /* ---------- read-only panel data ---------- */

            contexts() {
                const nativeSlot = ARGWO.displayNative.activeNativeSlot();
                return ARGWO.displayConfig.CONTEXTS.map(id => {
                    const info = ARGWO.display.byId(id);
                    const entry = this.config.display_views && this.config.display_views[id];
                    return {
                        id,
                        label: info ? info.label : id,
                        note: info ? info.note : '',
                        active: ARGWO.displayNative.nativeSlotFor(id) === nativeSlot,
                        configured: ARGWO.displayNative.hasEntry(entry),
                        collapsed: this.isCollapsed(id)
                    };
                });
            },

            contextInfo() {
                return ARGWO.display.byId(this.selectedContext)
                    || { id: this.selectedContext, label: this.selectedContext, note: '' };
            },

            nativeStatus() {
                const nativeSlot = ARGWO.displayNative.activeNativeSlot();
                const argContext = ARGWO.displayNative.argContextFor(nativeSlot);
                return {
                    available: ARGWO.displayNative.workspaceAvailable(),
                    inDisplayMode: ARGWO.displayNative.inDisplayMode(),
                    nativeSlot: nativeSlot || '',
                    argContext: argContext || '',
                    nativeOnly: ARGWO.displayNative.isNativeOnly(nativeSlot),
                    rotationOrder: ARGWO.displayNativeSync.ROTATION_ORDER
                };
            },

            fieldSummary() {
                const entry = this.config.display_views && this.config.display_views[this.selectedContext];
                return ARGWO.displayConfig.FIELDS.map(field => {
                    const declared = Boolean(entry && Array.isArray(entry[field]));
                    const vector = declared ? entry[field] : ARGWO.displayConfig.DEFAULTS[field];
                    return {
                        field,
                        label: field.charAt(0).toUpperCase() + field.slice(1),
                        declared,
                        text: '[' + vector.join(', ') + ']'
                    };
                });
            },

            warnings() {
                if (!this.isArgProject(global.Project)) return [];
                const list = this.lastWarnings.slice();
                for (const warning of ARGWO.displayNative.inspect(global.Project, this.config)) {
                    if (!list.includes(warning)) list.push(warning);
                }
                if (!this.syncEnabled) {
                    list.push('Synchronization is disabled. Native Display edits will not update the ARG document.');
                }
                return list;
            },

            isCollapsed(argContext) {
                const entry = this.config.display_views && this.config.display_views[argContext];
                if (!entry || !Array.isArray(entry.scale)) return false;
                return ARGWO.displayTransform.isCollapsed(
                    ARGWO.displayTransform.composeForArg(ARGWO.displayConfig.transformForPreview(this.config, argContext)));
            },

            configuredContexts() {
                return ARGWO.displayConfig.configuredContexts(this.config);
            },

            collapsed() {
                return this.isCollapsed(this.selectedContext);
            },

            resource(key) {
                return this.config[key] || '';
            },

            setResource(key, value) {
                this.config = ARGWO.displayConfig.setResource(this.config, key, value);
                this.persist();
                this.changed();
            },


            /* ---------- import / export ---------- */

            importJsonText(text, sourceName) {
                const project = global.Project;
                if (!project || !global.Format || global.Format.id !== 'bedrock') {
                    this.notify('Open a Bedrock Entity weapon project first.', 'bad');
                    return { ok: false, config: this.config, warnings: [], error: 'No Bedrock project.' };
                }
                const result = ARGWO.displayConfig.importJson(text);
                if (!result.ok) {
                    this.notify(result.error, 'bad');
                    return result;
                }
                // Explicit import is an intentional ARG action: adopt the project only after the
                // document parsed successfully.
                if (ARGWO.argProject && !ARGWO.argProject.isArgProject(project)) ARGWO.argProject.mark(project);
                this.argProject = true;
                this.config = result.config;
                this.persist();
                this.lastWarnings = result.warnings.slice();
                if (ARGWO.displayNative.isBedrockProject(project)) {
                    // Import replaces the whole ARG document: every ARG context is projected, and
                    // contexts absent from the file are reset to native defaults.
                    this.prepareNative(project, true);
                    if (ARGWO.displayNative.inDisplayMode()) ARGWO.displayNative.refreshViewport();
                }
                this.notify('Imported ARG display JSON' + (sourceName ? ' from ' + sourceName : '') + '.',
                    result.warnings.length ? 'warn' : 'good');
                return result;
            },

            importFile() {
                if (!global.Project) {
                    this.notify('Open a Bedrock weapon project first.', 'bad');
                    return;
                }
                global.Blockbench.import({
                    resource_id: 'arg_weaponry_display',
                    extensions: ['json'],
                    type: 'ARG Weaponry display JSON',
                    readtype: 'text',
                    title: 'Import ARG display JSON'
                }, files => {
                    if (!files || !files.length) return;
                    const content = files[0].content;
                    this.importJsonText(typeof content === 'string' ? content : '', files[0].name);
                });
            },

            exportText() {
                return ARGWO.displayConfig.exportText(this.config);
            },

            exportFile() {
                if (!global.Project) {
                    this.notify('Open a Bedrock weapon project first.', 'bad');
                    return;
                }
                if (!this.isArgProject(global.Project)) {
                    this.notify('This project is not marked as an ARG Weaponry project.', 'bad');
                    return;
                }
                // Capture any final native value before writing the file.
                if (this.syncEnabled && ARGWO.displayNative.inDisplayMode()) this.syncAll(false);
                const text = this.exportText();
                global.Blockbench.showMessageBox({
                    title: 'Export ARG display JSON',
                    message: 'This exports only the ARG display document. The original geometry and animation files are not modified.\n\n'
                        + 'Choose Export, then select a location in the native save dialog. The dialog handles existing-file confirmation.',
                    buttons: ['Export', 'Cancel'],
                    cancelIndex: 1,
                    width: 520
                }, button => {
                    if (button !== 0) return;
                    const projectName = (global.Project.name || global.Project.geometry_name || 'weapon')
                        .replace(/\.[^.]+$/, '').replace(/[^a-zA-Z0-9_.-]+/g, '_') || 'weapon';
                    global.Blockbench.export({
                        resource_id: 'arg_weaponry_display',
                        type: 'ARG Weaponry display JSON',
                        extensions: ['json'],
                        name: projectName + '.display.json',
                        content: text
                    }, path => {
                        this.notify('Exported display JSON to ' + path, 'good');
                    });
                });
            },


            /* ---------- lifecycle ---------- */

            persist() {
                if (!global.Format || global.Format.id !== 'bedrock' || !this.isArgProject(global.Project)) return;
                // Editing an existing legacy ARG project adopts the persistent marker without changing
                // its identity heuristics or ordinary projects.
                if (ARGWO.argProject) ARGWO.argProject.mark(global.Project);
                ARGWO.displayConfig.writeProject(global.Project, this.config);
            },

            notify(message, tone) {
                this.lastMessage = message || '';
                this.lastTone = tone || 'neutral';
                if (this.lastTone === 'bad' && global.Blockbench && global.Blockbench.showQuickMessage) {
                    global.Blockbench.showQuickMessage(message, 3000);
                }
                this.changed();
            },

            changed() {
                this.revision++;
                if (runtime && runtime.refresh) runtime.refresh();
            },

            dispose() {
                this.releaseNativeWorkspace();
                for (const handle of this.handles) {
                    try { handle.delete(); } catch (ignored) { /* already removed */ }
                }
                this.handles = [];
                this.syncEnabled = false;
                // Keep the project data property registered so a disabled/reloaded plugin does not
                // make a later project save drop the authored ARG display document. It has no UI.
                this.lastWarnings = [];
            }
        };
    }

    ARGWO.createDisplayEditor = create;
})(typeof globalThis !== 'undefined' ? globalThis : this);

