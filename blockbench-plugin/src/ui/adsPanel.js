/* ARG ADS workspace panel. Presentation only; all preview state lives in ads/workspace.js. */
(function (global) {
    'use strict';

    const ARGWO = global.ARGWO = global.ARGWO || {};

    function createPanelComponent(runtime) {
        return {
            data() {
                return { revision: runtime.revision };
            },
            computed: {
                editor() { return runtime.adsWorkspace; },
                state() { this.revision; return this.editor.inspect(); },
                report() { return this.state.report; },
                hasProject() { this.revision; return Boolean(global.Project); },
                supported() {
                    this.revision;
                    return Boolean(global.Project && global.Format && global.Format.id === 'bedrock');
                },
                progressPercent() {
                    return Math.round(this.state.progress * 1000) / 10;
                },
                retentionLabel() {
                    if (this.state.retentionSource === 'locked') return 'Locked reload retention';
                    if (this.state.retentionSource === 'clip') return 'Selected clip only';
                    return 'Auto · clip with ADS fallback';
                },
                timeText() {
                    const time = Number(this.state.time) || 0;
                    const length = Number(this.state.animationLength) || 0;
                    return time.toFixed(2) + ' / ' + length.toFixed(2) + ' s';
                }
            },
            methods: {
                vec(value) {
                    if (!Array.isArray(value) || value.length < 3) return '—';
                    return '[' + value.slice(0, 3).map(number =>
                        (Math.round(Number(number) * 1000) / 1000).toString()).join(', ') + ']';
                },
                sampleText(sample) {
                    if (!sample) return '—';
                    const parts = [];
                    if (sample.rotation) parts.push('R ' + this.vec(sample.rotation));
                    if (sample.position) parts.push('P ' + this.vec(sample.position));
                    if (sample.scale) parts.push('S ' + this.vec(sample.scale));
                    return parts.length ? parts.join(' · ') : '—';
                },
                quat(value) {
                    if (!Array.isArray(value) || value.length < 4) return '—';
                    return '[' + value.map(number => (Math.round(Number(number) * 10000) / 10000).toString()).join(', ') + ']';
                },
                anchorLine(anchor) {
                    if (!anchor || !anchor.exists) return 'missing';
                    return (anchor.loaded ? 'loaded' : 'not loaded')
                        + ' · pivot ' + this.vec(anchor.pivot)
                        + ' · rot ' + this.vec(anchor.rotationDegrees);
                },
                onProgressRange(event) { this.editor.setProgress(Number(event.target.value) / 100); },
                onProgressNumber(event) { this.editor.setProgress(Number(event.target.value) / 100); },
                onTimeRange(event) { this.editor.setTime(Number(event.target.value)); },
                onTimeNumber(event) { this.editor.setTime(Number(event.target.value)); },
                onAnimation(event) { this.editor.setAnimation(event.target.value); },
                togglePlayback() { this.editor.togglePlayback(); },
                restartPlayback() { this.editor.restartPlayback(); },
                onRetention(event) { this.editor.setRetentionSource(event.target.value); },
                onCameraEnabled(event) { this.editor.setCameraEnabled(event.target.checked); },
                onCameraMode(event) { this.editor.setCameraRetentionMode(event.target.value); },
                onCameraModifier(event) { this.editor.setCameraModifier(Number(event.target.value)); },
                hipFire() { this.editor.setHipFire(); },
                ads() { this.editor.setAds(); },
                resetPreview() { this.editor.resetPreview(); },
                defaultPose() { this.editor.returnToDefaultPose(); },
                refreshPreview() { this.editor.refreshPreview(); },
                lockReload() { this.editor.lockReloadRetention(); },
                clearLock() { this.editor.clearLockedRetention(); },
                closeWorkspace() { this.editor.close(); }
            },
            template: ARGWO.adsPanelTemplate
        };
    }

    function createPanel(runtime) {
        return new global.Panel(ARGWO.ADS_PANEL_ID, {
            name: 'ARG ADS',
            icon: ARGWO.ADS_ICON,
            optional: true,
            growable: true,
            resizable: true,
            min_height: 340,
            default_position: { slot: 'right_bar', height: 680 },
            condition: () => Boolean(ARGWO.argProject && ARGWO.argProject.isArgProject(global.Project)
                && global.Modes && global.Modes[ARGWO.ADS_MODE_ID]),
            component: createPanelComponent(runtime)
        });
    }

    ARGWO.uiAdsPanel = Object.freeze({ createPanel, createPanelComponent });
})(typeof globalThis !== 'undefined' ? globalThis : this);
