/*
 * Live project-isolation and optional-Meshy verification.
 * Run without __MESHY_PATH__ for ordinary projects, or with it to load the real Meshy plugin.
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
  const assert = (condition, message) => { if (!condition) throw new Error(message || 'assert'); };
  const eq = (actual, expected, message) => {
    if (JSON.stringify(actual) !== JSON.stringify(expected)) {
      throw new Error((message || 'Values differ') + ': ' + JSON.stringify(actual)
        + ' != ' + JSON.stringify(expected));
    }
  };
  const equal = eq;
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
  const createProject = async (creator, formatId) => {
    const previous = window.Project;
    creator();
    await waitFor(() => window.Project && Project !== previous && Project.format
      && Project.format.id === formatId, 30000);
    return Project;
  };
  const PLUGIN_PATH = __PLUGIN_PATH__;
  const PROJECT_PATH = __PROJECT_PATH__;
  const MESHY_PATH = __MESHY_PATH__;
  const REOPEN_PATH = __REOPEN_PATH__;

  await waitFor(() => window.Plugin && typeof Plugin.register === 'function' && window.Plugins
    && window.Interface && Interface.Panels && Interface.Panels.animations
    && Interface.Panels.animations.inside_vue
    && typeof loadModelFile === 'function' && window.Blockbench, 60000);
  let meshyPlugin = null;
  if (MESHY_PATH) {
    meshyPlugin = new Plugin('meshy', {});
    await meshyPlugin.loadFromFile({ path: MESHY_PATH, name: MESHY_PATH, content: '' }, false);
    await waitFor(() => Formats.bedrock && Formats.bedrock.meshes === true, 30000);
  }
  const plugin = new Plugin('arg_weaponry_workshop_origins', {});
  await plugin.loadFromFile({ path: PLUGIN_PATH, name: PLUGIN_PATH, content: '' }, false);
  await waitFor(() => window.ARGWO && ARGWO.runtime && ARGWO.runtime.loaded, 30000);
  const ids = {
    main: ARGWO.PANEL_ID,
    display: ARGWO.DISPLAY_PANEL_ID,
    ads: ARGWO.ADS_PANEL_ID
  };
  const panelState = id => {
    const panel = Panels[id];
    return {
      exists: Boolean(panel),
      condition: panel ? Condition(panel.condition) : null,
      visible: panel && panel.node ? Boolean(panel.node.offsetParent) : false
    };
  };
  const panelStates = () => ({
    main: panelState(ids.main),
    display: panelState(ids.display),
    ads: panelState(ids.ads)
  });
  const actionState = id => {
    const action = global.BarItems && global.BarItems[id];
    return {
      exists: Boolean(action),
      condition: action && action.condition != null ? Condition(action.condition) : null
    };
  };
  const argKeys = () => {
    const raw = Codecs.project.compile({ raw: true, compressed: false });
    return Object.keys(raw).filter(key => key.includes('arg_weaponry'));
  };
  const assertHidden = (states, label) => {
    eq(states.main.condition, false, label + ' main condition');
    eq(states.main.visible, false, label + ' main hidden');
    eq(states.display.condition, false, label + ' display condition');
    eq(states.display.visible, false, label + ' display hidden');
    eq(states.ads.condition, false, label + ' ads condition');
    eq(states.ads.visible, false, label + ' ads hidden');
  };
  const assertShown = (states, label) => {
    eq(states.main.condition, true, label + ' main condition');
    eq(states.main.visible, true, label + ' main visible');
    eq(states.display.condition, true, label + ' display condition');
    eq(states.display.visible, true, label + ' display visible');
  };
  report.info.meshyLoaded = Boolean(meshyPlugin);
  report.info.meshyActive = ARGWO.meshy.active();
  report.info.argMarkerRegistered = ARGWO.argProject.isRegistered();

  const ordinaryEntity = await createProject(() => Formats.bedrock.new(), 'bedrock');
  const ordinaryBefore = {
    display: JSON.stringify(Project.display_settings || {}),
    marker: Project.arg_weaponry_project,
    displayData: JSON.stringify(Project.arg_weaponry_display || {})
  };
  T('ordinary Bedrock Entity projects show no ARG panels, warnings or saved ARG fields', () => {
    const states = panelStates();
    assertHidden(states, 'ordinary entity');
    eq(argKeys(), [], 'ordinary entity compile has no ARG fields');
    equal(actionState('arg_weaponry_check_compatibility').condition, false, 'compatibility action hidden');
    equal(actionState('arg_weaponry_convert_project').condition, true, 'explicit conversion is available for ordinary Bedrock projects');
    equal(Modes.options.display.name, 'Display', 'native Display tab keeps its name on ordinary projects');
    equal(Modes.options.display.condition(), false, 'native Display stays hidden on ordinary Bedrock Entity projects');
    return { states, compileKeys: argKeys(), meshyActive: ARGWO.meshy.active() };
  });

  const ordinaryBlock = await createProject(() => Formats.bedrock_block.new(), 'bedrock_block');
  T('ordinary Bedrock Block projects show no ARG panels', () => {
    assertHidden(panelStates(), 'ordinary block');
    eq(argKeys(), [], 'ordinary block compile has no ARG fields');
    equal(actionState('arg_weaponry_open_ads_workspace').condition, false, 'ADS action hidden');
  });

  const argProject = await createProject(() => Formats[ARGWO.ARG_FORMAT_ID].new(), 'bedrock');
  await waitFor(() => Project === argProject && Project.name === 'arg_animated_model', 30000);
  T('ARG Animated Model keeps all ARG functionality', () => {
    equal(Project.arg_weaponry_project, true, 'persistent ARG marker');
    eq(argKeys().sort(), ['arg_weaponry_display', 'arg_weaponry_project'], 'ARG fields saved');
    const states = panelStates();
    assertShown(states, 'ARG model');
    equal(Modes.options.arg_ads.condition(), true, 'ARG ADS mode available');
    equal(actionState('arg_weaponry_open_panel').condition, true, 'ARG panel action available');
    equal(actionState('arg_weaponry_open_ads_workspace').condition, true, 'ARG ADS action available');
    equal(Modes.options.display.name, 'ARG Display', 'native Display tab is named ARG Display');
    equal(Modes.options.display.condition(), true, 'ARG Display tab is condition-visible on ARG Bedrock Entity projects');
    equal(Object.keys(Modes.options)[Object.keys(Modes.options).length - 1], 'display',
      'ARG Display is the last main-toolbar workspace');
    equal(ARGWO.runtime.displayEditor.isArgProject(Project), true, 'display editor is ARG-aware');
    return { meshCount: ARGWO.meshy.polygonMeshCount(Project), meshy: ARGWO.meshy.status(Project) };
  });

  const switchProject = async project => {
    project.select();
    await waitFor(() => Project === project, 30000);
    await waitFor(() => Panels[ids.main] && Condition(Panels[ids.main].condition) === ARGWO.argProject.isArgProject(project), 5000);
  };
  await A('switching between project types updates panels and leaves ordinary projects untouched', async () => {
    await switchProject(ordinaryEntity);
    assertHidden(panelStates(), 'ordinary entity after switch');
    eq(JSON.stringify(Project.display_settings || {}), ordinaryBefore.display, 'ordinary display settings unchanged');
    equal(Project.arg_weaponry_project, ordinaryBefore.marker, 'ordinary marker unchanged');
    equal(JSON.stringify(Project.arg_weaponry_display || {}), ordinaryBefore.displayData, 'ordinary display data unchanged');
    await switchProject(argProject);
    assertShown(panelStates(), 'ARG after switch');
    await switchProject(ordinaryBlock);
    assertHidden(panelStates(), 'ordinary block after switch');
    await switchProject(argProject);
    assertShown(panelStates(), 'ARG after second switch');
    return { children: true };
  });

  await A('ordinary Bedrock Display mode never receives ARG native synchronization', async () => {
    await switchProject(ordinaryEntity);
    Modes.options.display.select();
    await waitFor(() => Modes.id === 'display', 10000);
    equal(DisplayMode.display_base.rotation.order, 'XYZ', 'native rotation order untouched');
    equal(ARGWO.displayNativeSync.isInstalled(), false, 'no ARG observer on ordinary Display mode');
    Modes.options.edit.select();
    await waitFor(() => Modes.id === 'edit', 10000);
  });

  await A('ARG ADS opens only for the marked ARG project and closes cleanly', async () => {
    await switchProject(ordinaryEntity);
    equal(Modes.options.arg_ads.condition(), false, 'ADS mode unavailable on ordinary project');
    await switchProject(argProject);
    equal(Modes.options.arg_ads.condition(), true, 'ADS mode available on ARG project');
    Modes.options.arg_ads.select();
    assert(ARGWO.runtime.adsWorkspace.isActive(), 'ADS workspace active');
    equal(panelState(ids.ads).condition, true, 'ADS panel visible condition');
    Modes.options.edit.select();
    assert(!ARGWO.runtime.adsWorkspace.isActive(), 'ADS workspace left cleanly');
  });

  await A('saving the ARG Animated Model persists its identity marker', async () => {
    await switchProject(argProject);
    const raw = Codecs.project.compile({ raw: true, compressed: false });
    equal(raw.arg_weaponry_project, true, 'compiled marker');
    assert(raw.arg_weaponry_display && typeof raw.arg_weaponry_display === 'object', 'compiled display document');
    if (typeof Blockbench.writeFile === 'function') {
      Blockbench.writeFile(REOPEN_PATH, {
        content: Codecs.project.compile(),
        savetype: 'text'
      });
    }
    report.info.reopenPath = REOPEN_PATH;
    return { keys: Object.keys(raw).filter(key => key.includes('arg_weaponry')) };
  });

  await A('plugin disable/reload leaves ordinary projects untouched and ARG projects identified', async () => {
    await switchProject(ordinaryEntity);
    const before = {
      display: JSON.stringify(Project.display_settings || {}),
      marker: Project.arg_weaponry_project,
      displayData: JSON.stringify(Project.arg_weaponry_display || {})
    };
    plugin.toggleDisabled();
    await waitFor(() => !window.ARGWO.runtime.loaded, 15000);
    const staleVisible = [ids.main, ids.display, ids.ads].filter(id => Panels[id]
      && Panels[id].node && Panels[id].node.offsetParent);
    eq(staleVisible, [], 'no stale visible panels after unload');
    plugin.toggleDisabled();
    await waitFor(() => window.ARGWO.runtime.loaded, 30000);
    await switchProject(ordinaryEntity);
    assertHidden(panelStates(), 'ordinary after reload');
    eq(JSON.stringify(Project.display_settings || {}), before.display, 'ordinary display untouched by reload');
    equal(Project.arg_weaponry_project, before.marker, 'ordinary marker untouched by reload');
    equal(JSON.stringify(Project.arg_weaponry_display || {}), before.displayData, 'ordinary data untouched by reload');
    await switchProject(argProject);
    assertShown(panelStates(), 'ARG after reload');
    equal(Project.arg_weaponry_project, true, 'ARG marker survives reload');
    return { staleVisible: staleVisible.length };
  });

  if (meshyPlugin) {
    await A('a Meshy-enabled non-ARG project remains ARG-free while Meshy is active or disabled', async () => {
      await switchProject(ordinaryEntity);
      equal(ARGWO.meshy.active(), true, 'Meshy active before ordinary check');
      assertHidden(panelStates(), 'Meshy ordinary');
      eq(argKeys(), [], 'Meshy ordinary compile has no ARG fields');
      const ordinaryDisplay = JSON.stringify(Project.display_settings || {});
      meshyPlugin.toggleDisabled();
      await waitFor(() => !Formats.bedrock || Formats.bedrock.meshes !== true, 15000);
      equal(ARGWO.meshy.active(), false, 'Meshy disabled is detected');
      assertHidden(panelStates(), 'Meshy-disabled ordinary');
      eq(JSON.stringify(Project.display_settings || {}), ordinaryDisplay, 'ordinary display unchanged by Meshy disable');
      await switchProject(argProject);
      assertShown(panelStates(), 'ARG with Meshy disabled');
      equal(Project.arg_weaponry_project, true, 'ARG identity independent of Meshy');
      meshyPlugin.toggleDisabled();
      await waitFor(() => Formats.bedrock && Formats.bedrock.meshes === true, 15000);
      equal(ARGWO.meshy.active(), true, 'Meshy restored');
      assertShown(panelStates(), 'ARG with Meshy restored');
      return { meshyActive: ARGWO.meshy.active() };
    });
  } else {
    T('Meshy is optional for core ARG functionality', () => {
      equal(ARGWO.meshy.active(), false, 'Meshy absent/disabled detected');
      assertShown(panelStates(), 'ARG without Meshy');
      assert(ARGWO.meshy.guidance().includes('never toggles'), 'guidance explains ownership');
      return { meshy: ARGWO.meshy.status(argProject) };
    });
  }

  report.info.totals = {
    passed: report.tests.filter(entry => entry.ok).length,
    failed: report.tests.filter(entry => !entry.ok).length,
    total: report.tests.length
  };
  return report;
})()
