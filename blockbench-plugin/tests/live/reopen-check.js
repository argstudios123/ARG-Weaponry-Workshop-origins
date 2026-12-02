(async () => {
  'use strict';
  const report = { tests: [], info: {} };
  function T(name, fn) {
    try {
      const value = fn();
      report.tests.push({ name, ok: true, value: value === undefined ? null : value });
    } catch (error) {
      report.tests.push({ name, ok: false, error: String(error && error.stack || error) });
    }
  }
  function assert(condition, message) { if (!condition) throw new Error(message || 'Assertion failed'); }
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
      Blockbench.read([path], {}, files => {
        if (!files || !files.length) return reject(new Error('Blockbench could not read the project'));
        try {
          loadModelFile(files[0]);
        } catch (error) {
          return reject(error);
        }
        waitFor(() => window.Project && Project.name, 60000).then(resolve).catch(reject);
      });
    });
  }

  const PLUGIN_PATH = __PLUGIN_PATH__;
  const PROJECT_PATH = __PROJECT_PATH__;
  const SEVEN = ['thirdperson_righthand', 'thirdperson_lefthand', 'gui', 'ground', 'head', 'fixed', 'on_shelf'];

  await waitFor(() => window.Plugin && typeof Plugin.register === 'function'
    && window.Plugins && typeof loadModelFile === 'function'
    && window.Blockbench && typeof Blockbench.read === 'function', 60000);
  const plugin = new Plugin('arg_weaponry_workshop_origins', {});
  await plugin.loadFromFile({ path: PLUGIN_PATH, name: PLUGIN_PATH, content: '' }, false);
  await waitFor(() => window.ARGWO && ARGWO.runtime && ARGWO.runtime.loaded, 30000);
  await openProject(PROJECT_PATH);
  report.info.project = { name: Project.name, format: Format.id };
  report.info.counts = {
    elements: Project.elements.length,
    cubes: Project.elements.filter(element => element.type === 'cube').length,
    meshes: Project.elements.filter(element => element.type === 'mesh').length,
    groups: Group.all.length,
    textures: Texture.all.length
  };
  report.info.loadedArgDocument = Project.arg_weaponry_display || null;

  T('reopened .bbmodel keeps the ARG document', () => {
    const stored = Project.arg_weaponry_display;
    assert(stored && stored.display_views, 'ARG document restored');
    eq(stored.animations, 'arg_pack:weapons/assault_rifles/ak74m/ak74m');
    eq(stored.slot, 'arg_pack:gui/hud/slots/ak74m');
    eq(stored.display_views.gui.translation, [1.25, -1.75, 0]);
    eq(stored.display_views.gui.rotation, [-160.55, 25.38, 179.66]);
    eq(stored.display_views.head.scale, [0, 0, 0]);
    eq(Object.keys(stored.display_views).sort(), SEVEN.slice().sort());
  });

  T('reopened project keeps polygon mesh geometry', () => {
    eq(report.info.counts.meshes, 26);
    eq(report.info.counts.elements, 28);
    eq(report.info.counts.groups, 38);
  });

  const editor = ARGWO.runtime.displayEditor;

  T('plugin load hydrates native Display settings from the project document', () => {
    eq(Project.display_settings.gui.translation, [1.25, -1.75, 0]);
    eq(Project.display_settings.gui.rotation, [-160.55, 25.38, 179.66]);
    eq(Project.display_settings.head.scale, [0, 0, 0]);
    eq(Project.display_settings.on_shelf.rotation, [82.03, -43.72, 84.47]);
  });

  T('opening the native workspace shows the persisted ARG transform', () => {
    assert(editor.openWorkspace());
    assert(Modes.display === true);
    eq(DisplayMode.display_base.rotation.order, 'ZYX');
    document.querySelector('#display_bar label[for="gui"]').click();
    eq(DisplayMode.display_slot, 'gui');
    near(DisplayMode.display_base.position.x, 1.25);
    near(DisplayMode.display_base.position.y, -1.75);
    near(DisplayMode.display_base.scale.x, 0.3);
    eq(editor.config.display_views.gui.rotation, [-160.55, 25.38, 179.66]);
  });

  T('all seven ARG contexts survive the save and reopen cycle', () => {
    SEVEN.forEach(id => {
      assert(Project.display_settings[id], 'native slot ' + id);
      assert(editor.config.display_views[id], 'ARG context ' + id);
    });
  });

  report.info.totals = {
    passed: report.tests.filter(entry => entry.ok).length,
    failed: report.tests.filter(entry => !entry.ok).length,
    total: report.tests.length
  };
  return report;
})()
