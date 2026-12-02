/* Scoped panel styling. Every selector is prefixed with argwo- so no Blockbench UI is touched. */
(function (global) {
    'use strict';

    const ARGWO = global.ARGWO = global.ARGWO || {};
    const CSS = `
.argwo-panel { display:flex; flex-direction:column; gap:8px; padding:10px; height:100%; box-sizing:border-box;
  color:var(--color-text,#e8e8e8); font-size:12px; background:var(--color-panel,#1c1c1c); overflow:auto; }
.argwo-hero { display:flex; flex-direction:column; gap:2px; padding:8px 10px; border:1px solid rgba(255,255,255,.1);
  border-radius:5px; background:linear-gradient(135deg,rgba(222,148,64,.16),rgba(60,90,120,.12)); }
.argwo-title { font-size:14px; font-weight:700; letter-spacing:.01em; }
.argwo-subtitle { font-size:11px; opacity:.68; }
.argwo-status { padding:8px 10px; border-radius:5px; border:1px solid rgba(255,255,255,.12); line-height:1.35; }
.argwo-status.good { border-color:rgba(90,210,120,.55); background:rgba(56,142,78,.18); }
.argwo-status.warn { border-color:rgba(250,180,80,.55); background:rgba(173,115,35,.18); }
.argwo-status.bad { border-color:rgba(230,90,90,.55); background:rgba(160,50,50,.18); }
.argwo-status.neutral { border-color:rgba(255,255,255,.14); background:rgba(255,255,255,.04); }
.argwo-status-title { font-weight:700; margin-bottom:2px; }
.argwo-status-message { opacity:.82; }
.argwo-section { margin-top:4px; font-size:11px; font-weight:700; text-transform:uppercase; letter-spacing:.06em; opacity:.62; }
.argwo-grid { display:grid; grid-template-columns:minmax(95px,auto) 1fr; gap:2px 8px; padding:6px 0;
  border-top:1px solid rgba(255,255,255,.08); border-bottom:1px solid rgba(255,255,255,.08); }
.argwo-key { opacity:.62; }
.argwo-value { overflow-wrap:anywhere; }
.argwo-actions { display:flex; gap:6px; flex-wrap:wrap; }
.argwo-actions button { border:1px solid rgba(255,255,255,.16); background:rgba(255,255,255,.06);
  color:inherit; border-radius:4px; padding:4px 8px; cursor:pointer; font:inherit; }
.argwo-actions button:hover { background:rgba(255,255,255,.12); }
.argwo-notes { padding:7px 9px; border-left:2px solid rgba(222,148,64,.75); background:rgba(255,255,255,.035);
  line-height:1.45; opacity:.8; }
.argwo-chip { display:inline-block; margin:2px 4px 2px 0; padding:1px 6px; border-radius:10px;
  background:rgba(255,255,255,.08); border:1px solid rgba(255,255,255,.1); font-size:10px; }
.argwo-muted { opacity:.55; font-size:11px; line-height:1.4; }
.argwo-display-panel { display:flex; flex-direction:column; gap:8px; padding:10px; height:100%; box-sizing:border-box;
  color:var(--color-text,#e8e8e8); font-size:12px; background:var(--color-panel,#1c1c1c); overflow:auto; }
.argwo-display-header { display:flex; align-items:flex-start; justify-content:space-between; gap:8px; padding:8px 10px;
  border:1px solid rgba(255,255,255,.1); border-radius:5px;
  background:linear-gradient(135deg,rgba(222,148,64,.16),rgba(60,90,120,.12)); }
.argwo-badge { display:inline-block; padding:2px 7px; border-radius:10px; font-size:10px; font-weight:700;
  letter-spacing:.08em; border:1px solid rgba(255,255,255,.18); opacity:.7; }
.argwo-badge.on { color:#9df0b4; border-color:rgba(90,210,120,.65); background:rgba(56,142,78,.2); opacity:1; }
.argwo-display-toolbar { display:flex; gap:5px; flex-wrap:wrap; }
.argwo-display-toolbar button, .argwo-actions button, .argwo-mini { border:1px solid rgba(255,255,255,.16);
  background:rgba(255,255,255,.06); color:inherit; border-radius:4px; padding:4px 8px; cursor:pointer; font:inherit; }
.argwo-display-toolbar button:hover, .argwo-actions button:hover, .argwo-mini:hover { background:rgba(255,255,255,.12); }
.argwo-display-toolbar button.active { border-color:rgba(222,148,64,.8); background:rgba(222,148,64,.2); }
.argwo-display-panel select, .argwo-display-panel input { color:inherit; font:inherit; }
.argwo-select, .argwo-text { width:100%; box-sizing:border-box; border:1px solid rgba(255,255,255,.16);
  background:rgba(0,0,0,.22); border-radius:4px; padding:4px 6px; }
.argwo-resource-grid { display:grid; grid-template-columns:78px 1fr; gap:4px 6px; align-items:center; }
.argwo-resource-grid label { opacity:.7; }
.argwo-context-list { display:flex; flex-wrap:wrap; gap:4px; }
.argwo-context-chip { border:1px solid rgba(255,255,255,.16); background:rgba(255,255,255,.05);
  color:inherit; border-radius:12px; padding:2px 8px; font:inherit; font-size:10px; cursor:pointer; opacity:.72; }
.argwo-context-chip:hover { background:rgba(255,255,255,.12); opacity:1; }
.argwo-context-chip.configured { border-color:rgba(222,148,64,.6); opacity:.95; }
.argwo-context-chip.active { border-color:rgba(90,210,120,.8); background:rgba(56,142,78,.22); color:#c8f5d5; opacity:1; }
.argwo-context-chip.hid { text-decoration:line-through; }
.argwo-readonly { display:flex; flex-direction:column; gap:3px; padding:6px 8px; border-radius:5px;
  border:1px solid rgba(255,255,255,.09); background:rgba(255,255,255,.025); }
.argwo-readonly-row { display:grid; grid-template-columns:80px 1fr auto; gap:6px; align-items:center; }
.argwo-ads-panel .argwo-ads-progress { display:grid; grid-template-columns:1fr 86px 16px; gap:6px; align-items:center; }
.argwo-ads-panel .argwo-ads-playback { grid-template-columns:auto auto 1fr; }
.argwo-ads-panel .argwo-ads-playback button { border:1px solid rgba(255,255,255,.16); background:rgba(255,255,255,.06);
  color:inherit; border-radius:4px; padding:3px 8px; cursor:pointer; font:inherit; }
.argwo-ads-panel .argwo-ads-playback button:hover { background:rgba(255,255,255,.12); }
.argwo-ads-panel input[type="range"] { width:100%; accent-color:#de9440; }
.argwo-ads-panel .argwo-number { width:100%; box-sizing:border-box; border:1px solid rgba(255,255,255,.16);
  background:rgba(0,0,0,.22); border-radius:4px; padding:3px 5px; color:inherit; font:inherit; }
.argwo-ads-panel select { width:100%; box-sizing:border-box; border:1px solid rgba(255,255,255,.16);
  background:rgba(0,0,0,.22); border-radius:4px; padding:4px 6px; color:inherit; font:inherit; }
.argwo-ads-bone { border:1px solid rgba(255,255,255,.09); border-radius:5px; padding:6px 8px;
  background:rgba(255,255,255,.025); display:flex; flex-direction:column; gap:3px; }
.argwo-ads-bone-title { display:flex; align-items:center; gap:6px; font-weight:700; }
.argwo-ads-readout { display:grid; grid-template-columns:92px 1fr; gap:2px 8px; }
.argwo-ads-readout > span:nth-child(odd) { opacity:.62; }
.argwo-ads-readout > span:nth-child(even) { overflow-wrap:anywhere; font-family:var(--font-monospace,monospace); }
.argwo-ads-warning { padding:7px 9px; border-left:2px solid rgba(230,90,90,.75); background:rgba(160,50,50,.12);
  line-height:1.45; border-radius:3px; }
.argwo-ads-quat { font-size:10px; opacity:.8; overflow-wrap:anywhere; }
`;
    let node = null;

    function injectStyles() {
        if (node && node.isConnected) return;
        node = document.createElement('style');
        node.id = ARGWO.STYLE_ID;
        node.textContent = CSS;
        document.head.append(node);
    }

    function removeStyles() {
        if (node) node.remove();
        node = null;
        document.getElementById(ARGWO.STYLE_ID)?.remove();
    }

    ARGWO.uiStyles = Object.freeze({ injectStyles, removeStyles, CSS });
})(typeof globalThis !== 'undefined' ? globalThis : this);
