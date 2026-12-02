/*
 * Stage B: the ARG ADS workspace.
 *
 * A genuine Blockbench Mode, registered alongside Edit/Paint/Display/Animate. It does not reparent
 * or rewrite the project model: the workspace hides the original model, clones it, applies the
 * authored + animated + ADS-corrected pose to the clone's bone objects, and removes the clone on
 * exit. The original model, animation data, display settings and camera are restored.
 *
 * The ADS mathematics lives in src/ads/constraint.js and is ported from the actual Java sources.
 */
(function (global) {
    'use strict';

    const ARGWO = global.ARGWO = global.ARGWO || {};
    const RAD = Math.PI / 180;

    function cloneSample(sample) {
        if (!sample) return null;
        return {
            rotation: sample.rotation ? sample.rotation.slice() : null,
            position: sample.position ? sample.position.slice() : null,
            scale: sample.scale ? sample.scale.slice() : null
        };
    }

    function create(runtime) {
        const math = ARGWO.adsMath;

        const state = {
            active: false,
            mode: null,
            tool: null,
            listeners: [],
            progress: 0,
            animationUuid: '',
            poseMode: 'animation',
            time: 0,
            retentionSource: 'auto',
            lockedRetention: null,
            lastAdsRetention: null,
            lastReloadRetention: null,
            cameraEnabled: true,
            cameraRetentionMode: 'ads_offset',
            cameraModifier: 0.5,
            snapshot: null,
            root: null,
            clone: null,
            groupByUuid: {},
            groupByName: {},
            duplicateNames: [],
            sample: null,
            corrected: null,
            report: null,
            warnings: [],
            lastMessage: '',
            lastTone: 'neutral',
            framing: null,
            projectUuid: null,
            playing: false,
            playbackLastMillis: 0,
            playbackUiLastMillis: 0,
            linkedCameraActive: false,
            linkedCameraName: ''
        };

        function log(message, tone) {
            state.lastMessage = message || '';
            state.lastTone = tone || 'neutral';
            if (tone === 'bad' && global.Blockbench && global.Blockbench.showQuickMessage) {
                global.Blockbench.showQuickMessage(message, 2500);
            }
        }

        function refresh() {
            if (runtime && runtime.refresh) runtime.refresh();
        }

        function selectedAnimation() {
            if (state.poseMode === 'rest' || !state.animationUuid) return null;
            return (global.Animation && global.Animation.all || [])
                .find(animation => animation.uuid === state.animationUuid) || null;
        }

        /**
         * The Cameras-plugin camera linked to the active preview, if any.
         *
         * The plugin owns the link and its updatePreviewCamera() implementation; this workspace only
         * asks it to apply the camera instead of replacing the linked view with its own framing.
         */
        function linkedCamera() {
            const cameras = global.CameraElement;
            const preview = global.Preview && global.Preview.selected;
            const list = cameras && cameras.all;
            if (!list || typeof list.find !== 'function' || !preview) return null;
            return list.find(camera => camera
                && camera.linked_preview !== undefined && camera.linked_preview !== ''
                && String(camera.linked_preview) === String(preview.id)) || null;
        }

        function cameraLinkInfo() {
            const cameras = global.CameraElement;
            const list = cameras && cameras.all;
            const camera = linkedCamera();
            return {
                available: Boolean(list && typeof list.find === 'function'),
                linked: Boolean(camera),
                name: camera && camera.name ? camera.name : ''
            };
        }

        function nowMillis() {
            return global.performance && typeof global.performance.now === 'function'
                ? global.performance.now() : Date.now();
        }

        function groupList() {
            return (global.Group && global.Group.all) || [];
        }

        function rebuildGroups() {
            state.groupByUuid = {};
            state.groupByName = {};
            state.duplicateNames = [];
            groupList().forEach(group => {
                state.groupByUuid[group.uuid] = group;
                if (state.groupByName[group.name]) {
                    if (!state.duplicateNames.includes(group.name)) state.duplicateNames.push(group.name);
                } else {
                    state.groupByName[group.name] = group;
                }
            });
        }

        function chainTo(name) {
            const chain = [];
            let current = state.groupByName[name] || null;
            const visited = new Set();
            while (current && !visited.has(current.name)) {
                visited.add(current.name);
                chain.push(current);
                current = current.parent && current.parent !== 'root' && current.parent.type === 'group'
                    ? current.parent : null;
            }
            chain.reverse();
            return chain;
        }

        function chainData(chain) {
            return chain.map(group => ({
                name: group.name,
                origin: (group.origin || [0, 0, 0]).slice(),
                rotation: (group.rotation || [0, 0, 0]).slice()
            }));
        }

        function sampleChannel(animator, channel, issues) {
            try {
                const value = animator.interpolate(channel);
                if (!Array.isArray(value) || value.length < 3) return null;
                return [0, 1, 2].map(axis => {
                    const number = Number(value[axis]);
                    return Number.isFinite(number) ? number : 0;
                });
            } catch (error) {
                issues.push('Could not sample ' + channel + ' of ' + (animator.name || 'a bone') + ': '
                    + (error && error.message || error));
                return null;
            }
        }

        /* Samples one animation with Blockbench's own animator interpolation. */
        function sampleAnimation(animation, time) {
            const issues = [];
            const bones = {};
            if (!animation) {
                return { name: '(rest pose)', time: 0, bones, issues };
            }
            if (typeof global.BoneAnimator !== 'function') {
                issues.push('Blockbench animation APIs are unavailable.');
                return { name: animation.name, time: 0, bones, issues };
            }
            const length = Math.max(0, Number(animation.length) || 0);
            const sampleTime = Math.max(0, Math.min(length, Number(time) || 0));
            const previousTimelineTime = global.Timeline ? global.Timeline.time : undefined;
            const previousContext = global.Animator && global.Animator.MolangParser
                ? global.Animator.MolangParser.context.animation : undefined;
            try {
                if (global.Timeline) global.Timeline.time = sampleTime;
                if (global.Animator && global.Animator.MolangParser) {
                    global.Animator.MolangParser.context.animation = animation;
                }
                const animators = animation.animators || {};
                for (const key of Object.keys(animators)) {
                    const animator = animators[key];
                    if (!(animator instanceof global.BoneAnimator)) continue;
                    const name = animator.name;
                    const group = typeof animator.getGroup === 'function' ? animator.getGroup() : null;
                    if (!name || !group) {
                        issues.push('Animation channel "' + (name || key) + '" has no matching bone in this project.');
                        continue;
                    }
                    if (bones[name]) {
                        issues.push('Bone "' + name + '" is animated by more than one animator; the first sample is used.');
                        continue;
                    }
                    const rotation = sampleChannel(animator, 'rotation', issues);
                    const position = sampleChannel(animator, 'position', issues);
                    const scale = sampleChannel(animator, 'scale', issues);
                    if (rotation || position || scale) {
                        bones[name] = { rotation, position, scale };
                    }
                }
            } finally {
                if (global.Timeline && previousTimelineTime !== undefined) {
                    global.Timeline.time = previousTimelineTime;
                }
                if (global.Animator && global.Animator.MolangParser) {
                    global.Animator.MolangParser.context.animation = previousContext;
                }
            }
            return { name: animation.name, time: sampleTime, bones, issues };
        }


        function captureRetentionHistory(sample) {
            const animation = selectedAnimation();
            const kind = animation ? math.clipKind(animation.name) : 'other';
            const offset = sample && sample.bones && sample.bones[math.ADS_OFFSET_BONE];
            if (!offset) return;
            if (kind === 'reload') {
                state.lastReloadRetention = cloneSample(offset);
            } else if (kind === 'ads' || kind === 'other') {
                // ViewController captures the last real ADS pose while aiming and no action owns playback.
                state.lastAdsRetention = cloneSample(offset);
            }
        }

        function effectiveOffset(sample) {
            const animation = selectedAnimation();
            const kind = animation ? math.clipKind(animation.name) : 'other';
            const current = sample && sample.bones && sample.bones[math.ADS_OFFSET_BONE] || null;
            if (state.retentionSource === 'locked') return state.lockedRetention;
            if (state.retentionSource === 'clip') return current;
            if (kind === 'reload') {
                // A reload owns its authored ads_offset; the idle fallback must never replace it.
                return current;
            }
            if (kind === 'action' && !current) return state.lastAdsRetention;
            return current;
        }

        function findCloneBone(group) {
            if (!state.clone) return null;
            return state.clone.getObjectByName(group.uuid) || null;
        }

        function resetCloneBones() {
            if (!state.clone) return;
            groupList().forEach(group => {
                const mesh = findCloneBone(group);
                if (!mesh) return;
                const parent = group.parent && group.parent !== 'root' && group.parent.type === 'group'
                    ? group.parent : null;
                const origin = group.origin || [0, 0, 0];
                mesh.position.set(
                    origin[0] - (parent ? (parent.origin || [0, 0, 0])[0] : 0),
                    origin[1] - (parent ? (parent.origin || [0, 0, 0])[1] : 0),
                    origin[2] - (parent ? (parent.origin || [0, 0, 0])[2] : 0)
                );
                mesh.rotation.order = (global.Format && global.Format.euler_order) || 'ZYX';
                const rotation = group.rotation || [0, 0, 0];
                mesh.rotation.set(rotation[0] * RAD, rotation[1] * RAD, rotation[2] * RAD);
                mesh.scale.set(1, 1, 1);
                mesh.visible = group.visibility !== false;
            });
        }

        function applyPoseToClone(pose) {
            if (!state.clone || !pose) return;
            groupList().forEach(group => {
                const sample = pose.bones[group.name];
                // AnimatedBoneTransform.poseFor explicitly refuses the camera; it is a camera target.
                if (!sample || group.name === math.CAMERA_BONE) return;
                const mesh = findCloneBone(group);
                if (!mesh) return;
                if (sample.position) {
                    mesh.position.x += sample.position[0];
                    mesh.position.y += sample.position[1];
                    mesh.position.z += sample.position[2];
                }
                if (sample.rotation) {
                    mesh.rotation.x += sample.rotation[0] * RAD;
                    mesh.rotation.y += sample.rotation[1] * RAD;
                    mesh.rotation.z += sample.rotation[2] * RAD;
                }
                if (sample.scale) {
                    mesh.scale.x *= sample.scale[0];
                    mesh.scale.y *= sample.scale[1];
                    mesh.scale.z *= sample.scale[2];
                }
            });
            state.clone.updateMatrixWorld(true);
        }


        function anchorReport(name) {
            const chain = chainTo(name);
            const data = chainData(chain);
            const placement = math.anchorPlacement(data);
            return {
                name,
                exists: chain.length > 0,
                loaded: placement.loaded,
                chain: data,
                pivot: placement.pivot,
                orientation: placement.rotation,
                rotationDegrees: data.length ? data[data.length - 1].rotation : [0, 0, 0],
                placement
            };
        }

        function computePlacements() {
            const hip = anchorReport(math.DEFAULT_VIEW_BONE);
            const aiming = anchorReport(math.AIMING_VIEW_BONE);
            const usableHip = hip.exists ? hip.placement : math.anchorPlacement([]);
            // AimAllowance refuses ADS without aiming_view. Keep the hip placement in that case and
            // report the reason instead of inventing an aiming anchor.
            const usableAiming = aiming.exists ? aiming.placement : usableHip;
            return {
                hip,
                aiming,
                blended: math.blendPlacements(usableHip, usableAiming, state.progress),
                aimingUsable: aiming.exists
            };
        }

        function setRootPlacement(placement) {
            if (!state.root || !placement) return;
            state.root.position.set(placement.translation[0], placement.translation[1], placement.translation[2]);
            state.root.quaternion.set(placement.quaternion[0], placement.quaternion[1],
                placement.quaternion[2], placement.quaternion[3]);
            state.root.scale.setScalar(placement.scale);
            state.root.updateMatrixWorld(true);
        }

        function applyPreviewInternal() {
            if (!state.active || !state.clone) return;
            const reportWarnings = [];
            const groups = state.groupByName;
            const modelInfo = {
                hasBase: Boolean(groups[math.BASE_BONE]),
                hasAdsOffset: Boolean(groups[math.ADS_OFFSET_BONE]),
                adsOffsetAuthoredRotation: groups[math.ADS_OFFSET_BONE]
                    ? (groups[math.ADS_OFFSET_BONE].rotation || [0, 0, 0]).slice() : [0, 0, 0]
            };
            const cameraChain = chainData(chainTo(math.CAMERA_BONE));
            const cameraPresent = cameraChain.length > 0;
            const offset = effectiveOffset(state.sample);
            const corrected = math.applyConstraint(state.sample, modelInfo, {
                progress: state.progress,
                cameraEnabled: state.cameraEnabled && cameraPresent,
                cameraRetention: state.cameraRetentionMode === 'modifier'
                    ? state.cameraModifier : 'ads_offset',
                offsetOverride: offset
            });
            state.corrected = corrected;

            resetCloneBones();
            applyPoseToClone(corrected);

            const placements = computePlacements();
            setRootPlacement(placements.blended);
            state.placement = placements;

            const cameraRaw = state.sample.bones[math.CAMERA_BONE] || null;
            const cameraSample = corrected.bones[math.CAMERA_BONE] || null;
            const cameraOrientation = cameraPresent
                ? math.cameraOrientation(cameraChain, corrected)
                : null;
            const cameraPosition = cameraSample ? math.cameraPosition(cameraSample) : null;


            if (state.duplicateNames.length) {
                reportWarnings.push('Duplicate bone names: ' + state.duplicateNames.join(', ')
                    + '. Animation channels resolve to the first matching bone.');
            }
            if (!modelInfo.hasBase) reportWarnings.push('Missing "base" bone: the ADS constraint cannot correct the weapon root.');
            if (!modelInfo.hasAdsOffset) reportWarnings.push('Missing "ads_offset" bone: the ADS constraint has no retention control; the base pose is not corrected.');
            if (!placements.hip.exists) reportWarnings.push('Missing "default_view" bone: hip placement falls back to the model origin.');
            if (!placements.aiming.exists) reportWarnings.push('Missing "aiming_view" bone: the mod refuses ADS; the preview keeps the hip placement.');
            if (state.cameraEnabled && !cameraPresent) reportWarnings.push('Camera correction is enabled but the model has no "camera" bone.');
            if (cameraRaw && cameraRaw.scale) {
                reportWarnings.push('The camera bone animates scale. Minecraft cannot scale the camera, so only rotation and position are inspected.');
            }
            if (state.sample && state.sample.issues) {
                state.sample.issues.forEach(issue => {
                    if (!reportWarnings.includes(issue)) reportWarnings.push(issue);
                });
            }
            if (!state.sample || Object.keys(state.sample.bones).length === 0) {
                reportWarnings.push('No animation channel is sampled (rest pose). The ADS constraint only corrects animated channels, so the authored pose is shown.');
            }
            if (state.retentionSource === 'locked' && !state.lockedRetention) {
                reportWarnings.push('Retention is locked but no reload retention has been captured.');
            }
            state.warnings = reportWarnings;

            const animation = selectedAnimation();
            const kind = animation ? math.clipKind(animation.name) : 'other';
            const baseSample = state.sample.bones[math.BASE_BONE] || null;
            const offsetSample = state.sample.bones[math.ADS_OFFSET_BONE] || null;
            state.report = {
                active: state.active,
                projectName: global.Project ? global.Project.name : '',
                progress: state.progress,
                progressPercent: Math.round(state.progress * 1000) / 10,
                animation: animation ? {
                    uuid: animation.uuid,
                    name: animation.name,
                    kind,
                    length: Math.max(0, Number(animation.length) || 0),
                    time: state.sample.time,
                    loop: animation.loop
                } : {
                    uuid: '',
                    name: '(rest pose)',
                    kind: 'rest',
                    length: 0,
                    time: 0,
                    loop: 'once'
                },
                retentionSource: state.retentionSource,
                retentionRotation: corrected.rotationRetention.slice(),
                retentionPosition: corrected.positionRetention.slice(),
                adsOffsetAuthoredRotation: modelInfo.adsOffsetAuthoredRotation.slice(),
                offsetSample: offsetSample ? cloneSample(offsetSample) : null,
                effectiveOffset: offset ? cloneSample(offset) : null,
                lockedRetention: state.lockedRetention ? cloneSample(state.lockedRetention) : null,
                base: {
                    present: modelInfo.hasBase,
                    authoredRotation: modelInfo.hasBase
                        ? (groups[math.BASE_BONE].rotation || [0, 0, 0]).slice() : null,
                    animated: baseSample ? cloneSample(baseSample) : null,
                    corrected: corrected.bones[math.BASE_BONE]
                        ? cloneSample(corrected.bones[math.BASE_BONE]) : null,
                    changed: corrected.baseChanged
                },
                adsOffset: {
                    present: modelInfo.hasAdsOffset,
                    authoredRotation: modelInfo.hasAdsOffset
                        ? (groups[math.ADS_OFFSET_BONE].rotation || [0, 0, 0]).slice() : null,
                    animated: offsetSample ? cloneSample(offsetSample) : null,
                    effective: offset ? cloneSample(offset) : null
                },
                camera: {
                    present: cameraPresent,
                    enabled: state.cameraEnabled && cameraPresent,
                    retentionMode: state.cameraRetentionMode,
                    modifier: state.cameraModifier,
                    retention: corrected.cameraRetention,
                    animated: cameraRaw ? cloneSample(cameraRaw) : null,
                    corrected: cameraSample ? cloneSample(cameraSample) : null,
                    orientation: cameraOrientation,
                    position: cameraPosition
                },
                placement: {
                    defaultView: {
                        exists: placements.hip.exists,
                        loaded: placements.hip.loaded,
                        pivot: placements.hip.pivot,
                        orientation: placements.hip.orientation,
                        rotationDegrees: placements.hip.rotationDegrees
                    },
                    aimingView: {
                        exists: placements.aiming.exists,
                        loaded: placements.aiming.loaded,
                        pivot: placements.aiming.pivot,
                        orientation: placements.aiming.orientation,
                        rotationDegrees: placements.aiming.rotationDegrees
                    },
                    blended: placements.blended,
                    scale: placements.blended ? placements.blended.scale : math.VIEW_SCALE
                },
                warnings: reportWarnings.slice()
            };
        }


        /* ---------- scene, camera and lifecycle ---------- */

        function saveSnapshot() {
            const preview = global.Preview && global.Preview.selected;
            const model = global.Project && global.Project.model_3d;
            const camera = preview && preview.camera;
            state.snapshot = {
                model: model || null,
                preview: preview || null,
                modelVisible: model ? model.visible : true,
                showGizmos: global.Canvas ? global.Canvas.show_gizmos : true,
                gridVisible: global.three_grid ? global.three_grid.visible : true,
                groundVisible: global.Canvas && global.Canvas.ground_plane
                    ? global.Canvas.ground_plane.visible : true,
                camera: camera ? {
                    isOrtho: Boolean(preview.isOrtho),
                    position: camera.position.toArray(),
                    quaternion: camera.quaternion.toArray(),
                    zoom: camera.zoom,
                    target: preview.controls && preview.controls.target
                        ? preview.controls.target.toArray() : [0, 0, 0]
                } : null
            };
        }

        function restoreSnapshot() {
            const snapshot = state.snapshot;
            if (!snapshot) return;
            const model = snapshot.model || (global.Project && global.Project.model_3d);
            if (model) model.visible = snapshot.modelVisible;
            if (global.Canvas) {
                global.Canvas.show_gizmos = snapshot.showGizmos;
                if (global.Canvas.ground_plane) global.Canvas.ground_plane.visible = snapshot.groundVisible;
            }
            if (global.three_grid) global.three_grid.visible = snapshot.gridVisible;
            const preview = snapshot.preview || (global.Preview && global.Preview.selected);
            if (preview && snapshot.camera) {
                try {
                    if (preview.setProjectionMode && Boolean(preview.isOrtho) !== snapshot.camera.isOrtho) {
                        preview.setProjectionMode(snapshot.camera.isOrtho);
                    }
                    preview.camera.position.fromArray(snapshot.camera.position);
                    preview.camera.quaternion.fromArray(snapshot.camera.quaternion);
                    preview.camera.zoom = snapshot.camera.zoom;
                    if (preview.controls && preview.controls.target) {
                        preview.controls.target.fromArray(snapshot.camera.target);
                    }
                    if (preview.controls) preview.controls.unlinked = Boolean(linkedCamera());
                    if (preview.camera.updateProjectionMatrix) preview.camera.updateProjectionMatrix();
                    if (preview.controls && preview.controls.update) preview.controls.update();
                } catch (ignored) { /* preview is closing */ }
            }
            state.snapshot = null;
        }

        function applyPreview() {
            try {
                applyPreviewInternal();
            } catch (error) {
                state.report = null;
                state.warnings = ['Could not build the ARG ADS preview: '
                    + (error && error.message || error)];
                log(state.warnings[0], 'bad');
            }
        }

        function frameCamera() {
            try {
                frameCameraInternal();
            } catch (error) {
                log('Could not frame the ARG ADS preview: ' + (error && error.message || error), 'neutral');
            }
        }

        /**
         * Applies the Cameras-plugin link, or returns to the normal ADS framing when the link is
         * removed. Called for every rendered frame so camera transforms and link changes take effect
         * immediately while the workspace is open.
         *
         * @return {boolean} whether a linked camera now drives the preview
         */
        function syncLinkedCamera() {
            const camera = linkedCamera();
            if (camera) {
                state.linkedCameraActive = true;
                state.linkedCameraName = camera.name || 'Camera';
                try {
                    if (typeof camera.updatePreviewCamera === 'function') camera.updatePreviewCamera();
                } catch (error) {
                    log('The linked camera could not update the preview: '
                        + (error && error.message || error), 'bad');
                }
                return true;
            }
            state.linkedCameraName = '';
            if (state.linkedCameraActive) {
                // The user disabled Link Camera to Preview while ADS was open: restore the normal
                // weapon framing instead of leaving the preview at the camera's last position.
                state.linkedCameraActive = false;
                const preview = global.Preview && global.Preview.selected;
                if (preview && preview.controls) preview.controls.unlinked = false;
                frameCamera();
            }
            return false;
        }

        function removeRoot() {
            if (state.root && state.root.parent) {
                state.root.parent.remove(state.root);
            }
            state.root = null;
            state.clone = null;
        }

        function frameCameraInternal() {
            if (!state.root || !global.THREE || !global.Preview || !global.Preview.selected) return;
            const placements = state.placement || computePlacements();
            const box = new global.THREE.Box3();
            [placements.hip.placement, placements.aiming.placement].forEach(placement => {
                setRootPlacement(placement);
                box.union(new global.THREE.Box3().setFromObject(state.root));
            });
            setRootPlacement(placements.blended);
            if (box.isEmpty()) return;
            const center = box.getCenter(new global.THREE.Vector3());
            const size = box.getSize(new global.THREE.Vector3());
            const extent = Math.max(size.x, size.y, size.z, 12);
            const position = [
                center.x + Math.max(size.x * 0.25, 3),
                center.y + Math.max(size.y * 0.35, 4),
                center.z + extent * 1.25
            ];
            try {
                global.Preview.selected.loadAnglePreset({
                    position,
                    target: [center.x, center.y, center.z],
                    projection: 'perspective',
                    zoom: 1
                });
            } catch (ignored) { /* preview camera unavailable */ }
        }

        function resample() {
            const animation = selectedAnimation();
            state.sample = sampleAnimation(animation, state.time);
            captureRetentionHistory(state.sample);
            const length = animation ? Math.max(0, Number(animation.length) || 0) : 0;
            if (state.time > length) state.time = length;
        }

        function buildScene() {
            removeRoot();
            const project = global.Project;
            const model = project && project.model_3d;
            if (!model || !global.THREE || !global.Canvas || !global.Canvas.scene) {
                state.report = null;
                state.warnings = ['This project has no Blockbench 3D model to preview.'];
                return false;
            }
            const THREE = global.THREE;
            const staleRoot = global.Canvas.scene.getObjectByName('arg_ads_preview_root');
            if (staleRoot && staleRoot.parent) staleRoot.parent.remove(staleRoot);
            state.root = new THREE.Group();
            state.root.name = 'arg_ads_preview_root';
            state.clone = model.clone(true);
            state.clone.name = 'arg_ads_preview_model';
            state.clone.position.set(0, 0, 0);
            state.clone.rotation.set(0, 0, 0);
            state.clone.scale.set(1, 1, 1);
            state.clone.visible = true;
            state.root.add(state.clone);
            global.Canvas.scene.add(state.root);

            rebuildGroups();
            resetCloneBones();
            resample();
            applyPreview();
            if (!syncLinkedCamera()) {
                const preview = global.Preview && global.Preview.selected;
                if (preview && preview.controls) preview.controls.unlinked = false;
                frameCamera();
            }
            return true;
        }


        function enter() {
            if (state.active) return true;
            if (!ARGWO.argProject || !ARGWO.argProject.isArgProject(global.Project)
                || !global.Format || global.Format.id !== 'bedrock') {
                log('ARG ADS requires an ARG Weaponry Bedrock Entity project.', 'bad');
                return false;
            }
            state.active = true;
            state.playing = false;
            state.linkedCameraActive = false;
            state.linkedCameraName = '';
            state.playbackLastMillis = 0;
            state.playbackUiLastMillis = 0;
            if (ARGWO.argProject) ARGWO.argProject.mark(global.Project);
            saveSnapshot();
            const projectUuid = global.Project.uuid || global.Project.name || '';
            if (state.projectUuid !== projectUuid) {
                // Retention and clip state belong to one project; never leak them into another tab.
                state.projectUuid = projectUuid;
                state.animationUuid = '';
                state.poseMode = 'animation';
                state.time = 0;
                state.retentionSource = 'auto';
                state.lockedRetention = null;
                state.lastAdsRetention = null;
                state.lastReloadRetention = null;
            }
            const model = global.Project.model_3d;
            if (model) model.visible = false;
            if (global.Canvas) global.Canvas.show_gizmos = false;
            if (global.three_grid) global.three_grid.visible = false;
            if (global.Canvas && global.Canvas.ground_plane) global.Canvas.ground_plane.visible = false;

            if (state.poseMode !== 'rest' && !state.animationUuid) {
                const animations = global.Animation && global.Animation.all || [];
                const idle = animations.find(animation => /idle/i.test(animation.name)) || animations[0];
                state.animationUuid = idle ? idle.uuid : '';
                state.poseMode = idle ? 'animation' : 'rest';
                state.time = 0;
            }
            let built = false;
            try {
                built = buildScene();
            } catch (error) {
                state.warnings = ['Could not build the ARG ADS preview: '
                    + (error && error.message || error)];
                log(state.warnings[0], 'bad');
            }
            if (runtime && runtime.openAdsPanel) runtime.openAdsPanel();
            log(built
                ? 'ARG ADS preview active. The original model is hidden; the preview clone is temporary.'
                : 'ARG ADS opened, but there is no 3D model to preview.',
                built ? 'good' : 'bad');
            refresh();
            return built;
        }

        function leave() {
            if (!state.active) return;
            removeRoot();
            restoreSnapshot();
            state.active = false;
            state.playing = false;
            state.linkedCameraActive = false;
            state.linkedCameraName = '';
            state.playbackLastMillis = 0;
            state.playbackUiLastMillis = 0;
            state.sample = null;
            state.corrected = null;
            state.placement = null;
            state.report = null;
            state.warnings = [];
            refresh();
        }

        function onProjectChanged() {
            const project = global.Project;
            const isArg = Boolean(ARGWO.argProject && ARGWO.argProject.isArgProject(project));
            if (!state.active) {
                // If a non-ARG tab is selected while this mode was somehow active, return to Edit.
                if (!isArg && global.Modes && global.Modes[ARGWO.ADS_MODE_ID]
                    && global.Modes.options && global.Modes.options.edit) {
                    try { global.Modes.options.edit.select(); } catch (ignored) { /* no project */ }
                }
                return;
            }
            // ARG ADS belongs to one project. Restore that project's scene before the next tab takes
            // over, then hand control back to the native Edit mode for the newly selected project.
            try { leave(); } catch (error) { state.active = false; }
            if (global.Modes && global.Modes.options && global.Modes.options.edit) {
                try { global.Modes.options.edit.select(); } catch (ignored) { /* no project */ }
            }
        }

        function onModelEdited() {
            if (state.active) refreshPreview();
        }

        /**
         * Per-frame ADS hook: keeps a Cameras-plugin link live and advances preview playback.
         * Blockbench dispatches render_frame once for every rendered frame.
         */
        function onRenderFrame() {
            if (!state.active) return;
            syncLinkedCamera();
            advancePlayback();
        }

        function register() {
            if (state.mode || typeof global.Mode !== 'function') return;
            if (typeof global.Tool === 'function') {
                state.tool = new global.Tool(ARGWO.ADS_TOOL_ID, {
                    name: 'ARG ADS Inspect',
                    description: 'Read-only inspection tool for the ARG ADS preview.',
                    icon: ARGWO.ADS_ICON,
                    category: 'navigate',
                    modes: [ARGWO.ADS_MODE_ID],
                    selectElements: false,
                    cursor: 'default'
                });
            }
            state.mode = new global.Mode(ARGWO.ADS_MODE_ID, {
                name: 'ARG ADS',
                icon: ARGWO.ADS_ICON,
                category: 'navigate',
                selectElements: false,
                hidden_node_types: ['cube', 'mesh', 'texture_mesh'],
                default_tool: state.tool ? ARGWO.ADS_TOOL_ID : undefined,
                condition: () => Boolean(ARGWO.argProject
                    && ARGWO.argProject.isArgProject(global.Project)
                    && global.Project && global.Format && global.Format.id === 'bedrock'),
                onSelect: () => enter(),
                onUnselect: () => leave()
            });
            if (global.Blockbench && global.Blockbench.on) {
                state.listeners.push(global.Blockbench.on('select_project new_project close_project', onProjectChanged));
                state.listeners.push(global.Blockbench.on('finish_edit undo redo', onModelEdited));
                state.listeners.push(global.Blockbench.on('render_frame', onRenderFrame));
            }
            refresh();
        }

        function dispose() {
            if (state.active) {
                try { leave(); } catch (error) { state.active = false; }
            }
            state.listeners.forEach(handle => {
                try { handle.delete(); } catch (ignored) { /* already removed */ }
            });
            state.listeners = [];
            if (state.mode) {
                try {
                    if (global.Modes && global.Modes.options && global.Modes.options.edit
                        && global.Mode && global.Mode.selected === state.mode) {
                        global.Modes.options.edit.select();
                    }
                } catch (ignored) { /* no project */ }
                try { state.mode.delete(); } catch (ignored) { /* already removed */ }
                state.mode = null;
            }
            if (state.tool) {
                try { state.tool.delete(); } catch (ignored) { /* already removed */ }
                state.tool = null;
            }
        }


        function applyAndRefresh() {
            if (state.active) applyPreview();
            refresh();
        }

        function setProgress(value) {
            state.progress = math.clamp01(value);
            applyAndRefresh();
        }

        function setTime(value) {
            const animation = selectedAnimation();
            const length = animation ? Math.max(0, Number(animation.length) || 0) : 0;
            // Manual scrubbing takes control away from playback; the Play button resumes from here.
            state.playing = false;
            state.time = Math.max(0, Math.min(length, Number(value) || 0));
            if (animation) {
                resample();
                applyAndRefresh();
            } else {
                refresh();
            }
        }

        /**
         * Starts or pauses preview playback. Playback uses Blockbench's native animation sampling in
         * resample()/sampleAnimation(); no keyframes or project data are modified.
         */
        function setPlaying(value) {
            const animation = selectedAnimation();
            if (!animation) {
                state.playing = false;
                log('Select an animation before starting playback.', 'neutral');
                refresh();
                return;
            }
            const length = Math.max(0, Number(animation.length) || 0);
            if (value && state.time >= length && length > 0) {
                state.time = 0;
            }
            state.playing = Boolean(value) && length > 0;
            state.playbackLastMillis = nowMillis();
            state.playbackUiLastMillis = 0;
            if (state.active) {
                resample();
                applyAndRefresh();
            } else {
                refresh();
            }
        }

        function togglePlayback() {
            setPlaying(!state.playing);
        }

        function restartPlayback() {
            const animation = selectedAnimation();
            if (!animation) return;
            state.time = 0;
            state.playing = true;
            state.playbackLastMillis = nowMillis();
            state.playbackUiLastMillis = 0;
            if (state.active) {
                resample();
                applyAndRefresh();
            } else {
                refresh();
            }
        }

        /** Advances playback by the real elapsed time, honoring the clip's Blockbench loop mode. */
        function advancePlayback() {
            if (!state.active || !state.playing) return;
            const animation = selectedAnimation();
            if (!animation) {
                state.playing = false;
                refresh();
                return;
            }
            const length = Math.max(0, Number(animation.length) || 0);
            if (!(length > 0)) {
                state.playing = false;
                refresh();
                return;
            }
            const now = nowMillis();
            const delta = Math.min(0.1, Math.max(0, (now - state.playbackLastMillis) / 1000));
            state.playbackLastMillis = now;
            state.time += delta;
            if (animation.loop === 'loop') {
                state.time %= length;
            } else if (state.time >= length) {
                state.time = length;
                state.playing = false;
            }
            resample();
            applyPreview();
            if (now - state.playbackUiLastMillis >= 50 || !state.playing) {
                state.playbackUiLastMillis = now;
                refresh();
            }
        }

        function setAnimation(uuid) {
            const animation = uuid
                ? (global.Animation && global.Animation.all || []).find(item => item.uuid === uuid) : null;
            state.animationUuid = animation ? animation.uuid : '';
            state.poseMode = animation ? 'animation' : 'rest';
            state.time = 0;
            state.playing = false;
            state.playbackLastMillis = 0;
            state.playbackUiLastMillis = 0;
            // A new reload must never inherit a previous reload's locked retention.
            if (animation && math.clipKind(animation.name) === 'reload'
                && state.retentionSource === 'locked') {
                state.lockedRetention = null;
                state.retentionSource = 'auto';
            }
            if (state.active) {
                resample();
                applyAndRefresh();
            } else {
                refresh();
            }
        }

        function setRetentionSource(source) {
            state.retentionSource = ['auto', 'clip', 'locked'].includes(source) ? source : 'auto';
            if (state.retentionSource === 'locked' && !state.lockedRetention) {
                log('No reload retention is locked yet.', 'bad');
            }
            if (state.active) applyAndRefresh();
            else refresh();
        }

        function setCameraEnabled(value) {
            state.cameraEnabled = Boolean(value);
            if (state.active) applyAndRefresh();
            else refresh();
        }

        function setCameraRetentionMode(mode) {
            state.cameraRetentionMode = mode === 'modifier' ? 'modifier' : 'ads_offset';
            if (state.active) applyAndRefresh();
            else refresh();
        }

        function setCameraModifier(value) {
            state.cameraModifier = math.clamp01(value);
            if (state.active) applyAndRefresh();
            else refresh();
        }

        function lockReloadRetention() {
            const animation = selectedAnimation();
            const offset = state.sample && state.sample.bones && state.sample.bones[math.ADS_OFFSET_BONE];
            if (!animation || math.clipKind(animation.name) !== 'reload' || !offset) {
                log('Select a reload animation that animates ads_offset before locking its retention.', 'bad');
                return false;
            }
            state.lockedRetention = cloneSample(offset);
            state.retentionSource = 'locked';
            log('Locked the reload-authored ads_offset retention for the return transition preview.', 'good');
            applyAndRefresh();
            return true;
        }

        function clearLockedRetention() {
            state.lockedRetention = null;
            if (state.retentionSource === 'locked') state.retentionSource = 'auto';
            log('Cleared the locked reload retention.', 'neutral');
            applyAndRefresh();
        }

        function resetPreview() {
            state.progress = 0;
            state.time = 0;
            state.playing = false;
            state.playbackLastMillis = 0;
            state.playbackUiLastMillis = 0;
            state.retentionSource = 'auto';
            state.lockedRetention = null;
            state.lastAdsRetention = null;
            state.lastReloadRetention = null;
            state.cameraEnabled = true;
            state.cameraRetentionMode = 'ads_offset';
            state.cameraModifier = 0.5;
            const animations = global.Animation && global.Animation.all || [];
            const idle = animations.find(animation => /idle/i.test(animation.name)) || animations[0];
            state.animationUuid = idle ? idle.uuid : '';
            state.poseMode = idle ? 'animation' : 'rest';
            if (state.active) {
                resample();
                applyAndRefresh();
            } else refresh();
            log('ARG ADS preview reset.', 'neutral');
        }

        function returnToDefaultPose() {
            state.animationUuid = '';
            state.poseMode = 'rest';
            state.time = 0;
            state.playing = false;
            state.playbackLastMillis = 0;
            state.playbackUiLastMillis = 0;
            state.progress = 0;
            state.retentionSource = 'auto';
            if (state.active) {
                resample();
                applyAndRefresh();
            } else refresh();
            log('Showing the authored default pose.', 'neutral');
        }

        function refreshPreview() {
            if (!state.active) {
                refresh();
                return;
            }
            try {
                buildScene();
            } catch (error) {
                state.warnings = ['Could not refresh the ARG ADS preview: '
                    + (error && error.message || error)];
                log(state.warnings[0], 'bad');
            }
            refresh();
        }

        function inspect() {
            const animation = selectedAnimation();
            return {
                active: state.active,
                progress: state.progress,
                animationUuid: state.animationUuid,
                poseMode: state.poseMode,
                time: state.time,
                animationLength: animation ? Math.max(0, Number(animation.length) || 0) : 0,
                playing: state.playing,
                cameraLink: cameraLinkInfo(),
                retentionSource: state.retentionSource,
                hasLockedRetention: Boolean(state.lockedRetention),
                cameraEnabled: state.cameraEnabled,
                cameraRetentionMode: state.cameraRetentionMode,
                cameraModifier: state.cameraModifier,
                modeSelected: Boolean(global.Modes && global.Modes[ARGWO.ADS_MODE_ID]),
                report: state.report,
                warnings: state.warnings.slice(),
                lastMessage: state.lastMessage,
                lastTone: state.lastTone,
                animations: (global.Animation && global.Animation.all || []).map(item => ({
                    uuid: item.uuid,
                    name: item.name,
                    length: Math.max(0, Number(item.length) || 0)
                }))
            };
        }

        return {
            state,
            enter,
            leave,
            open() {
                if (!ARGWO.argProject || !ARGWO.argProject.isArgProject(global.Project)) {
                    log('This is not an ARG Weaponry project.', 'bad');
                    return false;
                }
                if (!global.Modes || !global.Modes.options || !global.Modes.options[ARGWO.ADS_MODE_ID]) {
                    log('ARG ADS mode is unavailable.', 'bad');
                    return false;
                }
                global.Modes.options[ARGWO.ADS_MODE_ID].select();
                if (runtime && runtime.openAdsPanel) runtime.openAdsPanel();
                return true;
            },
            close() {
                if (global.Modes && global.Modes.options && global.Modes.options.edit) {
                    global.Modes.options.edit.select();
                }
            },
            register,
            dispose,
            setProgress,
            setHipFire() { setProgress(0); },
            setAds() { setProgress(1); },
            setTime,
            setAnimation,
            setPlaying,
            togglePlayback,
            restartPlayback,
            setRetentionSource,
            setCameraEnabled,
            setCameraRetentionMode,
            setCameraModifier,
            lockReloadRetention,
            clearLockedRetention,
            resetPreview,
            returnToDefaultPose,
            refreshPreview,
            inspect,
            isActive() { return state.active; }
        };
    }

    ARGWO.createAdsWorkspace = create;
})(typeof globalThis !== 'undefined' ? globalThis : this);

