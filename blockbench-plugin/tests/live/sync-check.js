/*
 * Live Blockbench verification: native Display synchronization, import/export, project storage,
 * geometry preservation and plugin disable/reload. Executed by tools/live-check.py.
 */
(async () => {
  'use strict';
  const report = { tests: [], info: {}, exportDocument: null };
  function T(name, fn) {
    try {
      const value = fn();
      report.tests.push({ name, ok: true, value: value === undefined ? null : value });
    } catch (error) {
      report.tests.push({ name, ok: false, error: String(error && error.stack || error) });
    }
  }
  function assert(condition, message) {
    if (!condition) throw new Error(message || 'Assertion failed');
  }
  function eq(actual, expected, message) {
    if (JSON.stringify(actual) !== JSON.stringify(expected)) {
      throw new Error((message || 'Values differ') + ': ' + JSON.stringify(actual) + ' != ' + JSON.stringify(expected));
    }
  }
  function near(actual, expected, message) {
    if (typeof actual !== 'number' || Math.abs(actual - expected) > 1e-6) {
      throw new Error((message || 'Number differs') + ': ' + actual + ' != ' + expected);
    }
  }
  function waitFor(predicate, timeout) {
    const limit = timeout || 90000;
    return new Promise((resolve, reject) => {
      const start = Date.now();
      const tick = () => {
        let value = false;
        try { value = predicate(); } catch (ignored) { value = false; }
        if (value) return resolve(value);
        if (Date.now() - start > limit) return reject(new Error('Timed out waiting for Blockbench state'));
        setTimeout(tick, 100);
      };
      tick();
    });
  }

  function openProject(path) {
    return new Promise((resolve, reject) => {
      const previous = window.Project;
      Blockbench.read([path], {}, files => {
        if (!files || !files.length) return reject(new Error('Blockbench could not read the project'));
        try {
          loadModelFile(files[0]);
        } catch (error) {
          return reject(error);
        }
        waitFor(() => window.Project && Project !== previous && Project.name, 60000)
          .then(resolve).catch(reject);
      });
    });
  }

  function hash(text) {
    let value = 5381;
    for (let index = 0; index < text.length; index++) {
      value = ((value << 5) + value + text.charCodeAt(index)) | 0;
    }
    return value >>> 0;
  }
  function geometrySnapshot() {
    const raw = Codecs.project.compile({ raw: true, compressed: false });
    delete raw.arg_weaponry_display;
    delete raw.arg_weaponry_project;
    delete raw.display;
    return JSON.stringify(raw);
  }

  const PLUGIN_PATH = __PLUGIN_PATH__;
  const DISPLAY_JSON = __DISPLAY_JSON__;
  const REOPEN_PATH = __REOPEN_PATH__;
  const PROJECT_PATH = __PROJECT_PATH__;
  const SEVEN = ['thirdperson_righthand', 'thirdperson_lefthand', 'gui', 'ground', 'head', 'fixed', 'on_shelf'];

  await waitFor(() => window.Plugin && typeof Plugin.register === 'function'
    && window.Plugins && window.Interface && Interface.Panels
    && Interface.Panels.animations && Interface.Panels.animations.inside_vue
    && typeof loadModelFile === 'function'
    && window.Blockbench && typeof Blockbench.read === 'function', 60000);
  const plugin = new Plugin('arg_weaponry_workshop_origins', {});
  await plugin.loadFromFile({ path: PLUGIN_PATH, name: PLUGIN_PATH, content: '' }, false);
  await waitFor(() => window.ARGWO && ARGWO.runtime && ARGWO.runtime.loaded, 30000);
  await openProject(PROJECT_PATH);
  report.info.project = { name: Project.name, format: Format.id, display_mode: Format.display_mode };
  report.info.counts = {
    elements: Project.elements.length,
    cubes: Project.elements.filter(element => element.type === 'cube').length,
    meshes: Project.elements.filter(element => element.type === 'mesh').length,
    groups: Group.all.length,
    textures: Texture.all.length,
    animations: Animation.all.length
  };
  await waitFor(() => Project && ARGWO.argProject && ARGWO.argProject.isArgProject(Project), 15000);
  await waitFor(() => Panels[ARGWO.PANEL_ID] && Condition(Panels[ARGWO.PANEL_ID].condition), 5000);
  T('an existing ARG weapon project is recognized and exposes only ARG panels', () => {
    assert(ARGWO.argProject.isArgProject(Project), 'legacy ARG identity recognized');
    assert(!ARGWO.argProject.isExplicitlyMarked(Project), 'opening does not mutate the legacy project');
    eq(Condition(Panels[ARGWO.PANEL_ID].condition), true, 'ARG Weaponry panel visible');
    eq(Condition(Panels[ARGWO.DISPLAY_PANEL_ID].condition), true, 'ARG Display panel visible');
    eq(Condition(Panels[ARGWO.ADS_PANEL_ID].condition), false, 'ADS panel waits for its mode');
  });

  const beforeGeometry = geometrySnapshot();
  report.info.geometryHashBefore = hash(beforeGeometry);

  report.info.plugin = {
    id: plugin.id,
    installed: plugin.installed,
    source: plugin.source,
    version: ARGWO.VERSION,
    runtimeLoaded: ARGWO.runtime.loaded
  };

  T('plugin loads through the Blockbench plugin loader', () => {
    assert(plugin.installed, 'plugin installed');
    assert(ARGWO.runtime.loaded, 'runtime loaded');
    eq(ARGWO.VERSION, '0.8.0');
  });

  T('project property, menu and panels are registered', () => {
    assert(ARGWO.displayProjectProperty.isRegistered(), 'property registered');
    assert(ModelProject.properties.arg_weaponry_display, 'ModelProject property');
    assert(Project.arg_weaponry_display, 'project has the ARG document');
    assert(Panels[ARGWO.PANEL_ID], 'compatibility panel');
    assert(Panels[ARGWO.DISPLAY_PANEL_ID], 'ARG Display panel');
    assert(MenuBar.menus[ARGWO.MENU_ID], 'ARG Weaponry menu');
  });

  T('the actual AK-74M project keeps its geometry counts', () => {
    eq(report.info.counts.meshes, 26, 'polygon mesh elements');
    eq(report.info.counts.elements, 28, 'elements');
    eq(report.info.counts.groups, 38, 'bones/groups');
  });

  report.info.availableNativeSlots = DisplayMode && DisplayMode.slots ? DisplayMode.slots.slice() : [];
  report.info.nativeSlotLabels = {};
  SEVEN.forEach(id => {
    report.info.nativeSlotLabels[id] = Boolean(document.querySelector('#display_bar label[for="' + id + '"]'));
  });

  const editor = ARGWO.runtime.displayEditor;
  const imported = editor.importJsonText(DISPLAY_JSON, 'ak74m.json');
  T('ARG display JSON import parses and preserves resources', () => {
    assert(imported.ok, imported.error || 'import ok');
    eq(editor.config.animations, 'arg_pack:weapons/assault_rifles/ak74m/ak74m');
    eq(editor.config.model, 'arg_pack:weapons/assault_rifles/ak74m/ak74m');
    eq(editor.config.texture, 'arg_pack:weapons/assault_rifles/ak74m/ak74m');
    eq(editor.config.slot, 'arg_pack:gui/hud/slots/ak74m');
  });

  T('import populates the corresponding native Display settings', () => {
    eq(Project.display_settings.gui.translation, [1.25, -1.75, 0]);
    eq(Project.display_settings.gui.rotation, [-160.55, 25.38, 179.66]);
    eq(Project.display_settings.gui.scale, [0.3, 0.3, 0.3]);
    eq(Project.display_settings.thirdperson_righthand.rotation, [0, 0, 0]);
    eq(Project.display_settings.thirdperson_righthand.translation, [0, -2.75, -2.5]);
    eq(Project.display_settings.head.scale, [0, 0, 0]);
    eq(Project.display_settings.on_shelf.rotation, [82.03, -43.72, 84.47]);
    eq(Project.display_settings.on_shelf.scale, [0.4, 0.4, 0.4]);
  });

  const opened = editor.openWorkspace();
  T('the native Display workspace opens for the Bedrock Entity project', () => {
    assert(opened, 'workspace opened');
    assert(Modes.display === true, 'Modes.display');
    eq(DisplayMode.display_slot, 'thirdperson_righthand');
    eq(DisplayMode.display_base.rotation.order, 'ZYX');
    assert(ARGWO.displayNativeSync.isInstalled(), 'observer installed');
  });

  T('native Display controls exist and expose the ARG contexts', () => {
    const inputs = document.querySelectorAll('#display_sliders input[type="range"]');
    report.info.nativeRangeInputs = inputs.length;
    assert(inputs.length >= 9, 'rotation, translation and scale sliders are rendered');
    const missing = SEVEN.filter(id => !document.querySelector('#display_bar label[for="' + id + '"]'));
    eq(missing, [], 'native context labels missing');
  });

  T('the native viewport represents the ARG values', () => {
    near(DisplayMode.display_base.position.y, -2.75, 'third-person Y translation');
    near(DisplayMode.display_base.position.z, -2.5, 'third-person Z translation');
    near(DisplayMode.display_base.scale.x, 0.3, 'third-person scale');
  });



  T('the native Display matrix equals the ARG matrix for multi-axis rotation', () => {
    const slot = Project.display_settings.thirdperson_righthand;
    slot.translation = [1.25, -2.75, -0.5];
    slot.rotation = [10, 20, 30];
    slot.scale = [0.3, 0.4, 0.5];
    slot.mirror = [false, false, false];
    DisplayMode.display_slot = 'thirdperson_righthand';
    DisplayMode.updateDisplayBase();
    DisplayMode.display_base.updateMatrixWorld(true);
    const native = DisplayMode.display_base.matrix.elements.slice();
    const expected = ARGWO.displayTransform.composeForViewport({
      translation: [1.25, -2.75, -0.5], rotation: [10, 20, 30], scale: [0.3, 0.4, 0.5]
    });
    for (let index = 0; index < 16; index++) near(native[index], expected[index], 'native element ' + index);
  });

  T('a real native slider input updates the ARG document', () => {
    const slider = document.querySelector('#display_sliders input[type="range"]');
    assert(slider, 'native range slider');
    slider.value = '5';
    slider.dispatchEvent(new Event('input', { bubbles: true }));
    const entry = editor.config.display_views.thirdperson_righthand;
    assert(entry, 'ARG entry present');
    assert(Array.isArray(entry.rotation), 'rotation materialized by the native edit');
    near(entry.rotation[0], 5, 'rotation X from the native slider');
  });

  T('native context switching synchronizes only the newly selected context', () => {
    const rightBefore = JSON.stringify(editor.config.display_views.thirdperson_righthand);
    const label = document.querySelector('#display_bar label[for="gui"]');
    assert(label, 'native gui label');
    label.click();
    eq(DisplayMode.display_slot, 'gui');
    eq(editor.selectedContext, 'gui');
    Project.display_settings.gui.translation[1] = -6;
    DisplayMode.updateDisplayBase();
    eq(editor.config.display_views.gui.translation, [1.25, -6, 0]);
    eq(JSON.stringify(editor.config.display_views.thirdperson_righthand), rightBefore,
      'third person untouched by the gui edit');
  });

  SEVEN.forEach((id, index) => {
    T('native context ' + id + ' maps to the same ARG context', () => {
      const label = document.querySelector('#display_bar label[for="' + id + '"]');
      assert(label, 'native label for ' + id);
      label.click();
      eq(DisplayMode.display_slot, id);
      eq(editor.selectedContext, id);
      const slot = Project.display_settings[id];
      assert(slot, 'native slot for ' + id);
      slot.translation[0] = index + 11;
      DisplayMode.updateDisplayBase();
      eq(editor.config.display_views[id].translation[0], index + 11);
    });
  });

  T('left-hand ARG values stay authored while the native scene mirrors them', () => {
    document.querySelector('#display_bar label[for="thirdperson_lefthand"]').click();
    eq(DisplayMode.display_slot, 'thirdperson_lefthand');
    const slot = Project.display_settings.thirdperson_lefthand;
    slot.translation = [3, 4, 5];
    slot.rotation = [10, 20, 30];
    slot.scale = [0.5, 0.6, 0.7];
    slot.mirror = [false, false, false];
    DisplayMode.updateDisplayBase();
    eq(editor.config.display_views.thirdperson_lefthand.translation, [3, 4, 5]);
    eq(editor.config.display_views.thirdperson_lefthand.rotation, [10, 20, 30]);
    eq(editor.config.display_views.thirdperson_lefthand.scale, [0.5, 0.6, 0.7]);
    near(DisplayMode.display_base.position.x, -3, 'native view mirrors X translation');
    near(DisplayMode.display_base.rotation.x, 10 * Math.PI / 180, 'X rotation unchanged');
    near(DisplayMode.display_base.rotation.y, -20 * Math.PI / 180, 'Y rotation mirrored');
    near(DisplayMode.display_base.rotation.z, -30 * Math.PI / 180, 'Z rotation mirrored');
    DisplayMode.display_base.updateMatrixWorld(true);
    const native = DisplayMode.display_base.matrix.elements.slice();
    const view = ARGWO.displayTransform;
    const argMatrix = view.composeForViewport({
      translation: [3, 4, 5], rotation: [10, 20, 30], scale: [0.5, 0.6, 0.7]
    });
    const mirror = [-1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1];
    const expected = view.multiply(view.multiply(mirror, argMatrix), mirror);
    for (let index = 0; index < 16; index++) near(native[index], expected[index], 'left-hand element ' + index);
  });

  T('zero scale stays zero in the ARG document and export', () => {
    document.querySelector('#display_bar label[for="head"]').click();
    const head = Project.display_settings.head;
    head.scale = [0, 0, 0];
    head.mirror = [false, false, false];
    DisplayMode.updateDisplayBase();
    eq(editor.config.display_views.head.scale, [0, 0, 0]);
    eq(ARGWO.displayConfig.exportDocument(editor.config).display_views.head.scale, [0, 0, 0]);
    near(DisplayMode.display_base.scale.x, 0.001, 'Blockbench draws zero at its 0.001 fallback');
  });

  editor.importJsonText(DISPLAY_JSON, 'ak74m.json');
  T('omitted transform properties remain omitted', () => {
    const doc = ARGWO.displayConfig.exportDocument(editor.config);
    eq(Object.keys(doc.display_views.thirdperson_righthand).sort(), ['scale', 'translation']);
    eq(Object.keys(doc.display_views.ground), ['scale']);
    eq(Object.keys(doc.display_views.on_shelf).sort(), ['rotation', 'scale']);
    eq(Object.keys(doc.display_views.head), ['scale']);
    eq(Object.keys(doc.display_views.fixed).sort(), ['rotation', 'scale', 'translation']);
  });

  T('export produces canonical ARG JSON for exactly seven contexts', () => {
    const doc = JSON.parse(editor.exportText());
    report.exportDocument = doc;
    eq(Object.keys(doc), ['animations', 'model', 'texture', 'slot', 'display_views']);
    eq(Object.keys(doc.display_views).sort(), SEVEN.slice().sort());
    const text = JSON.stringify(doc);
    assert(!text.includes('rotation_pivot'), 'no rotation_pivot');
    assert(!text.includes('scale_pivot'), 'no scale_pivot');
    assert(!text.includes('mirror'), 'no mirror');
    assert(!text.includes('firstperson') && !text.includes('embedded'), 'no Blockbench-only contexts');
  });

  T('the project property carries the ARG document', () => {
    const stored = Project.arg_weaponry_display;
    assert(stored && stored.display_views, 'ARG document stored');
    eq(stored.animations, 'arg_pack:weapons/assault_rifles/ak74m/ak74m');
    eq(stored.slot, 'arg_pack:gui/hud/slots/ak74m');
  });

  T('Codecs.project.compile keeps the ARG document and writes a reopenable project', () => {
    const compiled = Codecs.project.compile();
    const parsed = JSON.parse(compiled);
    assert(parsed.arg_weaponry_display, 'compiled project has arg_weaponry_display');
    assert(parsed.arg_weaponry_display.display_views.gui, 'compiled display views');
    Blockbench.writeFile(REOPEN_PATH, { content: compiled, savetype: 'text' });
    report.info.reopenPath = REOPEN_PATH;
    report.info.compiledBytes = compiled.length;
  });

  T('disabling the plugin keeps project storage and restores native state', () => {
    plugin.toggleDisabled();
    assert(ModelProject.properties.arg_weaponry_display, 'property still registered');
    assert(Project.arg_weaponry_display, 'project ARG data kept');
    assert(!ARGWO.displayNativeSync.isInstalled(), 'observer removed');
    eq(DisplayMode.display_base.rotation.order, 'XYZ', 'native rotation order restored');
    assert(!Panels[ARGWO.PANEL_ID], 'compatibility panel removed');
    assert(!Panels[ARGWO.DISPLAY_PANEL_ID], 'ARG Display panel removed');
    assert(!MenuBar.menus[ARGWO.MENU_ID], 'menu removed');
  });

  T('re-enabling the plugin restores one UI and keeps the ARG document', () => {
    plugin.toggleDisabled();
    assert(ARGWO.runtime.loaded, 'runtime reloaded');
    assert(Panels[ARGWO.PANEL_ID], 'compatibility panel restored');
    assert(Panels[ARGWO.DISPLAY_PANEL_ID], 'ARG Display panel restored');
    assert(MenuBar.menus[ARGWO.MENU_ID], 'menu restored');
    assert(ModelProject.properties.arg_weaponry_display, 'property still registered');
    eq(Project.arg_weaponry_display.display_views.gui.translation, [1.25, -1.75, 0]);
  });

  const afterGeometry = geometrySnapshot();
  report.info.geometryHashAfter = hash(afterGeometry);
  report.info.geometryLengths = { before: beforeGeometry.length, after: afterGeometry.length };
  T('geometry, bones, textures and animations are unchanged', () => {
    eq(report.info.geometryHashAfter, report.info.geometryHashBefore);
  });

  report.info.totals = {
    passed: report.tests.filter(entry => entry.ok).length,
    failed: report.tests.filter(entry => !entry.ok).length,
    total: report.tests.length
  };
  return report;
})()

