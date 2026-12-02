/*
 * Live Stage A verification: the ARG Animated Model New Tab entry.
 * Executed by tools/live-check.py --phase project.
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
  const openProject = path => new Promise((resolve, reject) => {
    const previous = window.Project;
    Blockbench.read([path], {}, files => {
      try { loadModelFile(files[0]); } catch (error) { return reject(error); }
      waitFor(() => window.Project && Project !== previous && Project.name, 60000)
        .then(resolve).catch(reject);
    });
  });

  const PLUGIN_PATH = __PLUGIN_PATH__;
  const PROJECT_PATH = __PROJECT_PATH__;
  const REOPEN_PATH = __REOPEN_PATH__;

  await waitFor(() => window.Plugin && typeof Plugin.register === 'function' && window.Plugins
    && window.Interface && Interface.Panels && Interface.Panels.animations
    && Interface.Panels.animations.inside_vue
    && typeof loadModelFile === 'function' && window.Blockbench, 60000);
  const plugin = new Plugin('arg_weaponry_workshop_origins', {});
  await plugin.loadFromFile({ path: PLUGIN_PATH, name: PLUGIN_PATH, content: '' }, false);
  await waitFor(() => window.ARGWO && ARGWO.runtime && ARGWO.runtime.loaded, 30000);
  report.info.version = ARGWO.VERSION;

  T('ARG Animated Model appears under Minecraft on the New Tab', () => {
    const format = Formats[ARGWO.ARG_FORMAT_ID];
    assert(format, 'format registered');
    eq(format.category, 'minecraft');
    eq(format.can_convert_to, false,
      'no conversion destination is offered before a source project is open');
    eq(format.show_on_start_screen, true);
    assert(format.name === 'ARG Animated Model', 'exact name');
    assert(String(format.icon).startsWith('data:image/svg'), 'ARG icon');
    assert(StartScreen.vue && StartScreen.vue.formats[ARGWO.ARG_FORMAT_ID], 'start screen sees it');
    const categories = StartScreen.vue.getFormatCategories();
    assert(Object.keys(categories).includes('minecraft'), 'minecraft category rendered');
    assert(categories.minecraft.entries.some(entry => entry.id === ARGWO.ARG_FORMAT_ID), 'entry in Minecraft');
    return { category: format.category, name: format.name };
  });

  await A('selecting the entry creates a genuine Bedrock Entity project', async () => {
    const created = Formats[ARGWO.ARG_FORMAT_ID].new();
    assert(created, 'create succeeded');
    await waitFor(() => window.Project && Format.id === 'bedrock', 30000);
    const result = {
      format: Format.id,
      sameFormat: Project.format === Formats.bedrock,
      formatName: Format.name,
      mode: Modes.id,
      property: Boolean(Project.arg_weaponry_display),
      groups: Group.all.map(group => group.name),
      geometryName: Project.geometry_name,
      textureMeshes: Boolean(Format.texture_meshes),
      animationMode: Boolean(Format.animation_mode),
      displayCodec: Boolean(Format.codec)
    };
    eq(result.format, 'bedrock');
    assert(result.sameFormat, 'uses the native Bedrock format instance');
    eq(result.mode, 'edit');
    assert(result.property, 'ARG display property initialized');
    eq(result.groups, [], 'no bones are generated');
    eq(result.geometryName, 'arg_weapon');
    assert(result.textureMeshes && result.animationMode && result.displayCodec, 'native Bedrock features preserved');
    report.info.created = result;
    return result;
  });

  T('the created project is detected by the existing ARG compatibility logic', () => {
    const current = ARGWO.runtime.snapshot();
    const analysis = current.analysis;
    eq(analysis.formatId, 'bedrock');
    assert(analysis.details.some(row => row[0] === 'Groups' || row[0] === 'Bones'), 'group count reported');
    return { id: analysis.id, warnings: analysis.warnings };
  });

  await A('normal Bedrock Entity creation remains unaffected', async () => {
    const previous = window.Project;
    const created = Formats.bedrock.new();
    assert(created, 'normal Bedrock create');
    await waitFor(() => window.Project && Project !== previous && Format.id === 'bedrock', 30000);
    const name = Project.name;
    const mode = Modes.id;
    eq(Format.id, 'bedrock');
    eq(mode, 'edit');
    assert(!Project.arg_weaponry_project, 'ordinary project has no ARG marker');
    const raw = Codecs.project.compile({ raw: true, compressed: false });
    const argFields = Object.keys(raw).filter(key => key.includes('arg_weaponry'));
    eq(argFields, [], 'ordinary project compile has no ARG fields');
    return { name, format: Format.id, mode, argFields };
  });

  await A('the created ARG project compiles with the ARG property and native Bedrock identity', async () => {
    const argProject = ModelProject.all.find(project => project.name === 'arg_animated_model');
    assert(argProject, 'ARG project still open');
    argProject.select();
    await waitFor(() => Project === argProject, 30000);
    const compiled = Codecs.project.compile();
    const parsed = JSON.parse(compiled);
    assert(parsed.arg_weaponry_display, 'compiled ARG display property');
    eq(parsed.arg_weaponry_project, true, 'compiled ARG marker');
    eq(parsed.meta.model_format, 'bedrock');
    const groups = parsed.groups || [];
    eq(groups, [], 'no generated bones are saved');
    Blockbench.writeFile(REOPEN_PATH, { content: compiled, savetype: 'text' });
    report.info.reopenPath = REOPEN_PATH;
    report.info.compiledBytes = compiled.length;
    return { bytes: compiled.length, groups: groups.length };
  });

  await A('an existing Bedrock project still opens with its geometry preserved', async () => {
    await openProject(PROJECT_PATH);
    eq(Format.id, 'bedrock');
    eq(Formats[ARGWO.ARG_FORMAT_ID].can_convert_to, true,
      'the native Convert Project destination is offered for an existing Bedrock project');
    const meshes = Project.elements.filter(element => element.type === 'mesh').length;
    const cubes = Project.elements.filter(element => element.type === 'cube').length;
    assert(Project.elements.length > 0, 'geometry is present');
    eq(meshes + cubes, Project.elements.length, 'every element is a cube or mesh');
    assert(Project.name, 'project identity intact');
    return { elements: Project.elements.length, meshes, cubes, groups: Group.all.length };
  });

  report.info.totals = {
    passed: report.tests.filter(entry => entry.ok).length,
    failed: report.tests.filter(entry => !entry.ok).length,
    total: report.tests.length
  };
  return report;
})()

