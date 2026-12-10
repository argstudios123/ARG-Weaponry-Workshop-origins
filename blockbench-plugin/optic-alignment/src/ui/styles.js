/*
 * Panel styling. Registered through Blockbench.addCSS so it is removed with the plugin.
 */
(function (global) {
    'use strict';

    const OAT = global.OAT = global.OAT || {};

    const CSS = `
.oat-panel {
    display: flex;
    flex-direction: column;
    gap: 8px;
    padding: 8px;
    font-size: 12px;
    height: 100%;
    overflow-y: auto;
    box-sizing: border-box;
}
.oat-panel .oat-title { font-weight: 600; font-size: 13px; }
.oat-panel .oat-subtle { opacity: 0.7; }
.oat-panel .oat-status {
    border-radius: 4px;
    padding: 6px 8px;
    background: var(--color-back);
    border-left: 3px solid var(--color-accent);
    line-height: 1.35;
}
.oat-panel .oat-status.good { border-left-color: #3fbf63; }
.oat-panel .oat-status.warn { border-left-color: #d9a13b; }
.oat-panel .oat-status.bad { border-left-color: #d9534f; }
.oat-panel .oat-status.neutral { border-left-color: #7a7a7a; }
.oat-panel .oat-status .oat-message { opacity: 0.8; margin-top: 2px; }
.oat-panel .oat-actions { display: flex; flex-wrap: wrap; gap: 4px; }
.oat-panel .oat-actions button { flex: 1 1 auto; min-width: 92px; }
.oat-panel .oat-section {
    font-weight: 600;
    text-transform: uppercase;
    font-size: 10px;
    letter-spacing: 0.06em;
    opacity: 0.75;
    margin-top: 4px;
}
.oat-panel table.oat-table { width: 100%; border-collapse: collapse; }
.oat-panel table.oat-table th {
    text-align: left;
    font-weight: 600;
    font-size: 10px;
    opacity: 0.7;
    padding: 2px 3px;
    border-bottom: 1px solid var(--color-border, #444);
}
.oat-panel table.oat-table td { padding: 2px 3px; vertical-align: top; }
.oat-panel .oat-mono {
    font-family: var(--font-monospace, monospace);
    font-size: 11px;
    word-break: break-word;
}
.oat-panel .oat-badge {
    display: inline-block;
    padding: 0 5px;
    border-radius: 8px;
    font-size: 10px;
    line-height: 16px;
    background: rgba(255, 255, 255, 0.08);
}
.oat-panel .oat-badge.good { background: rgba(63, 191, 99, 0.25); color: #7ee29a; }
.oat-panel .oat-badge.warn { background: rgba(217, 161, 59, 0.25); color: #f0c274; }
.oat-panel .oat-badge.bad { background: rgba(217, 83, 79, 0.25); color: #ff9b98; }
.oat-panel .oat-note { font-size: 11px; opacity: 0.75; line-height: 1.35; }
.oat-panel .oat-notes { font-size: 11px; opacity: 0.8; display: flex; flex-direction: column; gap: 2px; }
.oat-panel .oat-blocking {
    border-radius: 4px;
    padding: 6px 8px;
    background: rgba(217, 83, 79, 0.12);
    border: 1px solid rgba(217, 83, 79, 0.35);
    line-height: 1.35;
}
.oat-panel .oat-ok { color: #7ee29a; }
.oat-panel .oat-bad { color: #ff9b98; }
`;

    let style = null;

    function install() {
        if (style) return style;
        const Blockbench = global.Blockbench;
        if (!Blockbench || typeof Blockbench.addCSS !== 'function') return null;
        try {
            style = Blockbench.addCSS(CSS);
        } catch (error) {
            console.warn('[Optic Alignment Tool] could not register styles', error);
            style = null;
        }
        return style;
    }

    function remove() {
        if (!style) return;
        try {
            if (typeof style.delete === 'function') style.delete();
        } catch (ignored) { /* already removed */ }
        style = null;
    }

    OAT.uiStyles = Object.freeze({ install, remove, CSS });
})(typeof globalThis !== 'undefined' ? globalThis : this);
