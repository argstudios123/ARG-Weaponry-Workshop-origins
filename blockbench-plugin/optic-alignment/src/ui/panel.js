/*
 * The Optic Alignment Tool panel. Presentation only: every number shown comes from
 * OAT.runtime.getView(), which is computed from real measurements by the bench modules.
 */
(function (global) {
    'use strict';

    const OAT = global.OAT = global.OAT || {};
    const C = OAT.constants;

    function createComponent() {
        return {
            data() {
                return { revision: 0 };
            },
            computed: {
                view() {
                    this.revision;
                    return OAT.runtime.getView();
                },
                statusClass() {
                    return 'oat-status ' + (this.view.tone || 'neutral');
                },
                hasNotes() {
                    return this.view.warnings.length > 0
                        || this.view.components.some(component => component.note);
                }
            },
            methods: {
                analyze() {
                    OAT.runtime.analyzeNow();
                    this.revision = OAT.runtime.state.revision;
                },
                align() {
                    OAT.runtime.alignNow();
                    this.revision = OAT.runtime.state.revision;
                },
                revert() {
                    OAT.runtime.revertNow();
                    this.revision = OAT.runtime.state.revision;
                },
                togglePreview() {
                    OAT.runtime.togglePreview();
                    this.revision = OAT.runtime.state.revision;
                },
                refresh() {
                    OAT.runtime.refresh();
                    this.revision = OAT.runtime.state.revision;
                }
            },
            template: `
<div class="oat-panel">
  <div>
    <div class="oat-title">Optic Alignment Tool</div>
    <div class="oat-subtle">{{ view.projectName || 'No project open' }}</div>
  </div>

  <div :class="statusClass">
    <b>{{ view.headline }}</b>
    <div v-if="view.hasProject" class="oat-note">
      Camera axis: {{ view.forwardAxisText }} &middot; tolerance {{ view.toleranceText }}
      <span v-if="view.selectionUsed"> &middot; root limited to the current selection</span>
    </div>
  </div>

  <div class="oat-actions">
    <button @click="analyze" title="Inspect the current model and report alignment">Analyze Optic</button>
    <button @click="align" :disabled="!view.canAlign" title="Align the optical components to the camera axis">Auto Align</button>
    <button @click="togglePreview" :disabled="!view.hasProject" title="Draw the optical axis and component centres in the viewport">
      {{ view.previewEnabled ? 'Hide Preview' : 'Preview' }}
    </button>
    <button @click="revert" :disabled="!view.hasLastAlignment" title="Restore the values recorded before the last alignment">Reset / Revert</button>
  </div>

  <div class="oat-section">Components</div>
  <table class="oat-table">
    <tr v-for="row in view.rows" :key="row.key">
      <td>{{ row.label }}</td>
      <td><span class="oat-badge" :class="row.ok ? 'good' : 'bad'">{{ row.status }}</span></td>
      <td class="oat-note">{{ row.name }}</td>
    </tr>
  </table>

  <div class="oat-section">Alignment errors</div>
  <table class="oat-table" v-if="view.components.length">
    <tr>
      <th>Component</th>
      <th>Centre</th>
      <th>Distance</th>
      <th>State</th>
    </tr>
    <tr v-for="component in view.components" :key="component.role">
      <td>{{ component.label }}<div class="oat-note">{{ component.name }}</div></td>
      <td class="oat-mono">{{ component.center }}</td>
      <td class="oat-mono">{{ component.distance }}</td>
      <td><span class="oat-badge" :class="component.aligned ? 'good' : 'warn'">{{ component.aligned ? 'Aligned' : 'Off axis' }}</span></td>
    </tr>
  </table>
  <div v-else class="oat-note">No component geometry was measured.</div>

  <div class="oat-section">Optical axis</div>
  <div class="oat-mono">{{ view.axisText }}</div>
  <div class="oat-note">Anchor: {{ view.anchorText }}</div>

  <div v-if="view.blocking.length" class="oat-blocking">
    <div v-for="text in view.blocking" :key="text">{{ text }}</div>
  </div>

  <div v-if="hasNotes" class="oat-notes">
    <div v-for="text in view.warnings" :key="text">{{ text }}</div>
    <div v-for="component in view.components" :key="component.role + '-note'">
      <span v-if="component.note">{{ component.label }}: {{ component.note }}</span>
    </div>
  </div>

  <div class="oat-actions">
    <button @click="refresh">Refresh</button>
  </div>
  <div class="oat-note">
    Auto Align writes one undoable edit: Ctrl+Z reverts it. Reset / Revert restores the recorded
    pre-alignment values as a new edit. Geometry, UVs, cube sizes, mesh topology, materials and the
    camera are never modified; only positions/pivots are translated.
  </div>
</div>`
        };
    }

    function createPanel() {
        OAT.uiStyles.install();
        const Panel = global.Panel;
        if (!Panel) throw new Error('Blockbench Panel API is unavailable.');
        return new Panel(C.PANEL_ID, {
            name: C.PLUGIN_TITLE,
            icon: 'center_focus',
            optional: true,
            growable: true,
            resizable: true,
            min_height: 260,
            default_position: {
                slot: 'right_bar',
                height: 540
            },
            component: createComponent()
        });
    }

    OAT.uiPanel = Object.freeze({ createPanel, createComponent });
})(typeof globalThis !== 'undefined' ? globalThis : this);
