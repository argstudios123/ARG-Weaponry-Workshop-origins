/*
 * Plugin runtime: settings, event wiring, panel lifecycle and the public operation API.
 *
 * The runtime owns every side effect. The panel is presentation only and calls these functions;
 * the pure modules never see Blockbench state; the bench modules never build UI.
 */
(function (global) {
    'use strict';

    const OAT = global.OAT = global.OAT || {};
    const C = OAT.constants;
    const M = OAT.math3;

    const FORWARD_AXES = Object.freeze({
        neg_z: { label: '-Z (Minecraft camera forward)', value: [0, 0, -1] },
        pos_z: { label: '+Z', value: [0, 0, 1] },
        neg_x: { label: '-X', value: [-1, 0, 0] },
        pos_x: { label: '+X', value: [1, 0, 0] },
        neg_y: { label: '-Y', value: [0, -1, 0] },
        pos_y: { label: '+Y', value: [0, 1, 0] }
    });

    const state = {
        loaded: false,
        revision: 0,
        analysis: null,
        message: null,
        previewEnabled: false,
        lastAlignment: null,
        projectKey: null,
        listeners: [],
        panel: null,
        actions: [],
        settings: [],
        timer: null
    };

    function setting(id) {
        return global.settings ? global.settings[id] : null;
    }

    function tolerance() {
        const entry = setting('optic_alignment_tolerance');
        const value = entry ? Number(entry.value) : C.DEFAULT_TOLERANCE;
        return Number.isFinite(value) && value > 0 ? value : C.DEFAULT_TOLERANCE;
    }

    function forwardAxisKey() {
        const entry = setting('optic_alignment_forward_axis');
        const key = entry ? String(entry.value) : 'neg_z';
        return FORWARD_AXES[key] ? key : 'neg_z';
    }

    function forwardAxis() {
        return FORWARD_AXES[forwardAxisKey()].value.slice();
    }

    function analysisOptions() {
        return { tolerance: tolerance(), forwardAxis: forwardAxis() };
    }

    function setMessage(tone, text) {
        state.message = text ? { tone, text } : null;
    }

    function currentProjectKey() {
        return global.Project ? (global.Project.uuid || global.Project.name || null) : null;
    }

    function projectIsOpen() {
        return Boolean(global.Project && global.Outliner);
    }

    function refreshPreview() {
        try {
            OAT.preview.update(state.analysis, state.previewEnabled);
        } catch (error) {
            // A preview failure must never break editing.
            console.warn('[Optic Alignment Tool] preview update failed', error);
        }
    }

    function updatePanel() {
        const panel = state.panel;
        if (!panel) return;
        const apply = () => {
            try {
                if (panel.vue) {
                    panel.vue.revision = state.revision;
                    if (panel.vue.$forceUpdate) panel.vue.$forceUpdate();
                }
            } catch (ignored) { /* panel may be closing */ }
        };
        apply();
        if (typeof setTimeout === 'function') setTimeout(apply, 0);
    }

    /** Recomputes the analysis (and the preview) from the live model. */
    function refresh() {
        if (!state.loaded) return state.analysis;
        const key = currentProjectKey();
        if (state.projectKey !== key) {
            state.projectKey = key;
            state.lastAlignment = null;
            state.analysis = null;
        }
        try {
            state.analysis = OAT.align.analyze(analysisOptions());
        } catch (error) {
            state.analysis = null;
            setMessage('bad', 'Analysis failed: ' + (error && error.message || error));
            console.error('[Optic Alignment Tool] analysis failed', error);
        }
        refreshPreview();
        state.revision++;
        updatePanel();
        return state.analysis;
    }

    function scheduleRefresh() {
        if (!state.loaded) return;
        if (typeof setTimeout !== 'function') {
            refresh();
            return;
        }
        if (state.timer) clearTimeout(state.timer);
        state.timer = setTimeout(() => {
            state.timer = null;
            refresh();
        }, 120);
    }

    function analyzeNow() {
        const report = refresh();
        if (report) setMessage(report.tone, report.message);
        updatePanel();
        return report;
    }

    function alignNow() {
        let result;
        try {
            result = OAT.align.performAlignment(analysisOptions());
        } catch (error) {
            result = { ok: false, message: 'Alignment failed: ' + (error && error.message || error) };
            console.error('[Optic Alignment Tool] alignment failed', error);
        }
        if (result.ok && result.applied > 0 && result.captures) {
            state.lastAlignment = {
                projectUuid: result.projectUuid,
                captures: result.captures,
                roles: result.roles,
                applied: result.applied,
                time: Date.now()
            };
        }
        state.analysis = result.report || state.analysis;
        setMessage(result.ok ? (result.applied ? 'good' : 'neutral') : 'bad', result.message);
        refreshPreview();
        state.revision++;
        updatePanel();
        if (global.Blockbench && global.Blockbench.showQuickMessage) {
            global.Blockbench.showQuickMessage(result.message, result.ok && result.applied ? 2400 : 4200);
        }
        return result;
    }

    function revertNow() {
        if (!state.lastAlignment) {
            const message = 'There is no recorded alignment to revert.';
            setMessage('neutral', message);
            updatePanel();
            return { ok: false, message };
        }
        let result;
        try {
            result = OAT.align.revertAlignment(state.lastAlignment);
        } catch (error) {
            result = { ok: false, message: 'Revert failed: ' + (error && error.message || error) };
        }
        if (result.ok) state.lastAlignment = null;
        setMessage(result.ok ? 'good' : 'bad', result.message);
        refresh();
        if (global.Blockbench && global.Blockbench.showQuickMessage) {
            global.Blockbench.showQuickMessage(result.message, 3200);
        }
        return result;
    }

    function setPreview(enabled) {
        state.previewEnabled = Boolean(enabled);
        refreshPreview();
        state.revision++;
        updatePanel();
        return state.previewEnabled;
    }

    function togglePreview() {
        return setPreview(!state.previewEnabled);
    }

    function openPanel() {
        const panel = state.panel;
        if (!panel) return;
        try {
            if (panel.folded) panel.fold(false);
            if (typeof panel.selectTab === 'function') panel.selectTab();
            if (typeof panel.moveToFront === 'function') panel.moveToFront();
            if (typeof panel.update === 'function') panel.update(true);
        } catch (ignored) { /* panel may not be mounted yet */ }
        refresh();
    }

    function statusText(role) {
        if (!role) return 'Not found';
        if (role.status === 'found') return 'Found';
        if (role.status === 'ambiguous') return 'Ambiguous';
        return 'Not found';
    }

    /** Everything the panel needs, already computed from real measurements. */
    function getView() {
        const analysis = state.analysis;
        const view = {
            revision: state.revision,
            hasProject: projectIsOpen(),
            previewEnabled: state.previewEnabled,
            canAlign: false,
            tone: 'neutral',
            headline: 'Open a Bedrock project to inspect an optic.',
            message: state.message,
            blocking: [],
            warnings: [],
            components: [],
            rows: [],
            axisText: '',
            anchorText: '',
            toleranceText: M.formatNumber(tolerance(), 6),
            forwardAxisText: FORWARD_AXES[forwardAxisKey()].label,
            selectionUsed: false,
            hasLastAlignment: Boolean(state.lastAlignment),
            lastAlignmentText: state.lastAlignment
                ? state.lastAlignment.applied + ' element(s) aligned'
                : '',
            projectName: global.Project ? global.Project.name : ''
        };
        if (!analysis) return view;

        view.canAlign = analysis.canAlign;
        view.tone = analysis.tone;
        view.headline = analysis.message;
        view.blocking = analysis.blocking || [];
        view.warnings = analysis.warnings || [];
        view.selectionUsed = Boolean(analysis.selectionUsed);
        view.axisText = analysis.axis
            ? M.describe(analysis.axis.origin) + '  dir ' + M.describe(analysis.axis.direction)
            : 'not available';
        view.anchorText = analysis.anchor
            ? analysis.anchor.name + ' (' + analysis.anchor.kind + ')'
            : 'not found';

        const roles = analysis.roles || {};
        for (const entry of [['camera', 'Scope Camera'], ['overlay', 'Scope Overlay'],
            ['aperture', 'Aperture'], ['ring', 'Aperture Ring'], ['reticle', 'Reticle']]) {
            const role = roles[entry[0]];
            view.rows.push({
                key: entry[0],
                label: entry[1],
                status: statusText(role),
                ok: Boolean(role && role.status === 'found'),
                name: role && role.name ? role.name : '',
                detail: role && role.reason ? role.reason : ''
            });
        }

        view.components = (analysis.components || []).map(component => ({
            role: component.role,
            label: component.label,
            status: statusText({ status: component.status }),
            name: component.name || '',
            center: component.center ? M.describe(component.center) : '—',
            distance: Number.isFinite(component.distance) ? M.formatNumber(component.distance, 6) : '—',
            aligned: Boolean(component.aligned),
            note: component.note || '',
            sharedWith: component.sharedWith || null,
            vertexCount: component.vertexCount || 0
        }));
        return view;
    }

    // ---- lifecycle -------------------------------------------------------------------

    function registerSettings() {
        const Setting = global.Setting;
        if (!Setting) return;
        const definitions = [
            ['optic_alignment_tolerance', {
                name: 'Optic Alignment: snap tolerance',
                description: 'A component counts as aligned when its measured centre is within this distance of the optical axis (model units).',
                type: 'number',
                value: C.DEFAULT_TOLERANCE,
                min: 0.000001,
                max: 1,
                step: 0.0001,
                category: 'tools',
                onChange() { scheduleRefresh(); }
            }],
            ['optic_alignment_forward_axis', {
                name: 'Optic Alignment: camera forward axis',
                description: 'Local axis of the camera object that points through the scope. Minecraft cameras look along -Z.',
                type: 'select',
                value: 'neg_z',
                category: 'tools',
                options: {
                    neg_z: '-Z (Minecraft camera forward)',
                    pos_z: '+Z',
                    neg_x: '-X',
                    pos_x: '+X',
                    neg_y: '-Y',
                    pos_y: '+Y'
                },
                onChange() { scheduleRefresh(); }
            }],
            ['optic_alignment_preview_on_analysis', {
                name: 'Optic Alignment: show viewport preview',
                description: 'Draw the optical axis and the measured component centres in the viewport.',
                type: 'toggle',
                value: false,
                category: 'tools',
                onChange(value) { setPreview(Boolean(value)); }
            }]
        ];
        for (const [id, options] of definitions) {
            if (setting(id)) continue;
            try {
                state.settings.push(new Setting(id, options));
            } catch (error) {
                console.warn('[Optic Alignment Tool] could not register setting ' + id, error);
            }
        }
    }

    function subscribe() {
        const Blockbench = global.Blockbench;
        if (!Blockbench || typeof Blockbench.on !== 'function') return;
        const events = ['select_project', 'unselect_project', 'finished_edit', 'undo', 'redo',
            'update_selection', 'update_project_settings', 'select_mode'];
        for (const name of events) {
            const listener = Blockbench.on(name, () => scheduleRefresh());
            if (listener && typeof listener.delete === 'function') state.listeners.push(listener);
        }
    }

    function load() {
        if (state.loaded) return;
        state.loaded = true;
        registerSettings();
        const previewSetting = setting('optic_alignment_preview_on_analysis');
        state.previewEnabled = Boolean(previewSetting ? previewSetting.value : false);
        if (OAT.uiPanel && typeof OAT.uiPanel.createPanel === 'function') {
            try {
                state.panel = OAT.uiPanel.createPanel();
            } catch (error) {
                console.error('[Optic Alignment Tool] panel creation failed', error);
                state.panel = null;
            }
        }
        if (OAT.uiMenu && typeof OAT.uiMenu.register === 'function') {
            try {
                state.actions = OAT.uiMenu.register() || [];
            } catch (error) {
                console.error('[Optic Alignment Tool] menu registration failed', error);
                state.actions = [];
            }
        }
        subscribe();
        refresh();
    }

    function unload() {
        state.loaded = false;
        if (state.timer && typeof clearTimeout === 'function') clearTimeout(state.timer);
        state.timer = null;
        for (const listener of state.listeners) {
            try { listener.delete(); } catch (ignored) { /* already removed */ }
        }
        state.listeners = [];
        try { OAT.preview.clear(); } catch (ignored) { /* nothing to clear */ }
        for (const action of state.actions) {
            try { action.delete(); } catch (ignored) { /* already removed */ }
        }
        state.actions = [];
        try {
            if (state.panel) state.panel.delete();
        } catch (ignored) { /* panel already gone */ }
        state.panel = null;
        for (const entry of state.settings) {
            try { if (entry && typeof entry.delete === 'function') entry.delete(); } catch (ignored) { /* already removed */ }
        }
        state.settings = [];
        state.analysis = null;
        state.message = null;
        state.lastAlignment = null;
        state.projectKey = null;
        state.previewEnabled = false;
    }

    OAT.runtime = Object.freeze({
        load,
        unload,
        refresh,
        scheduleRefresh,
        analyzeNow,
        alignNow,
        revertNow,
        setPreview,
        togglePreview,
        openPanel,
        getView,
        analysisOptions,
        forwardAxisKey,
        FORWARD_AXES,
        tolerance,
        state
    });
})(typeof globalThis !== 'undefined' ? globalThis : this);
