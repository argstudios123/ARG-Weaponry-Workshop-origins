/* Template for the compact ARG Display companion panel. No transform inputs live here. */
(function (global) {
    'use strict';
    const ARGWO = global.ARGWO = global.ARGWO || {};
    ARGWO.displayPanelTemplate = `
<div class="argwo-display-panel">
  <div class="argwo-display-header">
    <div>
      <div class="argwo-title">ARG Display</div>
      <div class="argwo-subtitle">ARG Weaponry Workshop Origins · companion for the <b>ARG Display</b> workspace tab (native Blockbench Display editor)</div>
    </div>
    <span class="argwo-badge" :class="{on: badge.on}">{{ badge.text }}</span>
  </div>

  <div v-if="!hasProject" class="argwo-status neutral">
    <div class="argwo-status-title">No project open</div>
    <div class="argwo-status-message">Load an ARG Weaponry Bedrock Entity model first.</div>
  </div>
  <div v-else-if="!supported" class="argwo-status bad">
    <div class="argwo-status-title">Unsupported project</div>
    <div class="argwo-status-message">ARG display editing requires Blockbench's Bedrock Entity Model format. GeckoLib and converted projects are not accepted.</div>
  </div>

  <template v-if="hasProject && supported">
    <div class="argwo-display-toolbar">
      <button @click="alignNative">ARG &#8594; Display</button>
      <button @click="readNative">Use native values</button>
      <button @click="refreshViewport">Refresh view</button>
      <button @click="importFile">Import JSON</button>
      <button @click="exportFile">Export JSON</button>
    </div>

    <label class="argwo-muted">
      <input type="checkbox" :checked="syncEnabled" @change="toggleSync">
      Synchronize native Display edits into the ARG document
    </label>

    <div class="argwo-section">Native Display workspace</div>
    <div class="argwo-grid">
      <div class="argwo-key">Workspace</div>
      <div class="argwo-value">{{ nativeStatus.inDisplayMode ? 'Active · Blockbench Display' : 'Not open' }}</div>
      <div class="argwo-key">Native context</div>
      <div class="argwo-value">{{ nativeStatus.nativeSlot || '—' }}</div>
      <div class="argwo-key">ARG context</div>
      <div class="argwo-value">{{ nativeStatus.argContext || 'Not an ARG context' }}</div>
      <div class="argwo-key">Rotation order</div>
      <div class="argwo-value">{{ nativeStatus.rotationOrder }} · T · Rz · Ry · Rx · S</div>
    </div>
    <div class="argwo-muted">
      Translation, rotation and scale are edited only in Blockbench's native Display panel.
      This panel never duplicates those controls. While active, the native viewport uses the ARG
      Rz·Ry·Rx rotation order, the authored 1/16-block translation values and Blockbench's model
      origin (the block centre, (0, 8, 0) in the geometry).
    </div>

    <div class="argwo-section">ARG contexts</div>
    <div class="argwo-context-list">
      <button v-for="row in contexts" :key="row.id" class="argwo-context-chip"
              :class="{active: row.active, configured: row.configured, hid: row.collapsed}"
              :title="row.note" @click="goToContext(row.id)">{{ row.id }}</button>
    </div>
    <div class="argwo-muted">Click a context to switch Blockbench's own native context selector. Active context: <b>{{ selectedContext }}</b>. {{ contextInfo.note }}</div>

    <div class="argwo-readonly">
      <div v-for="row in summaryRows" :key="row.field" class="argwo-readonly-row">
        <span class="argwo-key">{{ row.label }}</span>
        <span :class="row.declared ? 'argwo-value' : 'argwo-muted'">{{ row.text }}</span>
        <span class="argwo-chip">{{ row.declared ? 'in ARG' : 'omitted' }}</span>
      </div>
    </div>
    <div class="argwo-muted">Read-only. Omitted fields stay omitted in the exported JSON; the native default is shown for reference.</div>

    <div v-if="collapsed" class="argwo-status warn">
      <div class="argwo-status-title">Zero scale</div>
      <div class="argwo-status-message">At least one scale axis is zero, so this context is hidden in ARG Weaponry. Blockbench draws it at a tiny scale in its viewport.</div>
    </div>

    <div v-if="warnings.length" class="argwo-notes">
      <div v-for="warning in warnings" :key="warning">{{ warning }}</div>
    </div>
    <div v-if="lastMessage" :class="'argwo-status ' + lastTone">
      <div class="argwo-status-message">{{ lastMessage }}</div>
    </div>

    <div class="argwo-section">Resource identifiers</div>
    <div class="argwo-resource-grid">
      <label>Animations</label><input class="argwo-text" :value="resource('animations')" @change="setResource('animations', $event)" placeholder="arg_pack:weapons/path/to/weapon">
      <label>Model</label><input class="argwo-text" :value="resource('model')" @change="setResource('model', $event)" placeholder="arg_pack:weapons/path/to/weapon">
      <label>Texture</label><input class="argwo-text" :value="resource('texture')" @change="setResource('texture', $event)" placeholder="arg_pack:weapons/path/to/weapon">
      <label>Slot texture</label><input class="argwo-text" :value="resource('slot')" @change="setResource('slot', $event)" placeholder="arg_pack:gui/hud/slots/weapon">
    </div>

    <div class="argwo-section">Configured contexts</div>
    <div>
      <span v-for="id in configuredContexts" :key="id" class="argwo-chip">{{ id }}</span>
      <span v-if="!configuredContexts.length" class="argwo-muted">None yet — edit a transform in the native Display panel or import JSON.</span>
    </div>

    <div class="argwo-muted">
      The ARG document is stored in the project property <b>arg_weaponry_display</b>. Geometry, polygon meshes, bones, UVs, textures and animations are never modified.
      Export writes exactly the seven ARG contexts and skips Blockbench-only metadata (rotation_pivot, scale_pivot, mirror).
    </div>
    <div class="argwo-muted">
      Native settings are Blockbench data. ARG owns the seven supported contexts while this plugin is active; first-person and embedded contexts are never mapped into ARG.
    </div>
  </template>
</div>`;
})(typeof globalThis !== 'undefined' ? globalThis : this);

