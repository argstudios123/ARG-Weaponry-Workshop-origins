/*
 * Pure optic-role resolution.
 *
 * The resolver never touches Blockbench objects. It receives a plain snapshot of the outliner
 * (ids, names, types, parent/child relations, geometry and camera flags) and decides which nodes
 * play which role. Because it is pure it can be tested against synthetic hierarchies without
 * launching the application.
 *
 * Rules of engagement:
 *   - names are hints, not proof; structural checks (parent/child, geometry presence) are required
 *   - two equally good candidates make a role ambiguous and block the write operation
 *   - when nothing is found the role is reported as missing with the reason
 */
(function (global) {
    'use strict';

    const OAT = global.OAT = global.OAT || {};
    const C = OAT.constants;

    const PATTERNS = Object.freeze({
        view: /^(scope[_\-\s]?view|aiming[_\-\s]?view|aim[_\-\s]?view|ads[_\-\s]?view|default[_\-\s]?view|scope[_\-\s]?camera|views?|camera|cam)$/i,
        camera: /^((scope|optic|aim(ing)?)[_\-\s]?)?(camera|cam)$|(^|[_\-\s])(camera|cam)($|[_\-\s])/i,
        overlay: /overlay|reticle[_\-\s]?(plane|panel|sheet|quad|overlay)|lens[_\-\s]?(plane|glass|quad)|(^|[_\-\s])(glass|lens)([_\-\s]|$)/i,
        ring: /(^|[_\-\s])ring($|[_\-\s])|_ring\b|ring_/i,
        aperture: /aperture|objective[_\-\s]?lens|ocular|front[_\-\s]?lens|scope[_\-\s]?tube/i,
        reticle: /reticle|cross[_\-\s]?hair|aim[_\-\s]?point|red[_\-\s]?dot|(^|[_\-\s])dot([_\-\s]|$)|center[_\-\s]?dot/i,
        scopeRoot: /scope|optic|sight|scope[_\-\s]?body|weapon[_\-\s]?optic/i
    });

    const PRIORITY = Object.freeze(['reticle', 'overlay', 'aperture', 'ring']);

    function isGroupNode(node) {
        return Boolean(node && node.isGroup);
    }

    function createIndex(nodes) {
        const byId = Object.create(null);
        const children = Object.create(null);
        const roots = [];
        for (const node of nodes || []) {
            if (!node || typeof node.id !== 'string') continue;
            byId[node.id] = node;
            children[node.id] = [];
        }
        for (const node of nodes || []) {
            if (!byId[node.id]) continue;
            const parentId = node.parentId;
            if (typeof parentId === 'string' && byId[parentId]) {
                children[parentId].push(node.id);
            } else {
                roots.push(node.id);
            }
        }
        return { byId, children, roots };
    }

    function ancestorChain(index, id) {
        const chain = [];
        let current = index.byId[id];
        let guard = 0;
        while (current && typeof current.parentId === 'string' && index.byId[current.parentId] && guard++ < 512) {
            current = index.byId[current.parentId];
            chain.push(current.id);
        }
        return chain;
    }

    function pathOf(index, id) {
        const names = [index.byId[id] ? (index.byId[id].name || index.byId[id].type) : id];
        for (const ancestorId of ancestorChain(index, id)) {
            const node = index.byId[ancestorId];
            names.unshift(node.name || node.type);
        }
        return names.join('/');
    }

    function depthOf(index, id) {
        return ancestorChain(index, id).length;
    }

    function collectSubtree(index, id, output, includeSelf) {
        const list = output || [];
        if (!index.byId[id]) return list;
        if (includeSelf) list.push(id);
        const stack = index.children[id].slice();
        let guard = 0;
        while (stack.length && guard++ < 100000) {
            const next = stack.shift();
            list.push(next);
            const kids = index.children[next];
            if (kids && kids.length) stack.unshift(...kids);
        }
        return list;
    }

    function isInsideSubtree(index, id, ancestorId) {
        if (id === ancestorId) return true;
        return ancestorChain(index, id).includes(ancestorId);
    }

    function lowestCommonAncestor(index, ids) {
        const present = (ids || []).filter(id => index.byId[id]);
        if (!present.length) return null;
        if (present.length === 1) return present[0];
        let chain = [present[0]].concat(ancestorChain(index, present[0]));
        for (const id of present.slice(1)) {
            const candidateChain = new Set([id].concat(ancestorChain(index, id)));
            chain = chain.filter(candidateId => candidateChain.has(candidateId));
            if (!chain.length) return null;
        }
        return chain.length ? chain[0] : null;
    }

    function makeRole(status, node, index, extra) {
        const base = { status, id: null, name: null, path: null };
        if (node) {
            base.id = node.id;
            base.name = node.name || node.type;
            base.path = pathOf(index, node.id);
        }
        return Object.assign(base, extra || {});
    }

    function matches(node, key) {
        const name = String(node && node.name || '');
        return Boolean(name) && PATTERNS[key].test(name);
    }

    function hasGeometryDescendant(index, id) {
        const scope = id ? collectSubtree(index, id, null, false) : Object.keys(index.byId);
        return scope.some(candidateId => {
            const node = index.byId[candidateId];
            return node && !isGroupNode(node) && node.hasGeometry;
        });
    }

    /**
     * Chooses the best candidate. Returns {node, ambiguous, candidates}.
     * Identical top scores mean the role is ambiguous; no candidate is picked by chance.
     */
    function chooseNode(index, candidateIds, score) {
        if (!candidateIds.length) return { node: null, ambiguous: false, candidates: [] };
        const scored = candidateIds.map(id => ({ id, score: score(index.byId[id], id, index) }));
        scored.sort((a, b) => {
            const left = a.score.join('|');
            const right = b.score.join('|');
            if (left < right) return -1;
            if (left > right) return 1;
            return 0;
        });
        const best = scored[0];
        const ties = scored.filter(entry => entry.score.join('|') === best.score.join('|'));
        return {
            node: index.byId[best.id],
            ambiguous: ties.length > 1,
            candidates: scored.map(entry => entry.id)
        };
    }

    function rankContainer(node, id, index) {
        return [isGroupNode(node) ? '0' : '1', String(depthOf(index, id)).padStart(4, '0')];
    }

    function rankElement(node, id, index) {
        return [isGroupNode(node) ? '1' : '0', String(depthOf(index, id)).padStart(4, '0')];
    }

    /** Resolves the camera/view anchor. The camera transform is the optical-axis reference. */
    function resolveCamera(index, nodes) {
        const cameraElements = nodes.filter(node => node.isCamera);
        const viewGroups = nodes.filter(node => isGroupNode(node) && matches(node, 'view'));
        const namedView = viewGroups.filter(node => /^scope[_\-\s]?view$/i.test(node.name || ''));
        const preferredViews = namedView.length ? namedView : viewGroups.filter(view => {
            const subtree = collectSubtree(index, view.id, null, false);
            return subtree.some(id => index.byId[id].isCamera || matches(index.byId[id], 'camera'));
        });

        let view = null;
        if (preferredViews.length === 1) {
            view = preferredViews[0];
        } else if (preferredViews.length > 1) {
            const picked = chooseNode(index, preferredViews.map(node => node.id),
                (node, id) => [String(depthOf(index, id)).padStart(4, '0')]);
            if (picked.ambiguous) {
                return {
                    view: makeRole('ambiguous', null, index, {
                        reason: 'Multiple view groups match: ' + picked.candidates
                            .map(id => pathOf(index, id)).join(', ')
                    }),
                    camera: makeRole('ambiguous', null, index, { reason: 'The view group is ambiguous.' })
                };
            }
            view = picked.node;
        }
        if (!view && viewGroups.length) view = viewGroups[0];

        const cameraInView = view
            ? collectSubtree(index, view.id, null, true)
                .map(id => index.byId[id])
                .filter(node => node.isCamera)
            : [];
        if (cameraInView.length === 1) {
            return {
                view: makeRole('found', view, index),
                camera: makeRole('found', cameraInView[0], index, { kind: 'camera-element' })
            };
        }
        if (cameraInView.length > 1) {
            return {
                view: makeRole('found', view, index),
                camera: makeRole('ambiguous', null, index, {
                    reason: 'Multiple camera elements inside ' + pathOf(index, view.id) + ': '
                        + cameraInView.map(node => node.name).join(', ')
                })
            };
        }

        if (view) {
            const namedCamera = collectSubtree(index, view.id, null, false)
                .map(id => index.byId[id])
                .filter(node => matches(node, 'camera'));
            if (namedCamera.length === 1) {
                const node = namedCamera[0];
                const kind = isGroupNode(node) ? 'camera-group' : 'camera-node';
                return { view: makeRole('found', view, index), camera: makeRole('found', node, index, { kind }) };
            }
            if (namedCamera.length > 1) {
                const picked = chooseNode(index, namedCamera.map(node => node.id),
                    (node, id) => [String(depthOf(index, id)).padStart(4, '0')]);
                if (!picked.ambiguous) {
                    const kind = isGroupNode(picked.node) ? 'camera-group' : 'camera-node';
                    return {
                        view: makeRole('found', view, index),
                        camera: makeRole('found', picked.node, index, { kind })
                    };
                }
                return {
                    view: makeRole('found', view, index),
                    camera: makeRole('ambiguous', null, index, {
                        reason: 'Multiple camera-named children inside ' + pathOf(index, view.id)
                    })
                };
            }
            return {
                view: makeRole('found', view, index),
                camera: makeRole('found', view, index, {
                    kind: 'view-group',
                    reason: 'No camera object is parented to this bone; its pivot and rotation define the axis.'
                })
            };
        }

        if (cameraElements.length === 1) {
            return {
                view: makeRole('missing', null, index, { reason: 'No view bone; using the camera element directly.' }),
                camera: makeRole('found', cameraElements[0], index, { kind: 'camera-element' })
            };
        }
        if (cameraElements.length > 1) {
            return {
                view: makeRole('missing', null, index, { reason: 'No view bone.' }),
                camera: makeRole('ambiguous', null, index, {
                    reason: 'Multiple camera elements in the model: '
                        + cameraElements.map(node => pathOf(index, node.id)).join(', ')
                })
            };
        }
        return {
            view: makeRole('missing', null, index, {
                reason: 'No bone or group named like a view/camera was found.'
            }),
            camera: makeRole('missing', null, index, {
                reason: 'No camera element, camera bone or view bone was found.'
            })
        };
    }

    /** Resolves the optic root: the group that owns the scope components. */
    function resolveOpticRoot(index, nodes, options) {
        const selected = (options && options.selectedIds || []).filter(id => index.byId[id]);
        const componentIds = nodes
            .filter(node => matches(node, 'overlay')
                || (matches(node, 'aperture') && !matches(node, 'ring'))
                || matches(node, 'ring'))
            .map(node => node.id);

        if (selected.length) {
            const selectionRoot = lowestCommonAncestor(index, selected);
            if (selectionRoot && (hasGeometryDescendant(index, selectionRoot) || componentIds.length === 0
                || componentIds.some(id => isInsideSubtree(index, id, selectionRoot)))) {
                return { id: selectionRoot, fromSelection: true };
            }
        }

        const parents = componentIds
            .map(id => index.byId[id] && typeof index.byId[id].parentId === 'string' ? index.byId[id].parentId : null)
            .filter(Boolean);
        if (parents.length) {
            const root = lowestCommonAncestor(index, parents);
            if (root) return { id: root, fromSelection: false };
        }
        if (componentIds.length) {
            const single = componentIds[0];
            const parentId = index.byId[single] && index.byId[single].parentId;
            return { id: typeof parentId === 'string' ? parentId : single, fromSelection: false };
        }

        const scopeGroups = nodes.filter(node => isGroupNode(node) && matches(node, 'scopeRoot'));
        if (scopeGroups.length === 1) return { id: scopeGroups[0].id, fromSelection: false };
        return { id: null, fromSelection: false };
    }

    function roleCandidates(index, nodes, scopeIds, predicate) {
        const ids = nodes
            .filter(node => scopeIds.includes(node.id))
            .filter(predicate)
            .map(node => node.id);
        // A node inside another candidate of the same role is part of that candidate, not a rival.
        return ids.filter(id => !ids.some(other => other !== id && isInsideSubtree(index, id, other)));
    }

    function isReticleOverlayName(node) {
        const name = String(node && node.name || '');
        return /overlay/i.test(name) && /reticle/i.test(name);
    }

    function resolveAlignmentRoles(snapshot, options) {
        const opts = options || {};
        const nodes = (snapshot && Array.isArray(snapshot.nodes)) ? snapshot.nodes : [];
        const index = createIndex(nodes);
        const cameraInfo = resolveCamera(index, nodes);
        const roles = { camera: cameraInfo.camera, view: cameraInfo.view };
        const warnings = [];
        const blocking = [];

        const root = resolveOpticRoot(index, nodes, { selectedIds: opts.selectedIds });
        let scopeIds = root.id ? collectSubtree(index, root.id, null, true) : Object.keys(index.byId);
        if (root.id && roles.view && roles.view.id) {
            // The view branch is the reference, never a scope component to move.
            scopeIds = scopeIds.filter(id => !isInsideSubtree(index, id, roles.view.id));
        }
        roles.root = root.id
            ? makeRole('found', index.byId[root.id], index, { fromSelection: root.fromSelection })
            : makeRole('found', null, index, { name: 'Whole model', path: '(model)' });

        function resolveSimple(key, predicate) {
            const ids = roleCandidates(index, nodes, scopeIds, predicate);
            if (!ids.length) {
                return makeRole('missing', null, index, { reason: 'No node name matches ' + key + '.' });
            }
            const picked = chooseNode(index, ids,
                key === 'overlay' || key === 'ring' ? rankContainer : rankElement);
            if (picked.ambiguous) {
                return makeRole('ambiguous', null, index, {
                    candidates: picked.candidates.map(id => pathOf(index, id)),
                    reason: 'More than one node matches ' + key + ': '
                        + picked.candidates.map(id => pathOf(index, id)).join(', ')
                });
            }
            return makeRole('found', picked.node, index, { candidateCount: picked.candidates.length });
        }

        roles.ring = resolveSimple('ring', node => matches(node, 'ring') && !matches(node, 'reticle'));
        roles.aperture = resolveSimple('aperture', node =>
            matches(node, 'aperture') && !matches(node, 'ring') && !matches(node, 'overlay'));
        roles.overlay = resolveSimple('overlay', node => matches(node, 'overlay'));

        const reticleIds = roleCandidates(index, nodes, scopeIds,
            node => matches(node, 'reticle') && !isReticleOverlayName(node));
        if (reticleIds.length === 1) {
            roles.reticle = makeRole('found', index.byId[reticleIds[0]], index, { via: 'dedicated' });
        } else if (reticleIds.length > 1) {
            const picked = chooseNode(index, reticleIds, rankElement);
            roles.reticle = picked.ambiguous
                ? makeRole('ambiguous', null, index, {
                    candidates: picked.candidates.map(id => pathOf(index, id)),
                    reason: 'More than one reticle candidate: '
                        + picked.candidates.map(id => pathOf(index, id)).join(', ')
                })
                : makeRole('found', picked.node, index, { via: 'dedicated' });
        } else if (roles.overlay.status === 'found') {
            const overlayNode = index.byId[roles.overlay.id];
            const overlayGeometry = collectSubtree(index, roles.overlay.id, null, !overlayNode.isGroup)
                .map(id => index.byId[id])
                .filter(node => node && !isGroupNode(node) && node.hasGeometry);
            if (overlayGeometry.length === 1) {
                const node = overlayGeometry[0];
                const isSelf = node.id === roles.overlay.id;
                roles.reticle = makeRole('found', node, index, {
                    via: isSelf ? 'overlay-itself' : 'overlay-geometry',
                    reason: isSelf
                        ? 'The overlay element is itself the reticle geometry.'
                        : 'The overlay owns exactly one geometry element, so it is both lens and reticle.'
                });
            } else if (overlayGeometry.length === 0) {
                roles.reticle = makeRole('missing', null, index, {
                    reason: 'The overlay has no child geometry to center.'
                });
            } else {
                roles.reticle = makeRole('ambiguous', null, index, {
                    reason: 'The overlay owns ' + overlayGeometry.length
                        + ' geometry elements and no reticle node, so the reticle cannot be identified'
                        + ' without guessing.'
                });
            }
        } else {
            roles.reticle = makeRole('missing', null, index, {
                reason: 'No reticle node and no overlay was found.'
            });
        }

        for (const key of ['camera', 'overlay', 'reticle']) {
            const role = roles[key];
            if (role.status === 'missing') {
                blocking.push(C.ROLE_LABELS[key] + ' was not found: ' + (role.reason || 'unknown reason'));
            }
            if (role.status === 'ambiguous') {
                blocking.push(C.ROLE_LABELS[key] + ' is ambiguous: ' + (role.reason || 'unknown reason'));
            }
        }
        for (const key of ['aperture', 'ring']) {
            const role = roles[key];
            if (role.status === 'ambiguous') {
                blocking.push(C.ROLE_LABELS[key] + ' is ambiguous: ' + (role.reason || 'unknown reason'));
            } else if (role.status === 'missing') {
                warnings.push(C.ROLE_LABELS[key] + ' was not found and will not be aligned.');
            }
        }
        if (roles.reticle.status === 'found' && roles.reticle.via === 'overlay-geometry') {
            warnings.push('The reticle is the overlay geometry; centering the overlay also centers the reticle.');
        }
        if (roles.camera.status === 'found' && roles.camera.kind === 'view-group') {
            warnings.push('The optical axis is derived from the ' + roles.view.name
                + ' bone pivot and rotation because it has no camera child.');
        }

        return {
            ok: blocking.length === 0,
            roles,
            rootId: root.id,
            scopeIds,
            blocking,
            warnings,
            axisAnchorId: roles.camera.status === 'found' ? roles.camera.id : null
        };
    }

    OAT.roles = Object.freeze({
        PATTERNS,
        PRIORITY,
        createIndex,
        ancestorChain,
        pathOf,
        depthOf,
        collectSubtree,
        isInsideSubtree,
        lowestCommonAncestor,
        resolveCamera,
        resolveOpticRoot,
        resolveAlignmentRoles
    });
})(typeof globalThis !== 'undefined' ? globalThis : this);
