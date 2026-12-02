/* The main native Blockbench panel. Presentation only; every decision belongs to core modules. */
(function (global) {
    'use strict';

    const ARGWO = global.ARGWO = global.ARGWO || {};

    function createPanelComponent(runtime) {
        return {
            data() {
                return { revision: runtime.revision };
            },
            computed: {
                report() {
                    this.revision;
                    return runtime.snapshot();
                },
                compatibility() {
                    return this.report.analysis;
                },
                snapshot() {
                    return this.report.snapshot;
                },
                settings() {
                    this.revision;
                    return runtime.settingValues();
                },
                showDetails() {
                    return this.settings.arg_weaponry_show_research_details !== false;
                },
                statusClass() {
                    return 'argwo-status ' + this.compatibility.tone;
                },
                contextChips() {
                    return ARGWO.display.EDITABLE_CONTEXT_IDS;
                },
                meshyStatus() {
                    this.revision;
                    return ARGWO.meshy ? ARGWO.meshy.status(global.Project) : null;
                },
                meshyLabel() {
                    return ARGWO.meshy ? ARGWO.meshy.label(global.Project) : 'Unavailable';
                },
                meshyMeshWarning() {
                    const status = this.meshyStatus;
                    if (!status || status.active || !status.polygonMeshCount) return '';
                    return status.polygonMeshCount + ' polygon mesh' + (status.polygonMeshCount === 1 ? '' : 'es')
                        + ' in this project depend on Meshy. ARG preserves the original mesh data and never deletes, '
                        + 'flattens or replaces it, but polygon mesh display, authoring and Bedrock poly_mesh export '
                        + 'require the meshy plugin.';
                }
            },
            methods: {
                refresh() {
                    runtime.refresh();
                },
                copyReport() {
                    runtime.copyCompatibilityReport();
                },
                checkCompatibility() {
                    runtime.showCompatibilityDialog();
                },
                openDisplay() {
                    ARGWO.uiDialogs.showDisplayReference();
                },
                openAdsWorkspace() {
                    runtime.openAdsWorkspace();
                },
                newArgModel() {
                    runtime.newArgModel();
                },
                openAds() {
                    ARGWO.uiDialogs.showAdsReference();
                },
                openAnimation() {
                    ARGWO.uiDialogs.showAnimationReference();
                },
                openExportPlan() {
                    ARGWO.uiDialogs.showExportPlan();
                },
                toggleRequireBase(event) {
                    runtime.setSetting('arg_weaponry_require_base_bone', event.target.checked);
                },
                toggleDetails(event) {
                    runtime.setSetting('arg_weaponry_show_research_details', event.target.checked);
                }
            },
            template: `
<div class="argwo-panel">
  <div class="argwo-hero">
    <div class="argwo-title">ARG Weaponry Workshop Origins</div>
    <div class="argwo-subtitle">Blockbench companion · native Display bridge ${ARGWO.VERSION}</div>
  </div>

  <div :class="statusClass">
    <div class="argwo-status-title">{{ compatibility.title }}</div>
    <div class="argwo-status-message">{{ compatibility.message }}</div>
  </div>

  <div class="argwo-section">Polygon meshes · Meshy</div>
  <div class="argwo-grid" v-if="meshyStatus">
    <div class="argwo-key">Meshy plugin</div>
    <div class="argwo-value">{{ meshyLabel }}</div>
    <div class="argwo-key">Plugin id</div>
    <div class="argwo-value">{{ meshyStatus.pluginId }}</div>
    <div class="argwo-key">Format.meshes</div>
    <div class="argwo-value">{{ meshyStatus.active ? 'enabled' : 'disabled' }}</div>
    <div class="argwo-key">Mesh elements</div>
    <div class="argwo-value">{{ meshyStatus.polygonMeshCount }}</div>
  </div>
  <div v-if="meshyStatus && !meshyStatus.active" class="argwo-notes">
    Meshy is optional for ARG core features but is required to author/export Bedrock polygon
    meshes. Install or enable the <b>meshy</b> plugin; ARG never toggles <b>Format.meshes</b> itself.
  </div>
  <div v-if="meshyMeshWarning" class="argwo-status warn">
    <div class="argwo-status-title">Meshy-dependent geometry</div>
    <div class="argwo-status-message">{{ meshyMeshWarning }}</div>
  </div>

  <div class="argwo-section">Project compatibility</div>
  <div class="argwo-grid">
    <template v-for="row in compatibility.details" :key="row[0]">
      <div class="argwo-key">{{ row[0] }}</div>
      <div class="argwo-value">{{ row[1] }}</div>
    </template>
  </div>

  <div v-if="compatibility.warnings.length" class="argwo-notes">
    <div v-for="warning in compatibility.warnings" :key="warning">{{ warning }}</div>
  </div>
  <div v-if="compatibility.missing.length" class="argwo-notes">
    Missing contract: <b>{{ compatibility.missing.join(', ') }}</b>
  </div>

  <div class="argwo-actions">
    <button @click="refresh">Refresh</button>
    <button @click="checkCompatibility">Check</button>
    <button @click="copyReport">Copy report</button>
  </div>

  <template v-if="showDetails">
    <div class="argwo-section">Display contexts</div>
    <div>
      <span v-for="id in contextChips" :key="id" class="argwo-chip">{{ id }}</span>
    </div>

    <div class="argwo-section">Project notes</div>
    <div class="argwo-notes">
      Bedrock entity models are read through Blockbench's native format. Polygon mesh geometry is preserved by that
      pipeline; this plugin does not introduce a second model format.
    </div>
    <div class="argwo-notes">
      ADS follows the mod's actual AdsConstraint: <b>ads_offset</b> is a retention value, and reload clips own their own
      authored retention. Open the ARG ADS workspace to preview the live constraint on the loaded weapon.
    </div>

    <div class="argwo-actions">
      <button @click="openAdsWorkspace">Open ARG ADS Workspace</button>
      <button @click="newArgModel">New ARG Animated Model</button>
      <button @click="openDisplay">Display reference</button>
      <button @click="openAds">ADS reference</button>
      <button @click="openAnimation">Animation reference</button>
      <button @click="openExportPlan">Export plan</button>
    </div>

    <div class="argwo-muted">
      ARG Display is the <b>ARG Display</b> workspace tab in the main toolbar. It opens Blockbench's native
      Display editor with the ARG companion panel; there is no second transform editor.
    </div>

    <label class="argwo-muted">
      <input type="checkbox" :checked="settings.arg_weaponry_require_base_bone !== false"
             @change="toggleRequireBase"> Require the ARG base bone
    </label>
    <label class="argwo-muted">
      <input type="checkbox" :checked="settings.arg_weaponry_show_research_details !== false"
             @change="toggleDetails"> Show research details
    </label>
    <div class="argwo-muted">
      Default namespace: <b>{{ settings.arg_weaponry_default_namespace || 'arg_pack' }}</b>
    </div>
  </template>

  <div class="argwo-muted">
    Scope: Blockbench's native Display panel is the display transform editor, ARG ADS previews the real AdsConstraint
    math on an isolated clone, and display JSON import/export is available. The complete weapon exporter remains planned.
  </div>
</div>`
        };
    }

    function createPanel(runtime) {
        return new global.Panel(ARGWO.PANEL_ID, {
            name: 'ARG Weaponry',
            icon: 'view_in_ar',
            optional: true,
            growable: true,
            resizable: true,
            min_height: 220,
            default_position: {
                slot: 'right_bar',
                height: 480
            },
            condition: () => Boolean(ARGWO.argProject && ARGWO.argProject.isArgProject(global.Project)),
            component: createPanelComponent(runtime)
        });
    }

    ARGWO.uiPanel = Object.freeze({ createPanel, createPanelComponent });
})(typeof globalThis !== 'undefined' ? globalThis : this);
