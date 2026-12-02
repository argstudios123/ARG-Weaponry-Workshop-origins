/* Plugin lifecycle and the small amount of shared runtime state. */
(function (global) {
    'use strict';

    const ARGWO = global.ARGWO = global.ARGWO || {};

    const runtime = {
        loaded: false,
        revision: 0,
        settings: [],
        settingsById: {},
        actions: [],
        menu: null,
        panel: null,
        displayEditor: null,
        displayPanel: null,
        adsWorkspace: null,
        adsPanel: null,
        displayToolbar: null,
        listeners: [],

        load() {
            if (this.loaded) this.unload();
            ARGWO.uiStyles.injectStyles();
            ARGWO.argProject.register();
            ARGWO.newProjectEntry.register(this);
            this.displayEditor = ARGWO.createDisplayEditor(this);
            this.displayEditor.init();
            this.adsWorkspace = ARGWO.createAdsWorkspace(this);
            this.adsWorkspace.register();
            this.displayToolbar = ARGWO.displayToolbar.create(this);
            this.displayToolbar.install();
            this.settings = ARGWO.settings.createSettings((id, value) => this.onSettingChanged(id, value));
            this.settingsById = {};
            for (const setting of this.settings) this.settingsById[setting.id] = setting;
            this.actions = ARGWO.uiMenu.createActions(this);
            this.menu = ARGWO.uiMenu.createMenu(this.actions);
            this.panel = ARGWO.uiPanel.createPanel(this);
            this.displayPanel = ARGWO.uiDisplayPanel.createPanel(this);
            this.adsPanel = ARGWO.uiAdsPanel.createPanel(this);
            this.bindEvents();
            this.loaded = true;
            this.revision = 0;
            this.refresh();
            if (this.setting('arg_weaponry_open_panel_on_start') === true && this.isArgProject()) {
                setTimeout(() => this.openPanel(), 250);
            }
            console.log('[ARGWO] ' + ARGWO.PLUGIN_TITLE + ' v' + ARGWO.VERSION + ' loaded');
        },

        unload() {
            if (this.displayToolbar) {
                try { this.displayToolbar.dispose(); } catch (ignored) { /* modes may be closing */ }
            }
            if (this.adsWorkspace) {
                try { this.adsWorkspace.dispose(); } catch (ignored) { /* workspace may be closing */ }
            }
            if (this.displayEditor) {
                try { this.displayEditor.dispose(); } catch (ignored) { /* editor may be closing */ }
            }
            ARGWO.newProjectEntry.unregister();
            for (const handle of this.listeners) {
                try { handle.delete(); } catch (ignored) { /* already removed */ }
            }
            this.listeners = [];
            if (this.menu) {
                try { this.menu.delete(); } catch (ignored) { /* already removed */ }
            }
            for (const action of this.actions) {
                try { action.delete(); } catch (ignored) { /* already removed */ }
            }
            if (this.panel) {
                try { this.panel.delete(); } catch (ignored) { /* already removed */ }
            }
            if (this.displayPanel) {
                try { this.displayPanel.delete(); } catch (ignored) { /* already removed */ }
            }
            if (this.adsPanel) {
                try { this.adsPanel.delete(); } catch (ignored) { /* already removed */ }
            }
            for (const setting of this.settings) {
                try { setting.delete(); } catch (ignored) { /* already removed */ }
            }
            this.menu = null;
            this.panel = null;
            this.displayEditor = null;
            this.displayPanel = null;
            this.adsWorkspace = null;
            this.adsPanel = null;
            this.displayToolbar = null;
            this.actions = [];
            this.settings = [];
            this.settingsById = {};
            ARGWO.uiStyles.removeStyles();
            this.loaded = false;
            console.log('[ARGWO] ' + ARGWO.PLUGIN_TITLE + ' unloaded');
        },

        bindEvents() {
            if (typeof global.Blockbench === 'undefined' || !global.Blockbench.on) return;
            const refresh = () => {
                if (this.setting('arg_weaponry_auto_refresh_panel') !== false) this.refresh();
            };
            const events = 'select_project new_project close_project select_format update_project_settings add_group add_cube add_mesh finish_edit undo redo';
            this.listeners.push(global.Blockbench.on(events, refresh));
            this.listeners.push(global.Blockbench.on('select_project new_project close_project', () => {
                if (this.displayEditor) this.displayEditor.projectChanged();
            }));
            // The toolbar tab must follow the active project even when the optional panel
            // auto-refresh setting is off, so it is refreshed independently of that setting.
            this.listeners.push(global.Blockbench.on('select_project new_project close_project select_format', () => {
                if (!this.displayToolbar) return;
                try { this.displayToolbar.refresh(); } catch (ignored) { /* modes may be changing */ }
            }));
        },

        setting(id) {
            const setting = this.settingsById[id];
            return setting ? setting.value : undefined;
        },

        settingValues() {
            return ARGWO.settings.values(this.settings);
        },

        setSetting(id, value) {
            const setting = this.settingsById[id];
            if (setting) setting.set(value);
            this.refresh();
        },

        onSettingChanged() {
            this.refresh();
        },

        snapshot() {
            const requireBase = this.setting('arg_weaponry_require_base_bone') !== false;
            return ARGWO.compatibility.currentAnalysis({ requireBase });
        },

        refresh() {
            this.revision++;
            if (this.displayToolbar) {
                try { this.displayToolbar.refresh(); } catch (ignored) { /* modes may be changing */ }
            }
            const apply = () => {
                for (const panel of [this.panel, this.displayPanel, this.adsPanel]) {
                    if (!panel) continue;
                    try {
                        // Panel.update refreshes the host panel, while the companion component needs its
                        // declared revision touched so its computed report is re-evaluated. Do not unfold a
                        // panel the player explicitly hid.
                        if (!panel.folded) panel.update(true);
                        if (panel.vue) {
                            panel.vue.revision = this.revision;
                            if (panel.vue.$forceUpdate) panel.vue.$forceUpdate();
                        }
                    } catch (ignored) { /* panel may be closing */ }
                }
            };
            apply();
            // Vue can be between mount and render during a project/format event; apply once more on
            // the next task so the panel cannot stay on the previous project's status.
            if (typeof setTimeout === 'function') setTimeout(apply, 0);
        },

        isArgProject(project) {
            return Boolean(ARGWO.argProject && ARGWO.argProject.isArgProject(project || global.Project));
        },

        openPanel() {
            if (!this.panel || !this.isArgProject()) return;
            if (this.panel.folded) this.panel.fold(false);
            this.panel.update(true);
            if (typeof global.setActivePanel === 'function') global.setActivePanel(this.panel.id);
            if (this.panel.moveToFront) this.panel.moveToFront();
            this.refresh();
        },

        hidePanel() {
            if (!this.panel) return;
            this.panel.fold(true);
        },

        openDisplayPanel() {
            if (!this.displayPanel || !this.isArgProject()) return;
            if (this.displayPanel.folded) this.displayPanel.fold(false);
            this.displayPanel.update(true);
            if (typeof global.setActivePanel === 'function') global.setActivePanel(this.displayPanel.id);
            if (this.displayPanel.moveToFront) this.displayPanel.moveToFront();
            this.refresh();
        },

        openAdsPanel() {
            if (!this.adsPanel || !this.isArgProject()) return;
            if (this.adsPanel.folded) this.adsPanel.fold(false);
            this.adsPanel.update(true);
            if (typeof global.setActivePanel === 'function') global.setActivePanel(this.adsPanel.id);
            if (this.adsPanel.moveToFront) this.adsPanel.moveToFront();
            this.refresh();
        },

        openAdsWorkspace() {
            if (!this.isArgProject()) {
                global.Blockbench.showMessageBox({
                    title: 'ARG ADS',
                    message: 'This is not an ARG Weaponry project. Open an ARG Animated Model or an existing ARG weapon project.',
                    buttons: ['OK'],
                    width: 460
                });
                return;
            }
            if (!global.Project || !global.Format || global.Format.id !== 'bedrock') {
                global.Blockbench.showMessageBox({
                    title: 'ARG ADS',
                    message: 'Open a Bedrock Entity weapon project before starting the ARG ADS workspace.',
                    buttons: ['OK'],
                    width: 460
                });
                return;
            }
            if (this.adsWorkspace) this.adsWorkspace.open();
            this.openAdsPanel();
        },

        newArgModel() {
            if (ARGWO.newProjectEntry) ARGWO.newProjectEntry.create(this);
        },

        convertProject() {
            if (ARGWO.projectConversion) ARGWO.projectConversion.convert(this);
        },

        importDisplayJson() {
            if (this.displayEditor) this.displayEditor.importFile();
        },

        exportDisplayJson() {
            if (this.displayEditor) this.displayEditor.exportFile();
        },

        showCompatibilityDialog() {
            if (!this.isArgProject()) return;
            const current = this.snapshot();
            const message = ARGWO.compatibility.reportText(current.snapshot, current.analysis);
            global.Blockbench.showMessageBox({
                title: 'ARG Weaponry — project compatibility',
                message,
                width: 620,
                buttons: ['OK']
            });
        },

        copyCompatibilityReport() {
            if (!this.isArgProject()) return;
            const current = this.snapshot();
            const text = ARGWO.compatibility.reportText(current.snapshot, current.analysis);
            const done = () => {
                if (global.Blockbench && global.Blockbench.showQuickMessage) {
                    global.Blockbench.showQuickMessage('Compatibility report copied', 1200);
                }
            };
            if (global.navigator && global.navigator.clipboard && global.navigator.clipboard.writeText) {
                global.navigator.clipboard.writeText(text).then(done).catch(() => fallbackCopy(text, done));
            } else {
                fallbackCopy(text, done);
            }
        }
    };

    function fallbackCopy(text, done) {
        const area = document.createElement('textarea');
        area.value = text;
        area.style.position = 'fixed';
        area.style.opacity = '0';
        document.body.append(area);
        area.select();
        try { document.execCommand('copy'); } catch (ignored) { /* clipboard unavailable */ }
        area.remove();
        done();
    }

    ARGWO.runtime = runtime;
})(typeof globalThis !== 'undefined' ? globalThis : this);
