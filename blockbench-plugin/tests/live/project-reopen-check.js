/*
 * Live Stage A reopen verification: the .bbmodel written by project-check.js.
 * Executed by tools/live-check.py --phase project-reopen.
 */
(async () => {
  const report = { tests: [], info: {} };
  const T = (name, fn) => {
    try { report.tests.push({ name, ok: true, value: fn() }); }
    catch (error) { report.tests.push({ name, ok: false, error: String(error && error.stack || error) }); }
  };
  const assert = (c, m) => { if (!c) throw new Error(m || 'assert'); };
  const eq = (a, b, m) => { if (JSON.stringify(a) !== JSON.stringify(b)) throw new Error((m || 'differ') + ': ' + JSON.stringify(a) + ' != ' + JSON.stringify(b)); };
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

  const PLUGIN_PATH = __PLUGIN_PATH__;
  const PROJECT_PATH = __PROJECT_PATH__;

  await waitFor(() => window.Plugin && typeof Plugin.register === 'function' && window.Plugins
    && typeof loadModelFile === 'function' && window.Blockbench, 60000);
  const plugin = new Plugin('arg_weaponry_workshop_origins', {});
  await plugin.loadFromFile({ path: PLUGIN_PATH, name: PLUGIN_PATH, content: '' }, false);
  await waitFor(() => window.ARGWO && ARGWO.runtime && ARGWO.runtime.loaded, 30000);
  await new Promise((resolve, reject) => {
    Blockbench.read([PROJECT_PATH], {}, files => {
      try { loadModelFile(files[0]); } catch (error) { return reject(error); }
      waitFor(() => window.Project && Project.name, 60000).then(resolve).catch(reject);
    });
  });

  await waitFor(() => Project && Project.arg_weaponry_project === true, 15000);
  T('the saved ARG project reopens as a native Bedrock Entity project', () => {
    eq(Format.id, 'bedrock');
    assert(Project.format === Formats.bedrock, 'native Bedrock format');
    eq(Modes.id, 'edit');
    return { format: Format.id, mode: Modes.id };
  });

  T('the ARG display property and identity marker survive save/reopen', () => {
    assert(Project.arg_weaponry_display && typeof Project.arg_weaponry_display === 'object',
      'ARG display property restored');
    eq(Project.arg_weaponry_project, true, 'persistent ARG marker restored');
    eq(Group.all.map(group => group.name), [], 'no bones are generated on reopen');
    eq(Project.geometry_name, 'arg_weapon');
    return { property: true, groups: Group.all.map(group => group.name) };
  });

  T('the plugin still detects and edits the reopened ARG project', () => {
    const current = ARGWO.runtime.snapshot();
    eq(current.analysis.formatId, 'bedrock');
    assert(ARGWO.argProject.isArgProject(Project), 'ARG identity restored');
    assert(ARGWO.displayProjectProperty.isRegistered(), 'project property registered');
    assert(Condition(Panels[ARGWO.PANEL_ID].condition), 'ARG panel visible after reopen');
    return { id: current.analysis.id };
  });

  report.info.totals = {
    passed: report.tests.filter(entry => entry.ok).length,
    failed: report.tests.filter(entry => !entry.ok).length,
    total: report.tests.length
  };
  return report;
})()
