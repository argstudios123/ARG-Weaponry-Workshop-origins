/*
 * Live Stage B verification: the ARG ADS workspace.
 * Executed by tools/live-check.py --phase ads.
 */
(async () => {
  const report = { tests: [], info: {} };
  const T = (name, fn) => {
    try { report.tests.push({ name, ok: true, value: fn() }); }
    catch (error) { report.tests.push({ name, ok: false, error: String(error && error.stack || error) }); }
  };
  const A = async (name, fn) => {
    try { report.tests.push({ name, ok: true, value: await fn() }); }
    catch (error) { report.tests.push({ name, ok: false, error: String(error && error.stack || error) }); }
  };
  const assert = (c, m) => { if (!c) throw new Error(m || 'assert'); };
  const eq = (a, b, m) => {
    if (JSON.stringify(a) !== JSON.stringify(b)) {
      throw new Error((m || 'differ') + ': ' + JSON.stringify(a) + ' != ' + JSON.stringify(b));
    }
  };
  const near = (a, b, m) => {
    if (typeof a !== 'number' || Math.abs(a - b) > 1e-6) {
      throw new Error((m || 'number differs') + ': ' + a + ' != ' + b);
    }
  };
  const vec = value => Array.isArray(value) ? value.map(number => Math.round(number * 100000) / 100000) : value;
  const waitFor = (fn, timeout) => new Promise((resolve, reject) => {
    const start = Date.now();
    const tick = () => {
      let value = false;
      try { value = fn(); } catch (e) { value = false; }
      if (value) return resolve(value);
      if (Date.now() - start > timeout) return reject(new Error('timeout'));
      setTimeout(tick, 50);
    };
    tick();
  });
  const openProject = path => new Promise((resolve, reject) => {
    Blockbench.read([path], {}, files => {
      try { loadModelFile(files[0]); } catch (error) { return reject(error); }
      waitFor(() => window.Project && Project.name, 60000).then(resolve).catch(reject);
    });
  });
  const importAnimation = () => new Promise((resolve, reject) => {
    Blockbench.read([ANIMATION_PATH], {}, files => {
      try { AnimationCodec.getCodec().importFile(files[0], true); resolve(); }
      catch (error) { reject(error); }
    });
  });

  const PLUGIN_PATH = __PLUGIN_PATH__;
  const PROJECT_PATH = __PROJECT_PATH__;
  const ANIMATION_PATH = __ANIMATION_PATH__;

  await waitFor(() => window.Plugin && typeof Plugin.register === 'function' && window.Plugins
    && typeof loadModelFile === 'function' && window.Blockbench, 60000);
  const plugin = new Plugin('arg_weaponry_workshop_origins', {});
  await plugin.loadFromFile({ path: PLUGIN_PATH, name: PLUGIN_PATH, content: '' }, false);
  await waitFor(() => window.ARGWO && ARGWO.runtime && ARGWO.runtime.loaded, 30000);
  const workspace = ARGWO.runtime.adsWorkspace;
  const math = ARGWO.adsMath;
  report.info.version = ARGWO.VERSION;

  T('ARG ADS is registered as a real mode next to Edit/Paint/Display/Animate', () => {
    assert(Modes.options.arg_ads, 'mode registered');
    eq(Modes.options.arg_ads.name, 'ARG ADS');
    eq(Modes.options.arg_ads.category, 'navigate');
    assert(Modes.vue && Modes.vue.options.arg_ads, 'mode selector sees it');
    assert(Panels[ARGWO.ADS_PANEL_ID], 'workspace panel registered');
    assert(Modes.options.arg_ads.selectElements === false, 'read-only mode');
    return { mode: Modes.options.arg_ads.name, panel: Boolean(Panels[ARGWO.ADS_PANEL_ID]) };
  });

  await A('missing bones produce warnings instead of crashing', async () => {
    Formats[ARGWO.ARG_FORMAT_ID].new();
    await waitFor(() => window.Project && Group.all.length === 1, 30000);
    Modes.options.arg_ads.select();
    const state = workspace.inspect();
    assert(state.active, 'preview opened');
    assert(state.report, 'report exists');
    assert(state.warnings.some(w => w.includes('ads_offset')), 'missing ads_offset warning');
    assert(state.warnings.some(w => w.includes('default_view')), 'missing default_view warning');
    assert(state.warnings.some(w => w.includes('aiming_view')), 'missing aiming_view warning');
    Modes.options.edit.select();
    assert(!workspace.isActive(), 'closed cleanly');
    return { warnings: state.warnings.length };
  });

  await openProject(PROJECT_PATH);
  await importAnimation();
  await waitFor(() => Animation.all.length > 0, 30000);
  const idle = Animation.all.find(animation => /idle/.test(animation.name));
  const reload = Animation.all.find(animation => /reload/.test(animation.name) && !/empty/.test(animation.name));
  const inspectClip = Animation.all.find(animation => /inspect/.test(animation.name) && !/empty/.test(animation.name));
  const fire = Animation.all.find(animation => /fire/.test(animation.name) && !/last/.test(animation.name));
  assert(idle && reload && inspectClip && fire, 'real AK-74M clips imported');
  report.info.project = {
    format: Format.id,
    elements: Project.elements.length,
    meshes: Project.elements.filter(element => element.type === 'mesh').length,
    groups: Group.all.length,
    animations: Animation.all.length
  };

  const cameraBefore = {
    position: Preview.selected.camera.position.toArray(),
    target: Preview.selected.controls.target.toArray(),
    gizmos: Canvas.show_gizmos,
    grid: three_grid.visible,
    ground: Canvas.ground_plane.visible
  };
  const compiledBefore = Codecs.project.compile({ raw: true, compressed: false });
  const geometryBefore = JSON.stringify(compiledBefore.elements);
  const animationsBefore = JSON.stringify(compiledBefore.animations);
  const groupsBefore = JSON.stringify(compiledBefore.groups);
  const displayBefore = JSON.stringify(Project.display_settings || {});

  Modes.options.arg_ads.select();
  T('the ARG ADS workspace opens with an isolated weapon preview', () => {
    assert(workspace.isActive(), 'workspace active');
    assert(Modes.arg_ads, 'mode selected');
    eq(Toolbox.selected.id, ARGWO.ADS_TOOL_ID, 'read-only ADS tool active');
    eq(Toolbox.selected.selectElements, false, 'tool cannot select elements');
    assert(Panels[ARGWO.ADS_PANEL_ID], 'panel exists');
    assert(!Project.model_3d.visible, 'original hidden');
    const root = Canvas.scene.getObjectByName('arg_ads_preview_root');
    assert(root, 'preview root added');
    assert(root.getObjectByName('arg_ads_preview_model'), 'preview clone added');
    assert(root.getObjectByName(ARGWO.ADS_MODE_ID) === undefined, 'no fake nested mode');
    assert(!Canvas.show_gizmos, 'gizmos hidden');
    assert(!three_grid.visible, 'grid hidden');
    const box = new THREE.Box3().setFromObject(root);
    const camera = Preview.selected.camera;
    assert(!box.containsPoint(camera.position), 'inspection camera outside the weapon bounds');
    assert(Number.isFinite(camera.position.x) && Number.isFinite(camera.position.y)
      && Number.isFinite(camera.position.z), 'finite inspection camera');
    return {
      root: Boolean(root),
      modelElements: root.getObjectByName('arg_ads_preview_model').children.length
    };
  });

  await A('the ADS panel is mounted and its progress controls drive the preview', async () => {
    const panel = document.querySelector('.argwo-ads-panel');
    assert(panel, 'panel rendered');
    await waitFor(() => panel.textContent.includes('ads_offset'), 5000);
    const text = panel.textContent;
    assert(text.includes('ARG ADS') && text.includes('Hip-fire') && text.includes('ADS'), 'header and ADS controls');
    assert(text.includes('ads_offset') && text.includes('default_view') && text.includes('aiming_view'),
      'inspection sections');
    const range = panel.querySelector('input[type="range"]');
    assert(range, 'progress slider rendered');
    range.value = '50';
    range.dispatchEvent(new Event('input', { bubbles: true }));
    near(workspace.inspect().progress, 0.5, 'slider drives progress');
    const number = panel.querySelector('input.argwo-number');
    assert(number, 'progress number rendered');
    number.value = '25';
    number.dispatchEvent(new Event('change', { bubbles: true }));
    near(workspace.inspect().progress, 0.25, 'number input drives progress');
    const ranges = panel.querySelectorAll('input[type="range"]');
    if (ranges.length > 1) {
      ranges[1].value = '1';
      ranges[1].dispatchEvent(new Event('input', { bubbles: true }));
      near(workspace.inspect().time, 1, 'time slider drives sampling');
    }
    const selects = Array.from(panel.querySelectorAll('select'));
    assert(selects.length >= 2, 'animation and retention selects rendered');
    const otherAnimation = Animation.all.find(animation => animation.uuid !== workspace.inspect().animationUuid);
    assert(otherAnimation, 'another animation available');
    selects[0].value = otherAnimation.uuid;
    selects[0].dispatchEvent(new Event('change', { bubbles: true }));
    eq(workspace.inspect().animationUuid, otherAnimation.uuid, 'animation selector drives sampling');
    const retentionSelect = selects.find(select => Array.from(select.options).some(option => option.value === 'locked'));
    assert(retentionSelect, 'retention source select rendered');
    retentionSelect.value = 'clip';
    retentionSelect.dispatchEvent(new Event('change', { bubbles: true }));
    eq(workspace.inspect().retentionSource, 'clip', 'retention source select');
    retentionSelect.value = 'auto';
    retentionSelect.dispatchEvent(new Event('change', { bubbles: true }));
    const buttons = Array.from(panel.querySelectorAll('button'));
    const click = label => {
      const button = buttons.find(item => item.textContent.includes(label));
      assert(button, 'button ' + label);
      button.click();
    };
    click('ADS');
    near(workspace.inspect().progress, 1, 'ADS button');
    click('Hip-fire');
    near(workspace.inspect().progress, 0, 'hip-fire button');
    click('Default pose');
    eq(workspace.inspect().poseMode, 'rest', 'default pose button');
    click('Reset preview');
    eq(workspace.inspect().poseMode, 'animation', 'reset preview button');
    click('Refresh preview');
    assert(workspace.isActive(), 'refresh keeps the workspace active');
    assert(Canvas.scene.getObjectByName('arg_ads_preview_root'), 'refresh rebuilds the clone');
    workspace.setProgress(0);
    return { controls: true };
  });

  workspace.setAnimation(idle.uuid);
  workspace.setTime(0.5);
  workspace.setProgress(0.5);
  const half = workspace.inspect();
  const halfReport = half.report;
  T('idle animation is sampled and the constraint matches the Java formulas', () => {
    assert(halfReport, 'report');
    eq(halfReport.animation.name, idle.name);
    near(halfReport.animation.time, 0.5);
    assert(halfReport.base.animated, 'base animated');
    assert(halfReport.adsOffset.animated, 'ads_offset animated');
    const expectedRotation = math.rotationRetention(halfReport.adsOffsetAuthoredRotation,
      halfReport.offsetSample ? halfReport.offsetSample.rotation : null);
    const expectedPosition = math.positionRetention(halfReport.offsetSample ? halfReport.offsetSample.position : null);
    eq(vec(halfReport.retentionRotation), vec(expectedRotation), 'rotation retention');
    eq(vec(halfReport.retentionPosition), vec(expectedPosition), 'position retention');
    assert(halfReport.base.corrected, 'base corrected');
    const expected = math.applyConstraint(
      { bones: { base: halfReport.base.animated, ads_offset: halfReport.effectiveOffset,
        camera: halfReport.camera.animated } },
      { hasBase: true, hasAdsOffset: true, adsOffsetAuthoredRotation: halfReport.adsOffsetAuthoredRotation },
      { progress: 0.5, cameraEnabled: true, cameraRetention: 'ads_offset',
        offsetOverride: halfReport.effectiveOffset }
    );
    eq(vec(halfReport.base.corrected.rotation), vec(expected.bones.base.rotation), 'base rotation correction');
    eq(vec(halfReport.base.corrected.position), vec(expected.bones.base.position), 'base position correction');
    eq(vec(halfReport.base.corrected.scale), vec(halfReport.base.animated.scale), 'scale untouched');
    eq(vec(halfReport.adsOffset.animated.rotation), vec(halfReport.offsetSample.rotation), 'ads_offset untouched');
    return {
      rotation: vec(halfReport.retentionRotation),
      position: vec(halfReport.retentionPosition),
      base: halfReport.base.corrected
    };
  });

  T('hip-fire and ADS produce different placement matrices', () => {
    workspace.setProgress(0);
    const hip = workspace.inspect().report.placement.blended;
    workspace.setProgress(1);
    const ads = workspace.inspect().report.placement.blended;
    assert(JSON.stringify(hip.translation) !== JSON.stringify(ads.translation)
      || JSON.stringify(hip.quaternion) !== JSON.stringify(ads.quaternion), 'placement blend');
    near(hip.scale, 0.42);
    near(ads.scale, 0.42);
    return { hip: vec(hip.translation), ads: vec(ads.translation) };
  });

  T('intermediate progress is between hip and ADS and moves the preview', () => {
    workspace.setProgress(0);
    const hip = workspace.inspect().report.placement.blended.translation.slice();
    workspace.setProgress(1);
    const ads = workspace.inspect().report.placement.blended.translation.slice();
    workspace.setProgress(0.25);
    const low = workspace.inspect().report.placement.blended.translation.slice();
    workspace.setProgress(0.75);
    const high = workspace.inspect().report.placement.blended.translation.slice();
    const midpoint = hip.map((value, axis) => (value + ads[axis]) / 2);
    const closer = low.map((value, axis) => Math.abs(value - hip[axis]));
    const farther = high.map((value, axis) => Math.abs(value - hip[axis]));
    assert(closer.some((value, axis) => value < Math.abs(midpoint[axis] - hip[axis])), '25% near hip');
    assert(farther.some((value, axis) => value > Math.abs(midpoint[axis] - hip[axis])), '75% near ADS');
    return { low: vec(low), high: vec(high) };
  });


  workspace.setProgress(0.5);
  workspace.setAnimation(reload.uuid);
  workspace.setTime(1.0);
  const reloadState = workspace.inspect();
  T('a reload owns its authored ads_offset', () => {
    assert(reloadState.report, 'report');
    eq(reloadState.report.animation.kind, 'reload');
    assert(reloadState.report.adsOffset.animated, 'reload authors ads_offset');
    eq(vec(reloadState.report.effectiveOffset.rotation),
      vec(reloadState.report.offsetSample.rotation), 'reload sample is authoritative');
    assert(workspace.lockReloadRetention(), 'retention locked');
    const locked = workspace.inspect();
    eq(locked.retentionSource, 'locked');
    assert(locked.hasLockedRetention, 'locked sample stored');
    workspace.setAnimation(idle.uuid);
    const after = workspace.inspect();
    eq(after.retentionSource, 'locked', 'lock survives a clip change');
    eq(vec(after.report.effectiveOffset.rotation),
      vec(reloadState.report.offsetSample.rotation), 'reload retention retained on the return clip');
    return {
      reload: vec(reloadState.report.retentionRotation),
      returnClip: vec(after.report.retentionRotation)
    };
  });

  workspace.setRetentionSource('auto');
  workspace.clearLockedRetention();
  workspace.setAnimation(idle.uuid);
  workspace.setTime(0.5);
  const idleOffset = workspace.inspect().report.effectiveOffset;
  workspace.setAnimation(inspectClip.uuid);
  workspace.setTime(0.5);
  const actionState = workspace.inspect();
  T('an action clip without ads_offset uses the last ADS retention, not a reload default', () => {
    eq(actionState.report.animation.kind, 'action');
    assert(actionState.report.adsOffset.animated === null, 'inspect clip does not author ads_offset');
    assert(actionState.report.effectiveOffset, 'fallback retention exists');
    eq(vec(actionState.report.effectiveOffset.rotation), vec(idleOffset.rotation),
      'fallback equals the last ADS sample');
    return { kind: actionState.report.animation.kind };
  });

  workspace.setAnimation(fire.uuid);
  workspace.setTime(0.2);
  workspace.setProgress(1);
  workspace.setCameraRetentionMode('modifier');
  workspace.setCameraModifier(0.5);
  const cameraState = workspace.inspect();
  T('camera correction uses camera_constraint_modifier and is inspectable', () => {
    assert(cameraState.report.camera.present, 'camera bone present');
    assert(cameraState.report.camera.animated, 'camera animated by fire');
    near(cameraState.report.camera.retention, 0.5, 'camera retention');
    const raw = cameraState.report.camera.animated.rotation;
    const corrected = cameraState.report.camera.corrected.rotation;
    for (let axis = 0; axis < 3; axis++) {
      near(corrected[axis], raw[axis] * 0.5, 'camera axis ' + axis);
    }
    const orientation = cameraState.report.camera.orientation;
    assert(orientation && orientation.viewRotation, 'view rotation quaternion');
    near(Math.hypot(...orientation.viewRotation), 1, 'unit quaternion');
    const product = math.quatMultiply(orientation.orientationChange, orientation.viewRotation);
    near(product[0], 0, 'inverse x'); near(product[1], 0, 'inverse y');
    near(product[2], 0, 'inverse z'); near(product[3], 1, 'inverse w');
    if (cameraState.report.camera.animated.position) {
      assert(cameraState.report.camera.position, 'camera position correction');
    } else {
      assert(cameraState.report.camera.position === null, 'no camera position channel');
    }
    return {
      retention: cameraState.report.camera.retention,
      raw: vec(raw), corrected: vec(corrected),
      viewRotation: vec(orientation.viewRotation)
    };
  });

  workspace.setCameraRetentionMode('ads_offset');
  workspace.setCameraModifier(0.5);
  workspace.setProgress(0);


  Modes.options.edit.select();
  const compiledAfter = Codecs.project.compile({ raw: true, compressed: false });
  const geometryAfter = JSON.stringify(compiledAfter.elements);
  const animationsAfter = JSON.stringify(compiledAfter.animations);
  const groupsAfter = JSON.stringify(compiledAfter.groups);
  const displayAfter = JSON.stringify(Project.display_settings || {});
  const cameraAfter = {
    position: Preview.selected.camera.position.toArray(),
    target: Preview.selected.controls.target.toArray(),
    gizmos: Canvas.show_gizmos,
    grid: three_grid.visible,
    ground: Canvas.ground_plane.visible
  };
  T('leaving the workspace restores the scene, camera and original data', () => {
    assert(!workspace.isActive(), 'inactive');
    assert(Project.model_3d.visible, 'model visible');
    assert(!Canvas.scene.getObjectByName('arg_ads_preview_root'), 'preview root removed');
    assert(Canvas.show_gizmos, 'gizmos restored');
    eq(cameraAfter.grid, cameraBefore.grid, 'grid visibility restored');
    eq(cameraAfter.ground, cameraBefore.ground, 'ground visibility restored');
    eq(cameraAfter.position, cameraBefore.position, 'camera position restored');
    eq(cameraAfter.target, cameraBefore.target, 'camera target restored');
    eq(geometryAfter, geometryBefore, 'polygon mesh geometry unchanged');
    eq(animationsAfter, animationsBefore, 'animation data unchanged');
    eq(groupsAfter, groupsBefore, 'bone authored transforms unchanged');
    eq(displayAfter, displayBefore, 'native display settings untouched by ADS');
    return { visible: true, geometryEqual: true, animationsEqual: true };
  });

  const beforeChildren = Canvas.scene.children.length;
  Modes.options.arg_ads.select(); Modes.options.edit.select();
  Modes.options.arg_ads.select(); Modes.options.edit.select();
  Modes.options.arg_ads.select(); Modes.options.edit.select();
  T('repeated workspace entry does not accumulate transforms or scene objects', () => {
    eq(Canvas.scene.children.length, beforeChildren, 'scene child count');
    assert(!Canvas.scene.getObjectByName('arg_ads_preview_root'), 'no preview root');
    assert(Project.model_3d.visible, 'model visible');
    return { children: Canvas.scene.children.length };
  });

  await A('switching projects while ARG ADS is active restores the previous project scene', async () => {
    const oldName = Project.name;
    Modes.options.arg_ads.select();
    assert(workspace.isActive(), 'active before project switch');
    Formats[ARGWO.ARG_FORMAT_ID].new();
    await waitFor(() => Project && Project.name === 'arg_animated_model', 30000);
    await waitFor(() => !workspace.isActive(), 5000);
    await waitFor(() => Modes.id === 'edit', 5000);
    const oldProject = ModelProject.all.find(project => project.name === oldName);
    assert(oldProject, 'old project still open');
    oldProject.select();
    await waitFor(() => Project === oldProject, 30000);
    assert(oldProject.model_3d.visible, 'previous project model restored');
    assert(!Canvas.scene.getObjectByName('arg_ads_preview_root'), 'no clone left behind');
    return { oldName, mode: Modes.id };
  });


  T('switching to Paint, Animate, Display and Edit restores the preview each time', () => {
    Modes.options.arg_ads.select();
    assert(workspace.isActive(), 'ADS active');
    Modes.options.paint.select();
    eq(Modes.id, 'paint');
    assert(!workspace.isActive(), 'left ADS for paint');
    Modes.options.animate.select();
    eq(Modes.id, 'animate');
    assert(!workspace.isActive(), 'left ADS for animate');
    Modes.options.display.select();
    eq(Modes.id, 'display');
    assert(!workspace.isActive(), 'left ADS for display');
    Modes.options.edit.select();
    eq(Modes.id, 'edit');
    assert(!workspace.isActive(), 'left ADS for edit');
    assert(Project.model_3d.visible, 'model visible after mode switches');
    assert(!Canvas.scene.getObjectByName('arg_ads_preview_root'), 'no clone left behind');
    return { mode: Modes.id };
  });

  T('native Display synchronization still works after using ARG ADS', () => {
    Modes.options.display.select();
    assert(Modes.display, 'display mode entered');
    const editor = ARGWO.runtime.displayEditor;
    editor.importJsonText(JSON.stringify({ display_views: { gui: { translation: [1, 2, 3] } } }), 'ads-live.json');
    const slot = Project.display_settings.gui;
    slot.translation[1] = -4.5;
    DisplayMode.display_slot = 'gui';
    DisplayMode.updateDisplayBase();
    const doc = editor.config.display_views.gui;
    assert(doc && doc.translation, 'ARG doc updated');
    near(doc.translation[1], -4.5);
    Modes.options.edit.select();
    return { gui: doc.translation };
  });

  let disabled = null;
  T('plugin disable/re-enable while ARG ADS is active restores the scene and registration', () => {
    Modes.options.arg_ads.select();
    assert(workspace.isActive(), 'active before disable');
    plugin.toggleDisabled();
    disabled = {
      active: workspace.isActive(),
      mode: Boolean(Modes.options.arg_ads),
      format: Boolean(Formats[ARGWO.ARG_FORMAT_ID]),
      startScreenFormat: Boolean(StartScreen.vue && StartScreen.vue.formats[ARGWO.ARG_FORMAT_ID]),
      selectedMode: Modes.id,
      property: Boolean(ModelProject.properties.arg_weaponry_display),
      data: Boolean(Project.arg_weaponry_display),
      visible: Project.model_3d.visible,
      root: Boolean(Canvas.scene.getObjectByName('arg_ads_preview_root'))
    };
    assert(!disabled.active, 'workspace stopped');
    assert(!disabled.mode, 'mode removed');
    assert(!disabled.format && !disabled.startScreenFormat, 'format entry removed');
    assert(disabled.property && disabled.data, 'project storage kept');
    assert(disabled.visible && !disabled.root, 'scene restored');
    plugin.toggleDisabled();
    assert(ARGWO.runtime.loaded, 'plugin reloaded');
    assert(Modes.options.arg_ads, 'mode restored');
    assert(Formats[ARGWO.ARG_FORMAT_ID], 'format restored');
    assert(StartScreen.vue && StartScreen.vue.formats[ARGWO.ARG_FORMAT_ID], 'start screen entry restored');
    return disabled;
  });

  report.info.totals = {
    passed: report.tests.filter(entry => entry.ok).length,
    failed: report.tests.filter(entry => !entry.ok).length,
    total: report.tests.length
  };
  return report;
})()

