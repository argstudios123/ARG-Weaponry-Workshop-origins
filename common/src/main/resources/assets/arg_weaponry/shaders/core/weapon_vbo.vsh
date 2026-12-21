#version 330
#extension GL_ARB_separate_shader_objects : require

// ARG Weaponry render optimization: the vertex stage of weapon meshes kept on the GPU.
//
// Identical to minecraft:core/entity.vsh except for where the per-vertex data comes from:
//  - Position and Normal are bone-local. The bone's pose is in TextureMat (written per draw by
//    WeaponVboFeatureRenderer) and is applied here instead of on the CPU, so the result is the same
//    camera-relative position and normal the vanilla path writes into its vertex buffer.
//  - Color, UV1 (overlay) and UV2 (light) are the same for every vertex of one draw, so they are not stored per
//    vertex: Color is opaque white, UV1 is OverlayTexture.NO_OVERLAY (0, 10), UV2 is in ModelOffset.xy.
// Every output matches entity.vsh location by location, so the stock core/entity fragment shader is used unchanged.

#if defined(PER_FACE_LIGHTING) || !defined(NO_CARDINAL_LIGHTING)
#include <minecraft:light.glsl>
#endif
#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>
#include <minecraft:sample_lightmap.glsl>

layout(location = 0) in vec3 Position;
layout(location = 1) in vec2 UV0;
layout(location = 2) in vec3 Normal;

#if !defined(NO_OVERLAY) && !defined(OIT_ALPHA_ONLY)
uniform sampler2D Sampler1;
#endif

#if !defined(EMISSIVE) && !defined(OIT_ALPHA_ONLY)
uniform sampler2D Sampler2;
#endif

layout(location = 0) out float sphericalVertexDistance;
layout(location = 1) out float cylindricalVertexDistance;

#ifdef PER_FACE_LIGHTING
layout(location = 2) out vec4 vertexPerFaceColorBack;
layout(location = 3) out vec4 vertexPerFaceColorFront;
#else
layout(location = 2) out vec4 vertexColor;
#endif

#ifndef EMISSIVE
layout(location = 4) out vec4 lightMapColor;
#endif

#ifndef NO_OVERLAY
layout(location = 5) out vec4 overlayColor;
#endif

layout(location = 6) out vec2 texCoord0;

void main() {
    // The bone's pose: PoseStack.Pose#pose() for the position, its inverse transpose for the normal - what
    // VertexConsumer#addVertex(Matrix4fc, ...) and #setNormal(PoseStack.Pose, ...) apply on the vanilla path.
    vec3 position = (TextureMat * vec4(Position, 1.0)).xyz;
    vec3 normal = transpose(inverse(mat3(TextureMat))) * Normal;
    float normalLength = length(normal);
    if (normalLength > 0.0) {
        normal /= normalLength;
    }
    vec4 color = vec4(1.0);

    gl_Position = ProjMat * ModelViewMat * vec4(position, 1.0);

    sphericalVertexDistance = fog_spherical_distance(position);
    cylindricalVertexDistance = fog_cylindrical_distance(position);

#ifdef PER_FACE_LIGHTING
    vec2 light = minecraft_compute_light(Light0_Direction, Light1_Direction, normal);
    vertexPerFaceColorBack = minecraft_mix_light_separate(-light, color);
    vertexPerFaceColorFront = minecraft_mix_light_separate(light, color);
#elif defined(NO_CARDINAL_LIGHTING)
    vertexColor = color;
#else
    vertexColor = minecraft_mix_light(Light0_Direction, Light1_Direction, normal, color);
#endif

#if !defined(EMISSIVE) && !defined(OIT_ALPHA_ONLY)
    lightMapColor = sample_lightmap(Sampler2, ivec2(ModelOffset.xy));
#endif

#if !defined(NO_OVERLAY) && !defined(OIT_ALPHA_ONLY)
    overlayColor = texelFetch(Sampler1, ivec2(0, 10), 0);
#endif

    texCoord0 = UV0;
}
