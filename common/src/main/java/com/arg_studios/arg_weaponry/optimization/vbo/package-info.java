/**
 * The experimental GPU path of the render optimization: large opaque weapon meshes kept on the GPU.
 *
 * <p>Off by default ({@code vbo_rendering.enabled} in the settings file). When on, a mesh that qualifies (see
 * {@link com.arg_studios.arg_weaponry.optimization.vbo.WeaponVbo}) is uploaded once, in bone-local space
 * ({@link com.arg_studios.arg_weaponry.optimization.vbo.VboVertexData}), and every frame only its pose is sent; the
 * vertex shader {@code arg_weaponry:core/weapon_vbo} applies it, and vanilla's own entity fragment shader colours it. The
 * draw happens inside vanilla's opaque phase through a feature renderer registered with each loader's official API
 * ({@link com.arg_studios.arg_weaponry.optimization.vbo.WeaponVboFeatureRenderer}).</p>
 *
 * <p>A weapon that is not animated (dropped, framed, shelved, held by another player) is baked whole and shared by every
 * identical copy ({@link com.arg_studios.arg_weaponry.optimization.vbo.StaticWeaponBatch}).</p>
 *
 * <p>No mixin is used. Any failure switches the path off for the session and the normal path takes over.</p>
 */
package com.arg_studios.arg_weaponry.optimization.vbo;
