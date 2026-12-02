/*
 * Compact ARG companion panel for Blockbench's native Display editor.
 * Presentation only. It intentionally contains no transform sliders or numeric transform inputs:
 * Blockbench's native Display panel is the single transform editor.
 */
(function (global) {
    'use strict';

    const ARGWO = global.ARGWO = global.ARGWO || {};

    function createPanelComponent(runtime) {
        return {
            data() {
                return { revision: runtime.revision };
            },
            computed: {
                editor() { return runtime.displayEditor; },
                config() { this.revision; return this.editor.config; },
                hasProject() { this.revision; return Boolean(global.Project); },
                supported() {
                    this.revision;
                    return Boolean(global.Project && global.Format && global.Format.id === 'bedrock');
                },
                contexts() { this.revision; return this.editor.contexts(); },
                selectedContext() { this.revision; return this.editor.selectedContext; },
                contextInfo() { this.revision; return this.editor.contextInfo(); },
                nativeStatus() { this.revision; return this.editor.nativeStatus(); },
                summaryRows() { this.revision; return this.editor.fieldSummary(); },
                configuredContexts() { this.revision; return this.editor.configuredContexts(); },
                warnings() { this.revision; return this.editor.warnings(); },
                collapsed() { this.revision; return this.editor.collapsed(); },
                syncEnabled() { this.revision; return this.editor.syncEnabled; },
                lastMessage() { this.revision; return this.editor.lastMessage; },
                lastTone() { this.revision; return this.editor.lastTone; },
                badge() {
                    if (!this.syncEnabled) return { text: 'OFF', on: false };
                    if (this.nativeStatus.inDisplayMode) return { text: 'NATIVE', on: true };
                    return { text: 'SYNC', on: true };
                }
            },
            methods: {
                resource(key) { this.revision; return this.editor.resource(key); },
                setResource(key, event) { this.editor.setResource(key, event.target.value); },
                toggleSync(event) { this.editor.setSyncEnabled(event.target.checked); },
                goToContext(id) { this.editor.goToContext(id); },
                alignNative() { this.editor.alignNative(); },
                readNative() { this.editor.readNative(); },
                refreshViewport() { this.editor.refreshViewport(); },
                importFile() { this.editor.importFile(); },
                exportFile() { this.editor.exportFile(); }
            },
            template: ARGWO.displayPanelTemplate
        };
    }

    function createPanel(runtime) {
        return new global.Panel(ARGWO.DISPLAY_PANEL_ID, {
            name: 'ARG Display',
            icon: 'tune',
            optional: true,
            growable: true,
            resizable: true,
            min_height: 320,
            default_position: { slot: 'right_bar', height: 620 },
            condition: () => Boolean(ARGWO.argProject && ARGWO.argProject.isArgProject(global.Project)),
            component: createPanelComponent(runtime)
        });
    }

    ARGWO.uiDisplayPanel = Object.freeze({ createPanel, createPanelComponent });
})(typeof globalThis !== 'undefined' ? globalThis : this);
