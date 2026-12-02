/*
 * Explicit conversion of an existing Blockbench project into an ARG Animated Model.
 *
 * An ARG Animated Model is not a second model format: it is a genuine Bedrock Entity project that
 * carries the persistent ARG project marker and the project-scoped ARG display document. A Bedrock
 * Entity source is marked in place (nothing else changes). Bedrock Block, legacy Bedrock Entity and
 * Generic Model sources are migrated through Blockbench's own native Bedrock Entity conversion, then
 * marked; that keeps cubes, polygon meshes, bones, UVs, textures and animations in the normal
 * Blockbench project representation.
 *
 * Generic Model polygon meshes are only safe to migrate when Meshy is active: Blockbench's native
 * formula conversion removes Mesh elements when the target Bedrock format has Format.meshes = false.
 * That case is reported and blocked instead of silently discarding geometry. ARG itself never sets
 * Format.meshes, never edits Mesh elements and never implements a replacement Meshy renderer.
 */
(function (global) {
    'use strict';

    const ARGWO = global.ARGWO = global.ARGWO || {};

    const READY = Object.freeze({
        label: 'Bedrock Entity Model',
        supported: true,
        formatChange: false,
        note: 'Already a Bedrock Entity project. Conversion only adds the ARG project marker and the project display document.'
    });

    const FORMATS = Object.freeze({
        bedrock: READY,
        bedrock_old: Object.freeze({
            label: 'Bedrock Entity Model (legacy codec)',
            supported: true,
            formatChange: true,
            note: 'Migrated to the current Bedrock Entity format by Blockbench itself.'
        }),
        bedrock_block: Object.freeze({
            label: 'Bedrock Block Model',
            supported: true,
            formatChange: true,
            note: 'Migrated to Bedrock Entity by Blockbench; cubes, meshes, bones, UVs and textures are preserved.'
        }),
        free: Object.freeze({
            label: 'Generic Model',
            supported: true,
            formatChange: true,
            note: 'Migrated to Bedrock Entity by Blockbench. Cubes and meshes are preserved when representable; Meshy must be active for Generic Model polygon meshes.'
        }),
        java_block: Object.freeze({
            label: 'Java Block/Item Model',
            supported: false,
            formatChange: true,
            limitation: 'Java block/item models use a different coordinate space, codec and display block. They cannot be preserved by an ARG conversion; use Blockbench\'s Convert Project dialog first.'
        })
    });

    const UNKNOWN = Object.freeze({
        label: 'Unsupported format',
        supported: false,
        formatChange: true,
        limitation: 'Only Bedrock Entity, Bedrock Block, legacy Bedrock Entity and Generic Model projects can be converted without losing data.'
    });

    /** Source formats that can be migrated to Bedrock Entity without an ARG-owned codec. */
    const SUPPORTED_SOURCES = Object.freeze(['bedrock', 'bedrock_old', 'bedrock_block', 'free']);

    /** Element types ARG's Java Bedrock loader renders as weapon geometry. */
    const SUPPORTED_GEOMETRY_TYPES = Object.freeze(['cube', 'mesh']);

    /**
     * Editor-only/plugin metadata elements. These are not weapon geometry and must never be
     * rejected as unsupported geometry or sent to the Minecraft geometry export.
     * `camera` is created by the Cameras plugin (id `cameras`) and carries position, rotation, FOV,
     * aspect ratio, visibility, preview linking and camera-animator data.
     */
    const EDITOR_ONLY_ELEMENT_TYPES = Object.freeze(['camera', 'locator', 'null_object', 'bounding_box']);

    /** Known geometry-like element types that ARG's Bedrock loader cannot render. */
    const UNSUPPORTED_GEOMETRY_TYPES = Object.freeze(['spline', 'billboard', 'armature', 'texture_mesh', 'generated_item_mesh']);

    /** Element types ARG can retain safely in a converted project. */
    const SUPPORTED_ELEMENT_TYPES = Object.freeze([
        ...SUPPORTED_GEOMETRY_TYPES,
        ...EDITOR_ONLY_ELEMENT_TYPES
    ]);

    function isObject(value) {
        return value !== null && typeof value === 'object' && !Array.isArray(value);
    }

    function isPluginInstalled(id) {
        const registry = global.Plugins;
        const plugins = registry && Array.isArray(registry.all) ? registry.all : [];
        return plugins.some(plugin => plugin && plugin.id === id);
    }

    function formatIdOf(project, format) {
        const source = format || (global.Format) || (project && project.format) || null;
        return source && typeof source.id === 'string' ? source.id : '';
    }

    function formatInfo(formatId) {
        return FORMATS[formatId] || UNKNOWN;
    }

    /**
     * Counts the authoring data that a conversion must preserve. Reads Blockbench globals only; every
     * lookup is optional so this module can be used in tests without a running Blockbench.
     */
    function countProject(project) {
        const groups = typeof global.Group !== 'undefined' && Array.isArray(global.Group.all) ? global.Group.all : [];
        const animations = typeof global.Animation !== 'undefined' && Array.isArray(global.Animation.all)
            ? global.Animation.all : [];
        const textures = typeof global.Texture !== 'undefined' && Array.isArray(global.Texture.all) ? global.Texture.all : [];
        const elements = typeof global.Outliner !== 'undefined' && Array.isArray(global.Outliner.elements)
            ? global.Outliner.elements : [];
        const owned = entry => !project || !entry || !entry.project || entry.project === project;
        return {
            bones: groups.filter(owned).length,
            animations: animations.filter(owned).length,
            textures: textures.filter(owned).length,
            elements: elements.filter(owned).length
        };
    }


    /**
     * Counts and reports Meshy-dependent polygon mesh data.
     *
     * <p>Meshy marks the native Bedrock formats with {@code meshes = true} and installs the
     * {@code poly_mesh} codec hooks. ARG never toggles that flag and never edits or removes mesh
     * elements; a Bedrock project that uses Meshy can therefore be marked as an ARG project even
     * when Meshy is unavailable, but polygon mesh display/authoring/export cannot be guaranteed
     * without the Meshy plugin.</p>
     *
     * @param {object} project the active project
     * @returns {{required: boolean, active: boolean, meshCount: number, warning: (string|null)}}
     */
    function meshyInfo(project) {
        const meshy = ARGWO.meshy;
        const meshCount = meshy && typeof meshy.polygonMeshCount === 'function'
            ? meshy.polygonMeshCount(project) : 0;
        const active = Boolean(meshy && typeof meshy.active === 'function' && meshy.active());
        const required = meshCount > 0;
        let warning = null;
        if (required && !active) {
            warning = 'This project contains ' + meshCount + ' polygon mesh' + (meshCount === 1 ? '' : 'es')
                + ' that depend on Meshy. The meshy plugin (id "meshy") is not installed or not enabled. '
                + 'ARG preserves the mesh data and does not delete or flatten it, but polygon mesh display, '
                + 'authoring and Bedrock poly_mesh export need Meshy.';
        }
        return { required, active, meshCount, warning };
    }

    /**
     * Counts the geometry that has to survive a format migration, and the element types the target
     * Bedrock Entity codec cannot represent. Bone-level mixing is reported separately because the ARG
     * Java parser supports cubes and poly meshes on the same bone as well as in separate bones.
     *
     * @param {object} project the active project
     * @returns {{cubes: number, meshes: number, mixed: boolean, byType: object, unsupportedTypes: string[], bonesWithBoth: number}}
     */
    function geometryInfo(project) {
        const elements = project && Array.isArray(project.elements) ? project.elements : [];
        const byType = {};
        for (const element of elements) {
            const type = element && typeof element.type === 'string' ? element.type : 'unknown';
            byType[type] = (byType[type] || 0) + 1;
        }
        const cubes = byType.cube || 0;
        const meshes = byType.mesh || 0;
        const cameras = elements.filter(element => element && element.type === 'camera');
        const unsupportedTypes = Object.keys(byType).filter(type => UNSUPPORTED_GEOMETRY_TYPES.includes(type));
        const unknownTypes = Object.keys(byType).filter(type => !SUPPORTED_ELEMENT_TYPES.includes(type)
            && !UNSUPPORTED_GEOMETRY_TYPES.includes(type));
        let bonesWithBoth = 0;
        const groups = global.Group && Array.isArray(global.Group.all) ? global.Group.all : [];
        for (const group of groups) {
            if (!group || !Array.isArray(group.children)) continue;
            let hasCube = false;
            let hasMesh = false;
            for (const child of group.children) {
                if (!child || !child.type) continue;
                hasCube = hasCube || child.type === 'cube';
                hasMesh = hasMesh || child.type === 'mesh';
            }
            if (hasCube && hasMesh) bonesWithBoth++;
        }
        if (global.ArmatureBone && Array.isArray(global.ArmatureBone.all) && global.ArmatureBone.all.length) {
            unsupportedTypes.push('armature_bone');
        }
        return {
            cubes,
            meshes,
            mixed: cubes > 0 && meshes > 0,
            byType,
            unsupportedTypes,
            unknownTypes,
            editorOnlyTypes: Object.keys(byType).filter(type => EDITOR_ONLY_ELEMENT_TYPES.includes(type)),
            cameras: cameras.map(camera => ({
                uuid: camera.uuid,
                name: camera.name,
                parent: camera.parent && camera.parent.name || null
            })),
            bonesWithBoth
        };
    }

    /**
     * Per-texture properties that Blockbench's Bedrock Entity migration can normalise away. A texture
     * whose UV size differs from its pixel size is rescaled; a non-repeat wrap mode has no Bedrock
     * geometry equivalent. Both are reported rather than silently changed.
     *
     * @returns {{customUvSize: number, customWrapMode: number}}
     */
    function textureFeatureInfo() {
        const textures = global.Texture && Array.isArray(global.Texture.all) ? global.Texture.all : [];
        let customUvSize = 0;
        let customWrapMode = 0;
        for (const texture of textures) {
            if (!texture) continue;
            const width = Number(texture.width);
            const height = Number(texture.height);
            const uvWidth = Number(texture.uv_width);
            const uvHeight = Number(texture.uv_height);
            if (Number.isFinite(width) && Number.isFinite(height)
                && Number.isFinite(uvWidth) && Number.isFinite(uvHeight)
                && (uvWidth !== width || uvHeight !== height)) {
                customUvSize++;
            }
            if (typeof texture.wrap_mode === 'string' && texture.wrap_mode && texture.wrap_mode !== 'repeat') {
                customWrapMode++;
            }
        }
        return { count: textures.length, customUvSize, customWrapMode };
    }

    /**
     * Returns the single texture/metadata block used by the atlas-aware conversion, or null when the
     * project has zero or multiple textures. Texture Stitcher leaves one atlas texture with a UV size
     * that can differ from its pixel dimensions; this snapshot is the source of truth for the
     * pre-migration UV-space normalisation.
     *
     * @param {object} project the active project
     * @returns {object|null}
     */
    function singleTextureInfo(project) {
        const textures = global.Texture && Array.isArray(global.Texture.all) ? global.Texture.all : [];
        if (textures.length !== 1 || !textures[0]) return null;
        const texture = textures[0];
        const format = global.Format || (project && project.format) || null;
        const perTextureUv = Boolean(format && format.per_texture_uv_size);
        const imageWidth = Number(texture.width) || 0;
        const imageHeight = Number(texture.height) || 0;
        const uvWidth = Number(perTextureUv ? texture.uv_width : (project && project.texture_width)) || 0;
        const uvHeight = Number(perTextureUv ? texture.uv_height : (project && project.texture_height)) || 0;
        return {
            texture,
            name: texture.name,
            uuid: texture.uuid,
            imageWidth,
            imageHeight,
            uvWidth,
            uvHeight,
            perTextureUv,
            rawUvWidth: Number(texture.uv_width) || 0,
            rawUvHeight: Number(texture.uv_height) || 0,
            frameCount: Number(texture.frameCount) || 1,
            wrapMode: texture.wrap_mode || '',
            uvSizeMismatch: uvWidth !== imageWidth || uvHeight !== imageHeight
        };
    }

    /**
     * Finds the maximum authored UV coordinate in cubes and meshes. This distinguishes a valid
     * 16-unit Bedrock UV space from a damaged/desynchronised project whose UVs were authored in a
     * 1026-unit atlas space but whose Project.texture_width was reset to 16.
     *
     * @param {object} project the active project
     * @returns {{maxU: number, maxV: number}}
     */
    function uvExtentInfo(project) {
        let maxU = 0;
        let maxV = 0;
        const elements = project && Array.isArray(project.elements) ? project.elements : [];
        for (const element of elements) {
            if (!element) continue;
            if (element.type === 'cube') {
                if (element.box_uv && Array.isArray(element.uv_offset)) {
                    maxU = Math.max(maxU, Number(element.uv_offset[0]) || 0);
                    maxV = Math.max(maxV, Number(element.uv_offset[1]) || 0);
                }
                for (const face of Object.values(element.faces || {})) {
                    const uv = face && face.uv;
                    if (Array.isArray(uv) && uv.length >= 4) {
                        maxU = Math.max(maxU, Number(uv[0]) || 0, Number(uv[2]) || 0);
                        maxV = Math.max(maxV, Number(uv[1]) || 0, Number(uv[3]) || 0);
                    }
                }
            } else if (element.type === 'mesh') {
                for (const face of Object.values(element.faces || {})) {
                    for (const uv of Object.values((face && face.uv) || {})) {
                        if (Array.isArray(uv) && uv.length >= 2) {
                            maxU = Math.max(maxU, Number(uv[0]) || 0);
                            maxV = Math.max(maxV, Number(uv[1]) || 0);
                        }
                    }
                }
            }
        }
        return { maxU, maxV };
    }

    /**
     * Normalises the texture/UV coordinate space before a format migration. Texture Stitcher can
     * produce an atlas whose UV space differs from its pixel dimensions. Bedrock Entity has no
     * per-texture UV size, so the project UV resolution must be made authoritative and, when the
     * atlas image differs from that space, all cube and mesh UVs are scaled with Blockbench's own
     * UVSizeUtil. The texture pixels themselves are never regenerated or overwritten.
     *
     * @param {object} project the active project
     * @returns {object|null} details for the report, or null when there is no single texture
     */
    function normalizeTextureSpace(project) {
        const info = singleTextureInfo(project);
        if (!info) return null;
        const result = {
            name: info.name,
            uuid: info.uuid,
            beforeProject: [Number(project.texture_width) || 0, Number(project.texture_height) || 0],
            beforeUv: [info.uvWidth, info.uvHeight],
            image: [info.imageWidth, info.imageHeight],
            scaled: false,
            repaired: false,
            warning: null
        };
        const projectWidth = Number(project.texture_width) || 0;
        const projectHeight = Number(project.texture_height) || 0;
        const extent = uvExtentInfo(project);
        if (projectWidth > 0 && projectHeight > 0
            && (extent.maxU > projectWidth + 1e-6 || extent.maxV > projectHeight + 1e-6)) {
            const choose = (extentValue, current, candidates) => {
                const valid = candidates.filter(value => Number.isFinite(value) && value > 0
                    && value >= extentValue - 1e-6);
                if (valid.length) return Math.min(...valid);
                const larger = candidates.filter(value => Number.isFinite(value) && value > current);
                return larger.length ? Math.max(...larger) : current;
            };
            const targetWidth = choose(extent.maxU, projectWidth, [info.rawUvWidth, info.imageWidth]);
            const targetHeight = choose(extent.maxV, projectHeight, [info.rawUvHeight, info.imageHeight]);
            if (targetWidth > projectWidth || targetHeight > projectHeight) {
                project.texture_width = targetWidth;
                project.texture_height = targetHeight;
                result.repaired = true;
                result.afterProject = [targetWidth, targetHeight];
                result.afterUv = [info.rawUvWidth, info.rawUvHeight];
                return result;
            }
        }
        if (!info.perTextureUv) {
            // Bedrock Block/legacy Bedrock already use Project.texture_width/height as their UV
            // space. Do not rescale UVs that were authored in that space.
            result.afterProject = result.beforeProject;
            return result;
        }
        if (info.frameCount > 1) {
            // Vertical animation frames make a blind UV rescale unsafe. Keep the authored UV space
            // and report the atlas resolution instead of approximating it.
            if (info.uvSizeMismatch) {
                result.warning = 'Texture "' + info.name + '" is animated and its UV space differs from '
                    + 'its image size; the UV space was preserved but not rescaled. Verify animated UVs '
                    + 'after conversion.';
            }
            if (info.uvWidth > 0 && info.uvHeight > 0
                && (!projectWidth || !projectHeight
                    || extent.maxU > projectWidth + 1e-6 || extent.maxV > projectHeight + 1e-6)) {
                project.texture_width = info.uvWidth;
                project.texture_height = info.uvHeight;
            }
            result.afterProject = [Number(project.texture_width) || 0, Number(project.texture_height) || 0];
            return result;
        }
        const uvFitsTextureSpace = extent.maxU <= info.uvWidth + 1e-6
            && extent.maxV <= info.uvHeight + 1e-6;
        if (info.uvSizeMismatch && uvFitsTextureSpace && global.UVSizeUtil
            && typeof global.UVSizeUtil.adjustProjectResolution === 'function'
            && info.imageWidth > 0 && info.imageHeight > 0 && info.uvWidth > 0 && info.uvHeight > 0) {
            global.UVSizeUtil.adjustProjectResolution(info.imageWidth, info.imageHeight, true);
            result.scaled = true;
            result.afterProject = [info.imageWidth, info.imageHeight];
            result.afterUv = [info.imageWidth, info.imageHeight];
            return result;
        }
        if ((!projectWidth || !projectHeight) && info.uvWidth > 0 && info.uvHeight > 0) {
            project.texture_width = info.uvWidth;
            project.texture_height = info.uvHeight;
        }
        result.afterProject = [Number(project.texture_width) || 0, Number(project.texture_height) || 0];
        result.afterUv = [info.uvWidth, info.uvHeight];
        return result;
    }

    function cloneSerializable(value) {
        try {
            return JSON.parse(JSON.stringify(value));
        } catch (ignored) {
            return value;
        }
    }

    /**
     * Captures the authoring data that a format migration must not alter: cube/mesh geometry and
     * UVs, editor-only elements (notably Cameras), texture metadata and unknown root properties.
     * This is intentionally a snapshot/restore guard around Blockbench's native migration, not a
     * replacement codec.
     *
     * @param {object} project the active project
     * @returns {object} the invariant snapshot
     */
    function captureInvariants(project) {
        const elements = project && Array.isArray(project.elements) ? project.elements : [];
        const snapshots = [];
        for (const element of elements) {
            if (!element || typeof element !== 'object') continue;
            if (!element.type) continue;
            if (typeof element.getSaveCopy !== 'function') continue;
            snapshots.push({
                uuid: element.uuid,
                type: element.type,
                data: cloneSerializable(element.getSaveCopy())
            });
        }
        const textures = (global.Texture && Array.isArray(global.Texture.all) ? global.Texture.all : [])
            .map(texture => ({
                uuid: texture.uuid,
                name: texture.name,
                width: Number(texture.width) || 0,
                height: Number(texture.height) || 0,
                uv_width: Number(texture.uv_width) || 0,
                uv_height: Number(texture.uv_height) || 0,
                frameCount: Number(texture.frameCount) || 1,
                wrap_mode: texture.wrap_mode || '',
                source: texture.source || ''
            }));
        const animations = (global.Animation && Array.isArray(global.Animation.all) ? global.Animation.all : [])
            .map(animation => ({
                uuid: animation.uuid,
                name: animation.name,
                animators: Object.keys(animation.animators || {})
            }));
        return {
            elements: snapshots,
            textures,
            animations,
            textureWidth: Number(project.texture_width) || 0,
            textureHeight: Number(project.texture_height) || 0,
            rootFields: cloneSerializable(project.unhandled_root_fields || {}),
            name: project.name || '',
            geometryName: project.geometry_name || ''
        };
    }


    /**
     * Restores the invariant authoring data after the native format migration. Any element or
     * texture that the native conversion removed is reported rather than silently ignored.
     *
     * @param {object} project the active project
     * @param {object} snapshot the result of captureInvariants()
     * @returns {object} restoration report
     */
    function restoreInvariants(project, snapshot) {
        const report = {
            restoredElements: 0,
            missingElements: [],
            restoredCameras: 0,
            missingCameras: [],
            restoredTextures: 0,
            changedTextures: [],
            restoredAnimations: 0,
            missingAnimations: []
        };
        if (!project || !snapshot) return report;
        const elements = Array.isArray(project.elements) ? project.elements : [];
        const byUuid = new Map(elements.filter(element => element && element.uuid)
            .map(element => [element.uuid, element]));
        for (const entry of snapshot.elements) {
            const element = byUuid.get(entry.uuid);
            if (!element) {
                if (entry.type === 'camera') report.missingCameras.push(entry.uuid);
                else report.missingElements.push({ uuid: entry.uuid, type: entry.type });
                continue;
            }
            try {
                if (typeof element.extend === 'function') element.extend(cloneSerializable(entry.data));
                else Object.assign(element, cloneSerializable(entry.data));
                report.restoredElements++;
                if (entry.type === 'camera') {
                    report.restoredCameras++;
                    if (element.preview_controller && typeof element.preview_controller.updateTransform === 'function') {
                        try { element.preview_controller.updateTransform(element); } catch (ignored) { /* preview only */ }
                    }
                }
            } catch (error) {
                report.missingElements.push({ uuid: entry.uuid, type: entry.type, error: String(error) });
            }
        }
        const textures = global.Texture && Array.isArray(global.Texture.all) ? global.Texture.all : [];
        for (const saved of snapshot.textures) {
            const texture = textures.find(candidate => candidate && candidate.uuid === saved.uuid);
            if (!texture) {
                report.changedTextures.push({ uuid: saved.uuid, name: saved.name, reason: 'missing' });
                continue;
            }
            const changed = [];
            if (Number(texture.width) !== saved.width || Number(texture.height) !== saved.height) {
                changed.push('image dimensions');
            }
            if ((texture.source || '') !== saved.source) changed.push('pixel/source data');
            texture.name = saved.name;
            texture.uv_width = saved.uv_width;
            texture.uv_height = saved.uv_height;
            texture.wrap_mode = saved.wrap_mode;
            if (changed.length) report.changedTextures.push({ uuid: saved.uuid, name: saved.name, changed });
            else report.restoredTextures++;
        }
        const animations = global.Animation && Array.isArray(global.Animation.all) ? global.Animation.all : [];
        for (const saved of snapshot.animations) {
            const animation = animations.find(candidate => candidate && candidate.uuid === saved.uuid);
            if (!animation) {
                report.missingAnimations.push(saved.uuid);
                continue;
            }
            const missingAnimators = saved.animators.filter(uuid => !animation.animators || !animation.animators[uuid]);
            if (missingAnimators.length) report.missingAnimations.push(saved.uuid);
            else report.restoredAnimations++;
        }
        if (project.texture_width !== snapshot.textureWidth) project.texture_width = snapshot.textureWidth;
        if (project.texture_height !== snapshot.textureHeight) project.texture_height = snapshot.textureHeight;
        project.unhandled_root_fields = Object.assign({}, snapshot.rootFields, project.unhandled_root_fields || {});
        if (global.Canvas && typeof global.Canvas.updateAllUVs === 'function') {
            try { global.Canvas.updateAllUVs(); } catch (ignored) { /* view refresh only */ }
        }
        return report;
    }


    /**
     * @param {object} project the active project
     * @returns {boolean} whether the native Convert Project dialog may offer ARG Animated Model
     */
    function nativeDestinationAvailable(project) {
        const active = project || global.Project;
        const format = global.Format || (active && active.format) || null;
        if (!active || !format) return false;
        // ARG Animated Model is Bedrock Entity + ARG identity. The supported source formats are
        // migrated by Blockbench's own native Bedrock Entity conversion and then marked. Unsupported
        // data (for example Generic Model meshes without Meshy) is reported by convert() and leaves
        // the project untouched, so the entry stays visible and can explain itself.
        return SUPPORTED_SOURCES.includes(format.id);
    }

    /**
     * Inspects the current project without changing it.
     *
     * @param {object} project the active Blockbench project, may be null
     * @param {object} [format] the active format, defaults to Blockbench's Format
     * @param {object} [counts] optional pre-computed counts (tests and callers)
     * @returns {object} the conversion report
     */
    function inspect(project, format, counts) {
        const hasProject = Boolean(project);
        const formatId = formatIdOf(project, format);
        const info = formatInfo(formatId);
        const measured = counts && typeof counts === 'object' ? counts : countProject(project);
        const alreadyArg = Boolean(hasProject && ARGWO.argProject && ARGWO.argProject.isArgProject(project));
        const supported = Boolean(hasProject && info.supported);
        const meshy = meshyInfo(hasProject ? project : null);
        const geometry = geometryInfo(hasProject ? project : null);
        const textureFeatures = textureFeatureInfo();
        const singleTexture = singleTextureInfo(hasProject ? project : null);
        const stitchedAtlas = Boolean(singleTexture && /stich/i.test(singleTexture.name || ''));
        const textureCount = Math.max(Number(measured.textures) || 0, Number(textureFeatures.count) || 0);
        const limitations = [];
        const blocking = [];
        const warnings = [];
        if (!hasProject) {
            limitations.push('No Blockbench project is open.');
        } else if (!info.supported) {
            limitations.push(info.limitation || UNKNOWN.limitation);
        }
        const sourceMeshesFlag = Boolean((format || global.Format) && (format || global.Format).meshes);
        const meshesAtRisk = geometry.meshes > 0 && !meshy.active && (formatId === 'free'
            || (formatId === 'bedrock_old' && sourceMeshesFlag));
        if (supported) {
            const markOnly = formatId === 'bedrock';
            if (geometry.unsupportedTypes.length) {
                const subjects = geometry.unsupportedTypes.join(', ');
                if (markOnly) {
                    warnings.push('This project contains element types ARG\'s Bedrock loader does not render: '
                        + subjects + '. No format change is made, so they remain in the project, but Minecraft '
                        + 'will not render them.');
                } else {
                    blocking.push('This project contains element types ARG\'s Bedrock loader does not render: '
                        + subjects + '. ARG renders cubes and poly_mesh; the native migration may also remove '
                        + 'unsupported element types. Bake or convert those elements before converting to an '
                        + 'ARG Animated Model.');
                }
            }
            if (geometry.unknownTypes.length) {
                const text = 'This project contains unrecognized plugin element types: '
                    + geometry.unknownTypes.join(', ') + '. ARG cannot verify that their data is safe to migrate.';
                if (markOnly) warnings.push(text + ' No format change is made, so they are preserved as-is.');
                else blocking.push(text + ' Remove or bake those elements, or convert with a plugin that can migrate them.');
            }
            if (geometry.cameras.length) {
                warnings.push(geometry.cameras.length + ' camera element(s) will be preserved as editor-only '
                    + 'metadata and excluded from Minecraft weapon geometry. Camera position, rotation, FOV, '
                    + 'aspect ratio, visibility, preview link and camera animation data are retained.'
                    + (isPluginInstalled('cameras') ? '' : ' The Cameras plugin is not active; the data can be '
                        + 'preserved, but camera authoring will be unavailable until it is enabled.'));
            }
            if (textureCount > 1) {
                const text = 'This project has ' + textureCount + ' textures. ARG Animated Models use one Bedrock '
                    + 'Entity texture per model; merge the textures into one atlas before converting so no texture '
                    + 'reference is lost.';
                if (markOnly) {
                    warnings.push(text);
                } else {
                    blocking.push(text);
                }
            }
            if (meshesAtRisk) {
                blocking.push('This project contains ' + geometry.meshes + ' polygon mesh'
                    + (geometry.meshes === 1 ? '' : 'es') + '. Blockbench removes Mesh elements when it converts '
                    + 'a Meshy-enabled source to Bedrock Entity while Meshy is inactive (Format.meshes is false). '
                    + 'Enable the Meshy plugin before converting, or convert a copy and keep the original project.');
            }
        }
        if (supported && alreadyArg) {
            warnings.push('The project is already an ARG Animated Model; conversion would only refresh its ARG storage.');
        }
        if (supported && measured.bones === 0) {
            warnings.push('The project has no bones yet. The ARG bone contract (base, ads_offset, default_view, aiming_view, camera) can be authored after conversion.');
        }
        if (supported && measured.animations === 0) {
            warnings.push('The project has no animation clips; the ARG ADS workspace can only preview the rest pose until clips are authored or imported.');
        }
        if (meshy.warning) warnings.push(meshy.warning);
        if (supported && textureFeatures.customUvSize > 0) {
            warnings.push(textureFeatures.customUvSize + ' texture(s) use a UV size different from their pixel size. '
                + 'The conversion normalises the UV space and rescales cube/mesh UVs with Blockbench UVSizeUtil; '
                + 'the texture pixels are preserved, but verify the mapping afterwards.');
        }
        if (supported && stitchedAtlas) {
            warnings.push('Stitched atlas texture "' + singleTexture.name + '" detected. Its atlas image, UUID, '
                + 'name, wrap metadata and cube/mesh UV references are preserved; the conversion only aligns the '
                + 'Bedrock UV resolution instead of regenerating or overwriting the atlas.');
        }
        if (supported && textureFeatures.customWrapMode > 0) {
            warnings.push(textureFeatures.customWrapMode + ' texture(s) use a non-repeat wrap mode that Bedrock Entity '
                + 'geometry cannot express; the texture itself is preserved, but the wrap mode may become repeat.');
        }
        if (supported && formatId !== 'bedrock' && geometry.mixed) {
            warnings.push('The migration preserves both geometry kinds: ' + geometry.cubes + ' cube'
                + (geometry.cubes === 1 ? '' : 's') + ' and ' + geometry.meshes + ' polygon mesh'
                + (geometry.meshes === 1 ? '' : 'es') + (geometry.bonesWithBoth
                    ? ' (' + geometry.bonesWithBoth + ' bone(s) carry both).' : '.'));
        }
        const integrations = Object.freeze({
            cameras: Object.freeze({
                installed: isPluginInstalled('cameras'),
                elements: geometry.cameras.length
            }),
            textureStitcher: Object.freeze({
                installed: isPluginInstalled('texture_stitcher'),
                atlasDetected: stitchedAtlas,
                textureName: stitchedAtlas ? singleTexture.name : ''
            }),
            meshy: Object.freeze({
                installed: isPluginInstalled('meshy'),
                active: meshy.active
            }),
            geckolib: Object.freeze({
                installed: isPluginInstalled('geckolib'),
                format: formatId === 'geckolib'
            })
        });
        const geometryPreserved = supported && (formatId === 'bedrock'
            || (geometry.unsupportedTypes.length === 0 && !meshesAtRisk));
        return Object.freeze({
            hasProject,
            projectName: project && (project.name || project.geometry_name) || '',
            formatId,
            formatName: info.label,
            alreadyArg,
            supported,
            canConvert: supported && !alreadyArg && blocking.length === 0,
            destructive: formatId !== 'bedrock',
            formatChange: formatId !== 'bedrock',
            requiresFormatConversion: formatId !== 'bedrock',
            meshy: Object.freeze(meshy),
            integrations,
            geometry: Object.freeze({
                cubes: Number(geometry.cubes) || 0,
                meshes: Number(geometry.meshes) || 0,
                mixed: Boolean(geometry.mixed),
                bonesWithBoth: Number(geometry.bonesWithBoth) || 0,
                unsupportedTypes: Object.freeze(geometry.unsupportedTypes.slice()),
                unknownTypes: Object.freeze(geometry.unknownTypes.slice()),
                editorOnlyTypes: Object.freeze(geometry.editorOnlyTypes.slice()),
                cameras: Object.freeze(geometry.cameras.slice())
            }),
            textures: Object.freeze({
                count: textureCount,
                customUvSize: textureFeatures.customUvSize,
                customWrapMode: textureFeatures.customWrapMode
            }),
            counts: Object.freeze({
                bones: Number(measured.bones) || 0,
                animations: Number(measured.animations) || 0,
                textures: textureCount,
                elements: Number(measured.elements) || 0
            }),
            preserved: Object.freeze({
                geometry: geometryPreserved,
                textures: supported && (formatId === 'bedrock' || textureCount <= 1),
                bones: supported,
                pivots: supported,
                animations: supported,
                cameras: supported,
                pluginData: supported,
                displayData: supported
            }),
            limitations: Object.freeze(limitations),
            blocking: Object.freeze(blocking),
            warnings: Object.freeze(warnings)
        });
    }


    /**
     * Applies the ARG identity to a supported project without changing any authoring data.
     *
     * @param {object} project the project to mark
     * @returns {{ok: boolean, reason?: string, marked?: boolean, createdDisplay?: boolean}}
     */
    function apply(project) {
        if (!project) {
            return { ok: false, reason: 'no-project' };
        }
        const hadDisplay = isObject(project.arg_weaponry_display);
        if (ARGWO.argProject) {
            ARGWO.argProject.register();
            ARGWO.argProject.mark(project);
        }
        if (ARGWO.displayProjectProperty) {
            ARGWO.displayProjectProperty.register();
            ARGWO.displayProjectProperty.ensure(project);
        }
        if (!isObject(project.arg_weaponry_display)) {
            project.arg_weaponry_display = {};
        }
        if (project.saved !== undefined) {
            project.saved = false;
        }
        return {
            ok: true,
            marked: true,
            createdDisplay: !hadDisplay
        };
    }

    /**
     * @param {object} analysis a report from inspect()
     * @returns {string} a short, human-readable summary
     */
    function summaryText(analysis) {
        const lines = [
            'Source format: ' + analysis.formatName + ' [' + analysis.formatId + ']',
            'Geometry: ' + analysis.geometry.cubes + ' cube' + (analysis.geometry.cubes === 1 ? '' : 's')
                + ' + ' + analysis.geometry.meshes + ' polygon mesh' + (analysis.geometry.meshes === 1 ? '' : 'es')
                + (analysis.geometry.mixed ? ' (hybrid)' : ''),
            'Bones: ' + analysis.counts.bones + ' | Animations: ' + analysis.counts.animations
                + ' | Textures: ' + analysis.counts.textures + ' | Elements: ' + analysis.counts.elements,
            'Cameras: ' + (analysis.geometry.cameras ? analysis.geometry.cameras.length : 0)
                + ' editor-only element(s), excluded from Minecraft geometry',
            'Preserved: ' + [
                analysis.preserved.geometry ? 'geometry' : null,
                analysis.preserved.textures ? 'textures' : null,
                analysis.preserved.bones ? 'bones' : null,
                analysis.preserved.pivots ? 'pivots/transforms' : null,
                analysis.preserved.animations ? 'animations' : null,
                analysis.preserved.cameras ? 'camera/editor metadata' : null,
                analysis.preserved.pluginData ? 'plugin/root data' : null,
                analysis.preserved.displayData ? 'existing display data' : null
            ].filter(Boolean).join(', '),
            'Added: the persistent ARG project marker and the project ARG display document'
        ];
        if (analysis.blocking && analysis.blocking.length) {
            lines.push('Blocking limitations:');
            for (const reason of analysis.blocking) lines.push('- ' + reason);
        }
        if (analysis.warnings && analysis.warnings.length) {
            lines.push('Warnings:');
            for (const warning of analysis.warnings) lines.push('- ' + warning);
        }
        return lines.join('\n');
    }

    function showMessage(title, message) {
        if (global.Blockbench && typeof global.Blockbench.showMessageBox === 'function') {
            global.Blockbench.showMessageBox({ title, message, buttons: ['OK'], width: 560 });
        } else if (global.Blockbench && typeof global.Blockbench.showQuickMessage === 'function') {
            global.Blockbench.showQuickMessage(title + ': ' + message, 3200);
        }
    }
    function showConfirm(title, message, onConfirm) {
        if (global.Blockbench && typeof global.Blockbench.showMessageBox === 'function') {
            global.Blockbench.showMessageBox({
                title,
                message,
                buttons: ['Convert', 'Cancel'],
                confirm: 0,
                cancel: 1,
                width: 640
            }, button => {
                if (button === 0) onConfirm();
            });
        } else {
            onConfirm();
        }
    }

    /**
     * Performs the migration and marking after the project and blockers have been checked.
     *
     * @param {object} project the active project
     * @param {object} analysis the pre-conversion report
     * @param {object} [runtime] plugin runtime
     * @returns {object} the conversion result
     */
    function performConversion(project, analysis, runtime) {
        let convertedFrom = '';
        let textureNormalization = null;
        let restoration = null;
        if (analysis.formatId !== 'bedrock') {
            const target = global.Formats && global.Formats.bedrock;
            if (!target || typeof target.convertTo !== 'function') {
                showMessage('ARG Animated Model conversion',
                    'This Blockbench build does not expose the native Bedrock Entity conversion. The project was not changed.');
                return { ok: false, analysis, reason: 'native-conversion-unavailable' };
            }
            textureNormalization = normalizeTextureSpace(project);
            const invariants = captureInvariants(project);
            try {
                target.convertTo();
            } catch (error) {
                showMessage('ARG Animated Model conversion',
                    'Blockbench could not migrate the project to Bedrock Entity. The project was not marked as an ARG Animated Model.\n\n'
                    + String(error && error.message || error));
                return { ok: false, analysis, reason: 'native-conversion-failed', error };
            }
            if (!global.Format || global.Format.id !== 'bedrock') {
                showMessage('ARG Animated Model conversion',
                    'The native conversion did not leave the project in the Bedrock Entity format. The project was not marked.');
                return { ok: false, analysis, reason: 'native-conversion-failed' };
            }
            restoration = restoreInvariants(project, invariants);
            convertedFrom = analysis.formatName;
        }
        const result = apply(project);
        if (!result.ok) {
            showMessage('ARG Animated Model conversion', 'The project could not be marked as an ARG Animated Model.');
            return { ok: false, analysis, reason: result.reason };
        }
        if (runtime) {
            if (runtime.refresh) runtime.refresh();
            if (runtime.displayEditor && runtime.displayEditor.projectChanged) {
                try { runtime.displayEditor.projectChanged(true); } catch (ignored) { /* editor may be closing */ }
            }
            if (runtime.openPanel) runtime.openPanel();
        }
        const conversionNotes = [];
        if (textureNormalization) {
            const before = textureNormalization.beforeProject.join('x');
            const after = (textureNormalization.afterProject || []).join('x');
            if (textureNormalization.scaled) {
                conversionNotes.push('Texture "' + textureNormalization.name + '" UV space was rescaled from '
                    + before + ' to the atlas image ' + after + ' with all cube/mesh UVs updated; the atlas pixels '
                    + 'were not regenerated.');
            } else if (before !== after) {
                conversionNotes.push('Texture "' + textureNormalization.name + '" UV resolution was aligned from '
                    + before + ' to ' + after + ' without changing the atlas pixels.');
            }
            if (textureNormalization.warning) conversionNotes.push(textureNormalization.warning);
        }
        if (restoration) {
            conversionNotes.push(restoration.restoredCameras + ' camera element(s) preserved as editor-only metadata; '
                + 'excluded from Minecraft geometry.');
            if (restoration.missingCameras.length || restoration.missingElements.length) {
                conversionNotes.push('WARNING: ' + (restoration.missingCameras.length + restoration.missingElements.length)
                    + ' editor/plugin element(s) were not present after the native migration. Use Ctrl+Z or the '
                    + 'created copy to recover them.');
            }
            if (restoration.changedTextures.length) {
                conversionNotes.push('WARNING: texture metadata changed during migration: '
                    + restoration.changedTextures.map(texture => texture.name).join(', ')
                    + '. Verify the atlas before saving over the original.');
            }
            if (restoration.missingAnimations.length) {
                conversionNotes.push('WARNING: ' + restoration.missingAnimations.length
                    + ' animation clip(s) lost animator data during migration.');
            }
        }
        const convertedLine = convertedFrom
            ? '"' + analysis.projectName + '" was converted from ' + convertedFrom
                + ' to Bedrock Entity and is now an ARG Animated Model.'
            : '"' + analysis.projectName + '" is now an ARG Animated Model.';
        const copyLine = convertedFrom
            ? 'Blockbench\'s native migration performed the format change. Use Create Copy in File -> Convert Project '
                + 'when the original source-format project must be kept.'
            : 'The project format was not changed, so no copy was needed and nothing was overwritten.';
        const notes = conversionNotes.length ? '\n\nConversion notes:\n- ' + conversionNotes.join('\n- ') : '';
        showMessage('Converted to ARG Animated Model',
            convertedLine + '\n\n' + summaryText(analysis) + notes + '\n\n' + copyLine);
        return { ok: true, analysis, result, convertedFrom, textureNormalization, restoration };
    }



    /**
     * Explicit user command: ARG Weaponry -> Convert Project to ARG Animated Model.
     *
     * Bedrock Entity projects are marked in place. Source formats are first checked for data the
     * Bedrock Entity migration would discard; only compatible projects are then migrated through
     * Blockbench's own native conversion. The menu command asks before changing the format, while the
     * File -> Convert Project path skips that second question because the native dialog already asked.
     *
     * @param {object} [runtime] the plugin runtime, used to refresh the panels/editor
     * @param {object} [options] internal flags; {@code skipConfirmation} is used by the native dialog
     * @returns {object} the conversion result
     */
    function convert(runtime, options) {
        const settings = options || {};
        const project = global.Project || null;
        const analysis = inspect(project, global.Format);
        if (!analysis.hasProject) {
            showMessage('ARG Animated Model conversion', 'Open the Bedrock Entity project you want to convert first.');
            return { ok: false, analysis, reason: 'no-project' };
        }
        if (!analysis.supported) {
            showMessage('ARG Animated Model conversion',
                'This project cannot be converted without losing data.\n\n' + analysis.limitations.join('\n\n')
                + '\n\nNo changes were made to "' + analysis.projectName + '".');
            return { ok: false, analysis, reason: 'unsupported-format' };
        }
        if (analysis.alreadyArg) {
            showMessage('ARG Animated Model conversion',
                'This project is already an ARG Animated Model. Geometry, textures, bones, animations and display data were not modified.');
            return { ok: false, analysis, reason: 'already-arg' };
        }
        if (analysis.blocking.length) {
            showMessage('ARG Animated Model conversion',
                'This project cannot be converted without losing data.\n\n- '
                + analysis.blocking.join('\n\n- ')
                + '\n\nNo changes were made to "' + analysis.projectName + '".');
            return { ok: false, analysis, reason: 'blocked' };
        }
        if (analysis.requiresFormatConversion && !settings.skipConfirmation && !settings.confirmed) {
            showConfirm('Convert to ARG Animated Model?',
                'This will convert "' + analysis.projectName + '" from ' + analysis.formatName
                + ' to Bedrock Entity, then add the ARG project marker. Use Create Copy in File -> Convert Project '
                + 'first if the source format must be preserved.\n\n' + summaryText(analysis),
                () => convert(runtime, { confirmed: true }));
            return { ok: false, analysis, reason: 'confirmation-required' };
        }
        return performConversion(project, analysis, runtime);
    }

    ARGWO.projectConversion = Object.freeze({
        FORMATS,
        READY,
        UNKNOWN,
        formatInfo,
        countProject,
        meshyInfo,
        singleTextureInfo,
        normalizeTextureSpace,
        uvExtentInfo,
        captureInvariants,
        restoreInvariants,
        nativeDestinationAvailable,
        inspect,
        apply,
        summaryText,
        convert
    });
})(typeof globalThis !== 'undefined' ? globalThis : this);
