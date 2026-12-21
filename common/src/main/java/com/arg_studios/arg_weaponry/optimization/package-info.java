/**
 * Render optimization, kept apart from every other feature of the mod.
 *
 * <h2>What lives here</h2>
 * <p>Everything this feature does is in this package, its {@code vbo} sub-package, the {@code optimization} package of each
 * loader module and one shader ({@code assets/arg_weaponry/shaders/core/weapon_vbo.vsh}). The rest of the mod knows about it
 * through these call sites, each marked {@code [render_optimization]}:</p>
 * <ul>
 *   <li>{@code client.render.MeshVertexWriter#submit} - asks {@link com.arg_studios.arg_weaponry.optimization.RenderOptimization}
 *   whether a mesh may be left out, whether it is drawn from the GPU, and lets it write the vertices when it can do so
 *   faster (three marked calls in that one method);</li>
 *   <li>{@code client.render.WeaponRenderer#submitStatic} - one try-with-resources block around its existing loop, so a
 *   static weapon can be baked and shared (see {@code vbo.StaticWeaponBatch});</li>
 *   <li>the Fabric client initializer and the NeoForge client setup - one {@code register()} call each, which loads the
 *   settings and registers the optional bridges.</li>
 * </ul>
 * <p>Deleting these folders, the shader and those lines restores the renderer exactly as it was.</p>
 *
 * <h2>Why nothing here can conflict with another renderer</h2>
 * <ul>
 *   <li>No mixin is used anywhere. With the default settings no vertex buffer, shader, render pipeline or render pass is
 *   created either: every weapon is still submitted through vanilla's {@code submitCustomGeometry} with the same render
 *   type, so Iris, Sodium and Distant Horizons see exactly the submits they saw before.</li>
 *   <li>The experimental GPU path ({@code vbo} package, off by default) only uses public and official APIs: the loaders'
 *   feature-renderer registration, vanilla's opaque submit phase, its per-draw uniform storage and its entity fragment
 *   shader. It steps aside while an Iris shader pack is in use, and only takes opaque meshes drawn with three explicitly
 *   listed vanilla pipelines.</li>
 *   <li>The faster vertex writing is Sodium's own public API ({@code VertexBufferWriter}), the same one Sodium uses for
 *   vanilla's entity models. It is only reached when Sodium is installed, only for the vanilla entity vertex format, and only
 *   when Sodium says the buffer supports it; anything else takes the unchanged vanilla path.</li>
 *   <li>The shadow-pass detail skip only asks Iris' public API whether its shadow pass is running. It never runs without Iris,
 *   and it never changes the main (visible) pass.</li>
 *   <li>Nothing here compiles against Sodium or Iris. Sodium's API is looked up by name, and the Iris check is a small class
 *   in each loader module; both are touched only after the loader has confirmed the mod is present, so a client without
 *   Sodium or Iris never resolves their classes, and no build file had to change.</li>
 *   <li>Any exception or linkage error switches the failing part off for the rest of the session, is logged once, and the
 *   frame continues on the vanilla path.</li>
 * </ul>
 *
 * <h2>Settings</h2>
 * <p>{@code config/arg_weaponry_render_optimization.json}, written with the defaults on first start. The JVM property
 * {@code -Darg_weaponry.render_optimization=false} turns the whole feature off without touching the file.</p>
 */
package com.arg_studios.arg_weaponry.optimization;
