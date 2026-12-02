/* Template for the ARG ADS workspace panel. */
(function (global) {
    'use strict';
    const ARGWO = global.ARGWO = global.ARGWO || {};
    ARGWO.adsPanelTemplate = `
<div class="argwo-display-panel argwo-ads-panel">
  <div class="argwo-display-header">
    <div>
      <div class="argwo-title">ARG ADS</div>
      <div class="argwo-subtitle">ARG Weaponry Workshop Origins · constrained aim preview</div>
    </div>
    <span class="argwo-badge" :class="{on: state.active}">{{ state.active ? 'PREVIEW' : 'IDLE' }}</span>
  </div>

  <div v-if="!hasProject" class="argwo-status neutral">
    <div class="argwo-status-title">No project open</div>
    <div class="argwo-status-message">Open an ARG Weaponry Bedrock Entity model to use the ARG ADS workspace.</div>
  </div>
  <div v-else-if="!supported" class="argwo-status bad">
    <div class="argwo-status-title">Unsupported project</div>
    <div class="argwo-status-message">ARG ADS requires Blockbench's Bedrock Entity Model format.</div>
  </div>

  <template v-if="hasProject && supported">
    <div class="argwo-display-toolbar">
      <button @click="hipFire" :class="{active: state.progress === 0}">Hip-fire</button>
      <button @click="ads" :class="{active: state.progress === 1}">ADS</button>
      <button @click="resetPreview">Reset preview</button>
      <button @click="defaultPose">Default pose</button>
      <button @click="refreshPreview">Refresh preview</button>
      <button @click="closeWorkspace">Return to Edit</button>
    </div>

    <div class="argwo-section">ADS progress · eased [0, 1]</div>
    <div class="argwo-ads-progress">
      <input type="range" min="0" max="100" step="0.1" :value="progressPercent" @input="onProgressRange">
      <input class="argwo-number" type="number" min="0" max="100" step="0.1" :value="progressPercent" @change="onProgressNumber">
      <span class="argwo-muted">%</span>
    </div>
    <div class="argwo-muted">
      This value is the actual eased ADS progress the Java constraint consumes. Hip-fire is 0, full ADS is 1.
    </div>

    <div class="argwo-section">Animation · native preview</div>
    <select :value="state.animationUuid" @change="onAnimation">
      <option value="">Default authored pose (no animation)</option>
      <option v-for="animation in state.animations" :key="animation.uuid" :value="animation.uuid">{{ animation.name }}</option>
    </select>
    <div v-if="state.animationUuid && state.animationLength > 0" class="argwo-ads-progress">
      <input type="range" min="0" :max="state.animationLength" step="0.01" :value="state.time" @input="onTimeRange">
      <input class="argwo-number" type="number" min="0" :max="state.animationLength" step="0.01" :value="state.time" @change="onTimeNumber">
      <span class="argwo-muted">s</span>
    </div>
    <div v-if="state.animationUuid && state.animationLength > 0" class="argwo-ads-progress argwo-ads-playback">
      <button @click="togglePlayback">{{ state.playing ? 'Pause' : 'Play' }}</button>
      <button @click="restartPlayback">Restart</button>
      <span class="argwo-muted">{{ timeText }}</span>
    </div>
    <div class="argwo-muted">
      Samples the selected authored clip with Blockbench's own animation interpolation. Play/Pause and timeline scrubbing
      update the ADS preview without changing keyframes or project data. The Java runtime's idle/reload/aim layer selection and
      cross-fades are not simulated in this preview; the retention and ADS correction are.
    </div>

    <div class="argwo-section">Camera · Link Camera to Preview</div>
    <div v-if="state.cameraLink.available" class="argwo-muted">
      <template v-if="state.cameraLink.linked">
        Linked to <b>{{ state.cameraLink.name || 'camera' }}</b> through the Cameras plugin. The ADS preview follows that
        camera's position, rotation and FOV; clearing the link restores the normal ADS framing.
      </template>
      <template v-else>
        No camera is linked to this preview. Select a camera and use <b>Link Camera to Preview</b> in the Cameras plugin;
        the ADS preview will follow it automatically.
      </template>
    </div>
    <div v-else class="argwo-muted">
      The Cameras plugin is not active. The ADS preview uses its normal framing.
    </div>

    <div v-if="report" class="argwo-section">Retention</div>
    <div v-if="report" class="argwo-grid">
      <div class="argwo-key">Clip kind</div>
      <div class="argwo-value">{{ report.animation.kind }} · {{ report.animation.name }}</div>
      <div class="argwo-key">Source</div>
      <div class="argwo-value">
        <select :value="state.retentionSource" @change="onRetention">
          <option value="auto">Auto · clip with ADS fallback</option>
          <option value="clip">Selected clip only</option>
          <option value="locked">Locked reload retention</option>
        </select>
      </div>
      <div class="argwo-key">Rotation</div>
      <div class="argwo-value">{{ vec(report.retentionRotation) }}</div>
      <div class="argwo-key">Position</div>
      <div class="argwo-value">{{ vec(report.retentionPosition) }}</div>
    </div>
    <div v-if="report" class="argwo-ads-readout">
      <span>ads_offset authored</span><span>{{ vec(report.adsOffsetAuthoredRotation) }}</span>
      <span>ads_offset sampled</span><span>{{ sampleText(report.offsetSample) }}</span>
      <span>Effective retention</span><span>{{ sampleText(report.effectiveOffset) }}</span>
    </div>
    <div v-if="report" class="argwo-actions">
      <button @click="lockReload">Lock reload retention</button>
      <button @click="clearLock">Clear lock</button>
    </div>
    <div v-if="report && report.animation.kind === 'reload'" class="argwo-status warn">
      <div class="argwo-status-title">Reload owns ads_offset</div>
      <div class="argwo-status-message">
        This reload clip's authored ads_offset is used directly. The idle-retention fallback is suspended, as in WeaponViewController.
        Use <b>Lock reload retention</b> and then switch to an idle/aim clip to inspect the return transition's retained value.
      </div>
    </div>
    <div v-if="report && report.animation.kind === 'action' && !report.offsetSample" class="argwo-status warn">
      <div class="argwo-status-title">Action without ads_offset</div>
      <div class="argwo-status-message">
        The selected action clip does not animate ads_offset. Auto mode uses the last sampled ADS retention, matching
        ViewController.preserveAdsRetention. A reload never uses this fallback.
      </div>
    </div>

    <div v-if="report" class="argwo-section">Bone inspection</div>
    <div v-if="report" class="argwo-ads-bone">
      <div class="argwo-ads-bone-title"><span>base</span><span class="argwo-chip">{{ report.base.present ? 'present' : 'missing' }}</span></div>
      <div class="argwo-ads-readout" v-if="report.base.present">
        <span>Authored rot</span><span>{{ vec(report.base.authoredRotation) }}</span>
        <span>Animated</span><span>{{ sampleText(report.base.animated) }}</span>
        <span>Corrected</span><span>{{ sampleText(report.base.corrected) }}</span>
        <span>Constraint</span><span>{{ report.base.changed ? 'applied' : 'unchanged' }}</span>
      </div>
    </div>
    <div v-if="report" class="argwo-ads-bone">
      <div class="argwo-ads-bone-title"><span>ads_offset</span><span class="argwo-chip">{{ report.adsOffset.present ? 'present' : 'missing' }}</span></div>
      <div class="argwo-ads-readout" v-if="report.adsOffset.present">
        <span>Authored rot</span><span>{{ vec(report.adsOffset.authoredRotation) }}</span>
        <span>Sampled</span><span>{{ sampleText(report.adsOffset.animated) }}</span>
        <span>Effective</span><span>{{ sampleText(report.adsOffset.effective) }}</span>
      </div>
    </div>
    <div v-if="report" class="argwo-ads-bone">
      <div class="argwo-ads-bone-title"><span>camera</span><span class="argwo-chip">{{ report.camera.present ? 'present' : 'missing' }}</span></div>
      <div v-if="report.camera.present" class="argwo-ads-readout">
        <span>Animated</span><span>{{ sampleText(report.camera.animated) }}</span>
        <span>Corrected</span><span>{{ sampleText(report.camera.corrected) }}</span>
        <span>Orientation D</span><span class="argwo-ads-quat">{{ quat(report.camera.orientation ? report.camera.orientation.orientationChange : null) }}</span>
        <span>View rotation</span><span class="argwo-ads-quat">{{ quat(report.camera.orientation ? report.camera.orientation.viewRotation : null) }}</span>
        <span>Position model</span><span>{{ report.camera.position ? vec(report.camera.position.model) : '—' }}</span>
        <span>Position blocks</span><span>{{ report.camera.position ? vec(report.camera.position.blocks) : '—' }}</span>
      </div>
      <div class="argwo-muted" v-if="report.camera.present">
        Camera correction drives the Minecraft camera, not weapon geometry. The preview exposes the same corrected values and
        quaternions without moving Blockbench's inspection camera.
      </div>
    </div>

    <div v-if="report" class="argwo-section">Camera constraint</div>
    <div v-if="report" class="argwo-grid">
      <div class="argwo-key">Enabled</div>
      <div class="argwo-value"><input type="checkbox" :checked="state.cameraEnabled" @change="onCameraEnabled"> {{ state.cameraEnabled ? 'yes' : 'no' }}</div>
      <div class="argwo-key">Retention</div>
      <div class="argwo-value">
        <select :value="state.cameraRetentionMode" @change="onCameraMode">
          <option value="ads_offset">Use ads_offset values</option>
          <option value="modifier">Use camera_constraint_modifier</option>
        </select>
      </div>
      <div class="argwo-key">Modifier</div>
      <div class="argwo-value">
        <input class="argwo-number" type="number" min="0" max="1" step="0.01"
               :value="state.cameraModifier" :disabled="state.cameraRetentionMode !== 'modifier'" @change="onCameraModifier">
      </div>
    </div>
    <div v-if="report" class="argwo-muted">
      With the ads_offset mode, the camera uses the same per-axis retention as the base bone. The modifier mode reproduces
      camera_constraint_modifier (for example the AK-74M weapon definition declares 0.5). Scale is never applied to the camera.
    </div>

    <div v-if="report" class="argwo-section">Placement anchors</div>
    <div v-if="report" class="argwo-grid">
      <div class="argwo-key">default_view</div>
      <div class="argwo-value">{{ anchorLine(report.placement.defaultView) }}</div>
      <div class="argwo-key">aiming_view</div>
      <div class="argwo-value">{{ anchorLine(report.placement.aimingView) }}</div>
      <div class="argwo-key">View scale</div>
      <div class="argwo-value">{{ report.placement.scale.toFixed(3) }} · ViewBoneTransform.SCALE</div>
      <div class="argwo-key">Blend move</div>
      <div class="argwo-value">{{ vec(report.placement.blended.translation) }}</div>
      <div class="argwo-key">Blend rot</div>
      <div class="argwo-value argwo-ads-quat">{{ quat(report.placement.blended.quaternion) }}</div>
    </div>

    <div v-if="report && report.warnings.length" class="argwo-notes">
      <div v-for="warning in report.warnings" :key="warning">{{ warning }}</div>
    </div>
    <div v-else-if="state.warnings.length" class="argwo-notes">
      <div v-for="warning in state.warnings" :key="warning">{{ warning }}</div>
    </div>
    <div v-if="state.lastMessage" :class="'argwo-status ' + state.lastTone">
      <div class="argwo-status-message">{{ state.lastMessage }}</div>
    </div>

    <div class="argwo-muted">
      ARG ADS uses an isolated clone of <b>Project.model_3d</b>. Original geometry, bones, UVs, textures and animation files are
      never modified. The authored + animated pose is copied from Blockbench's animators; the ADS correction is applied only to
      the preview clone.
    </div>
  </template>
</div>`;
})(typeof globalThis !== 'undefined' ? globalThis : this);

