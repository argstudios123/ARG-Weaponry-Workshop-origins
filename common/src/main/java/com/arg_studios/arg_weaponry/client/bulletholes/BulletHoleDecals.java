package com.arg_studios.arg_weaponry.client.bulletholes;

import com.arg_studios.arg_weaponry.config.ArgConfig;
import com.arg_studios.arg_weaponry.weapon.bulletholes.BulletHoleBudget;
import com.arg_studios.arg_weaponry.weapon.bulletholes.BulletHoleConfiguration;
import com.arg_studios.arg_weaponry.weapon.bulletholes.BulletHoleConfigurations;
import com.arg_studios.arg_weaponry.weapon.bulletholes.BulletHoleDepthLayers;
import com.arg_studios.arg_weaponry.weapon.bulletholes.BulletHoleInvalidation;
import com.arg_studios.arg_weaponry.weapon.bulletholes.BulletHoleOverlap;
import com.arg_studios.arg_weaponry.weapon.bulletholes.BulletHolePlacement;
import com.arg_studios.arg_weaponry.weapon.bulletholes.BulletHolePositionIndex;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * The client-side store, lifetime manager and renderer of bullet-hole decals.
 *
 * <p>Decals are not entities, block entities or chunk attachments. One impact adds one small value object to this store,
 * and the renderer submits all visible quads in one pass per render type. The store enforces the configured per-chunk
 * limit, the configured lifetime and a global safety cap. It drops a block's decals immediately when the client receives a
 * block update for that exact position, and it also drops everything at once when the world changes or the global switch
 * is turned off.</p>
 */
public final class BulletHoleDecals {

    private static final int MAX_GLOBAL_DECALS = 4096;
    private static final int SWEEP_INTERVAL_TICKS = 20;

    private static final LinkedHashSet<BulletHoleDecal> ALL_DECALS = new LinkedHashSet<>();
    private static final Map<Long, ArrayDeque<BulletHoleDecal>> BY_CHUNK = new HashMap<>();
    private static final BulletHolePositionIndex<BulletHoleDecal> BY_POSITION = new BulletHolePositionIndex<>();
    private static final Map<String, TagKey<Block>> TAG_CACHE = new HashMap<>();

    private static ClientLevel level;
    private static int sweepTicker;

    private BulletHoleDecals() {
    }

    /**
     * Creates one decal from an impact packet.
     *
     * @param weaponId the weapon item id, used to resolve the content pack's configuration
     * @param pos      the hit block
     * @param face     the hit face
     * @param location the exact hit location
     */
    public static void accept(Identifier weaponId, BlockPos pos, Direction face, Vec3 location) {
        if (!ArgConfig.bulletHolesEnabled()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel currentLevel = minecraft.level;
        if (currentLevel == null || minecraft.player == null || pos == null || face == null || location == null) {
            return;
        }
        BulletHoleConfiguration configuration = BulletHoleConfigurations.forItem(weaponId);
        if (!configuration.enabled()) {
            return;
        }
        if (Vec3.atCenterOf(pos).distanceToSqr(minecraft.player.position())
                > com.arg_studios.arg_weaponry.weapon.bulletholes.BulletHoleDefaults.MAX_IMPACT_DISTANCE
                * com.arg_studios.arg_weaponry.weapon.bulletholes.BulletHoleDefaults.MAX_IMPACT_DISTANCE) {
            return;
        }
        ensureLevel(currentLevel);
        BulletHoleDecal decal = createDecal(currentLevel, pos, face, location, configuration);
        if (decal != null) {
            add(decal, configuration.maxPerChunk());
        }
    }

    /**
     * Runs one client tick: world changes, the global switch and the periodic expiry/support sweep.
     *
     * @param minecraft the client, may be {@code null}
     */
    public static void tick(Minecraft minecraft) {
        ClientLevel currentLevel = minecraft == null ? null : minecraft.level;
        if (currentLevel == null) {
            if (level != null || !ALL_DECALS.isEmpty()) {
                clear();
            }
            return;
        }
        ensureLevel(currentLevel);
        if (!ArgConfig.bulletHolesEnabled()) {
            clear();
            return;
        }
        if (++sweepTicker >= SWEEP_INTERVAL_TICKS) {
            sweepTicker = 0;
            sweep(currentLevel, currentLevel.getGameTime());
        }
    }

    /** Drops every decal and cached world reference. */
    public static void clear() {
        ALL_DECALS.clear();
        BY_CHUNK.clear();
        BY_POSITION.clear();
        level = null;
        sweepTicker = 0;
    }

    private static void ensureLevel(ClientLevel currentLevel) {
        if (level != currentLevel) {
            clear();
            level = currentLevel;
        }
    }

    /**
     * Invalidates every decal attached to one block position immediately after that block changes.
     *
     * <p>Called from the client {@code ClientLevel} block-update hook, which covers local changes, packet-driven block
     * updates, section/multi-block updates, explosions and any modded operation that changes the state. The exact-position
     * index means only decals on this block are examined; decals on neighbouring blocks have different keys and are left
     * alone. A decal is kept only while the replacement state is still an eligible support, the same block, and still
     * exposes the exact collision box the decal was placed on.</p>
     *
     * @param pos      the changed block position
     * @param newState the new block state
     */
    public static void onBlockChanged(BlockPos pos, BlockState newState) {
        if (pos == null || newState == null || BY_POSITION.isEmpty()) {
            return;
        }
        ClientLevel currentLevel = level;
        if (currentLevel == null) {
            currentLevel = Minecraft.getInstance().level;
        }
        if (currentLevel == null) {
            return;
        }
        List<BulletHoleDecal> affected = BY_POSITION.valuesAt(pos.asLong());
        if (affected.isEmpty()) {
            return;
        }

        boolean eligible = com.arg_studios.arg_weaponry.weapon.bulletholes.BulletHoleImpacts
                .isEligibleSupport(newState);
        List<double[]> replacementBoxes = List.of();
        if (eligible) {
            VoxelShape shape = newState.getShape(currentLevel, pos);
            if (!shape.isEmpty()) {
                replacementBoxes = new ArrayList<>();
                for (AABB box : shape.toAabbs()) {
                    replacementBoxes.add(new double[]{box.minX, box.minY, box.minZ,
                            box.maxX, box.maxY, box.maxZ});
                }
            }
        }

        for (BulletHoleDecal decal : affected) {
            boolean sameBlock = newState.getBlock() == decal.block;
            if (BulletHoleInvalidation.shouldRemove(eligible, sameBlock, decal.supportBoxBounds(),
                    replacementBoxes)) {
                remove(decal);
            }
        }
    }

    private static void add(BulletHoleDecal decal, int maxPerChunk) {
        while (ALL_DECALS.size() >= MAX_GLOBAL_DECALS) {
            Iterator<BulletHoleDecal> iterator = ALL_DECALS.iterator();
            if (!iterator.hasNext()) {
                break;
            }
            remove(iterator.next());
        }

        long key = chunkKey(decal.pos);
        ArrayDeque<BulletHoleDecal> bucket = BY_CHUNK.computeIfAbsent(key, ignored -> new ArrayDeque<>());
        int evictions = BulletHoleBudget.evictionsNeeded(bucket.size(), maxPerChunk);
        for (int index = 0; index < evictions; index++) {
            BulletHoleDecal oldest = bucket.peekFirst();
            if (oldest == null) {
                break;
            }
            bucket.removeFirst();
            ALL_DECALS.remove(oldest);
            BY_POSITION.remove(oldest.pos.asLong(), oldest);
        }
        bucket.addLast(decal);
        ALL_DECALS.add(decal);
        BY_POSITION.add(decal.pos.asLong(), decal);
    }

    private static void remove(BulletHoleDecal decal) {
        ALL_DECALS.remove(decal);
        BY_POSITION.remove(decal.pos.asLong(), decal);
        long key = chunkKey(decal.pos);
        ArrayDeque<BulletHoleDecal> bucket = BY_CHUNK.get(key);
        if (bucket != null) {
            bucket.remove(decal);
            if (bucket.isEmpty()) {
                BY_CHUNK.remove(key);
            }
        }
    }

    private static long chunkKey(BlockPos pos) {
        return ((long) (pos.getX() >> 4) & 0xFFFFFFFFL) | (((long) (pos.getZ() >> 4) & 0xFFFFFFFFL) << 32);
    }

    private static long chunkKey(int chunkX, int chunkZ) {
        return ((long) chunkX & 0xFFFFFFFFL) | (((long) chunkZ & 0xFFFFFFFFL) << 32);
    }

    /**
     * Allocates the lowest unused depth layer among the decals the new quad actually overlaps.
     *
     * <p>Decals elsewhere on the same block face are ignored, so they cannot push a new, spatially separate hole away from
     * the surface. Overlap is tested in the face plane with the separating-axis theorem, not by a shared block position or
     * a bounding box alone. The layer is stored in the decal and never recomputed.</p>
     *
     * @param pos        the supporting block
     * @param face       the impacted face
     * @param baseCorners the candidate quad in world coordinates at the base surface offset
     * @return the layer index in {@code 0..MAX_LAYERS-1}
     */
    private static int allocateDepthLayer(BlockPos pos, Direction face, double[] baseCorners) {
        boolean[] used = new boolean[BulletHoleDepthLayers.MAX_LAYERS];
        BulletHolePlacement.Face localFace = BulletHolePlacement.Face.values()[face.ordinal()];
        for (BulletHoleDecal decal : BY_POSITION.valuesAt(pos.asLong())) {
            if (decal.face == face
                    && BulletHoleOverlap.overlaps(baseCorners, decal.corners, localFace)) {
                used[Math.max(0, Math.min(BulletHoleDepthLayers.MAX_LAYERS - 1, decal.depthLayer))] = true;
            }
        }
        return BulletHoleDepthLayers.firstFree(used);
    }

    private static BulletHoleDecal createDecal(ClientLevel level, BlockPos pos, Direction face, Vec3 location,
                                               BulletHoleConfiguration configuration) {
        BlockState state = level.getBlockState(pos);
        if (!com.arg_studios.arg_weaponry.weapon.bulletholes.BulletHoleImpacts.isEligibleSupport(state)) {
            return null;
        }
        VoxelShape shape = state.getShape(level, pos);
        if (shape.isEmpty()) {
            return null;
        }

        Vec3 localHit = location.subtract(pos.getX(), pos.getY(), pos.getZ());
        BulletHolePlacement.Face localFace = BulletHolePlacement.Face.values()[face.ordinal()];
        List<double[]> boxes = new ArrayList<>();
        for (AABB box : shape.toAabbs()) {
            boxes.add(new double[]{box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ});
        }
        double[] faceBox = BulletHolePlacement.selectFaceBox(boxes, localFace,
                localHit.x, localHit.y, localHit.z);
        if (faceBox == null) {
            return null;
        }

        double angle = randomAngle(pos, face, localHit);
        BulletHolePlacement.Placement placement = BulletHolePlacement.place(faceBox, localFace,
                localHit.x, localHit.y, localHit.z, configuration.size(), angle,
                BulletHolePlacement.SURFACE_OFFSET);
        if (placement == null) {
            return null;
        }
        double[] localCorners = placement.corners();
        double[] corners = new double[localCorners.length];
        for (int index = 0; index < localCorners.length; index += 3) {
            corners[index] = localCorners[index] + pos.getX();
            corners[index + 1] = localCorners[index + 1] + pos.getY();
            corners[index + 2] = localCorners[index + 2] + pos.getZ();
        }

        int depthLayer = allocateDepthLayer(pos, face, corners);
        double depthOffset = BulletHoleDepthLayers.offsetFor(depthLayer);
        if (depthOffset > 0.0) {
            // Keep the exact placement/clamping and move only the quad's normal coordinate. This is the same result as
            // re-placing with the extra offset, without recomputing the tangent geometry.
            int normalIndex = localFace.normalAxis().ordinal();
            double normalDelta = localFace.normalStep() * depthOffset;
            for (int index = normalIndex; index < corners.length; index += 3) {
                corners[index] += normalDelta;
            }
        }

        String blockId = String.valueOf(BuiltInRegistries.BLOCK.getKey(state.getBlock()));
        String requested = configuration.textureFor(blockId, tag -> state.is(tagKey(tag)));
        Identifier texture = BulletHoleTextures.resolve(requested);
        if (texture == null) {
            return null;
        }

        int light = LightCoordsUtil.getLightCoords(level, pos.relative(face));
        int lifetime = configuration.lifetime();
        int fadeTicks = BulletHoleBudget.fadeTicks(lifetime);
        AABB supportBox = new AABB(faceBox[0], faceBox[1], faceBox[2], faceBox[3], faceBox[4], faceBox[5]);
        return new BulletHoleDecal(state.getBlock(), pos, face, texture, depthLayer, depthOffset, corners, light,
                level.getGameTime() + lifetime, fadeTicks, configuration.maxDistance(), supportBox);
    }

    private static double randomAngle(BlockPos pos, Direction face, Vec3 localHit) {
        long seed = pos.asLong() * -7046029254386353131L
                ^ (long) face.ordinal() << 56
                ^ Double.doubleToLongBits(localHit.x)
                ^ Double.doubleToLongBits(localHit.y) << 1
                ^ Double.doubleToLongBits(localHit.z) << 2;
        return new Random(seed).nextDouble() * Math.PI * 2.0;
    }

    private static TagKey<Block> tagKey(String tag) {
        return TAG_CACHE.computeIfAbsent(tag, id -> TagKey.create(Registries.BLOCK, Identifier.parse(id)));
    }

    private static void sweep(ClientLevel level, long gameTime) {
        Map<Long, VoxelShape> shapeCache = new HashMap<>();
        Iterator<BulletHoleDecal> iterator = ALL_DECALS.iterator();
        while (iterator.hasNext()) {
            BulletHoleDecal decal = iterator.next();
            if (decal.isExpired(gameTime) || !isSupportValid(level, decal, shapeCache)) {
                iterator.remove();
                removeFromBucket(decal);
                BY_POSITION.remove(decal.pos.asLong(), decal);
            }
        }
        BY_CHUNK.values().removeIf(ArrayDeque::isEmpty);
    }

    private static boolean isSupportValid(ClientLevel level, BulletHoleDecal decal, Map<Long, VoxelShape> shapeCache) {
        if (!level.isLoaded(decal.pos)) {
            return false;
        }
        BlockState state = level.getBlockState(decal.pos);
        if (!com.arg_studios.arg_weaponry.weapon.bulletholes.BulletHoleImpacts.isEligibleSupport(state)
                || state.getBlock() != decal.block) {
            return false;
        }
        VoxelShape shape = shapeCache.computeIfAbsent(decal.pos.asLong(), ignored -> state.getShape(level, decal.pos));
        return decal.supportBoxStillPresent(shape);
    }

    private static void removeFromBucket(BulletHoleDecal decal) {
        long key = chunkKey(decal.pos);
        ArrayDeque<BulletHoleDecal> bucket = BY_CHUNK.get(key);
        if (bucket != null) {
            bucket.remove(decal);
            if (bucket.isEmpty()) {
                BY_CHUNK.remove(key);
            }
        }
    }

    /**
     * Submits every visible decal to the level renderer.
     *
     * <p>Called from the loader's level-render hook. Decal corners are stored in world-space doubles and converted to
     * camera-relative floats here, immediately before submission, so the small normal offset survives at large world
     * coordinates and at every camera distance. Every decal of one render type is drawn in a single custom-geometry
     * submission. Decals are culled by distance, by the level frustum and by their own configured maximum distance; no
     * entity, model or chunk data is involved.</p>
     *
     * @param levelState the current level render state
     * @param collector  the submit collector
     * @param poseStack  the level pose stack
     */
    public static void submit(LevelRenderState levelState, SubmitNodeCollector collector, PoseStack poseStack) {
        if (levelState == null || collector == null || poseStack == null || ALL_DECALS.isEmpty()
                || !ArgConfig.bulletHolesEnabled()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel currentLevel = minecraft.level;
        if (currentLevel == null || level != currentLevel) {
            return;
        }
        CameraRenderState camera = levelState.cameraRenderState;
        if (camera == null || !camera.initialized || camera.pos == null) {
            return;
        }

        Vec3 cameraPos = camera.pos;
        Frustum frustum = camera.isFrustumCaptured ? camera.cullFrustum : null;
        double globalRenderDistance = Math.max(32.0,
                Math.min(128.0, minecraft.options.getEffectiveRenderDistance() * 16.0));
        int chunkRadius = Mth.ceil(globalRenderDistance / 16.0);
        int cameraChunkX = Mth.floor(cameraPos.x) >> 4;
        int cameraChunkZ = Mth.floor(cameraPos.z) >> 4;
        long gameTime = levelState.gameTime != 0L ? levelState.gameTime : currentLevel.getGameTime();
        Map<RenderType, List<BulletHoleDecal>> groups = new LinkedHashMap<>();

        for (int dx = -chunkRadius; dx <= chunkRadius; dx++) {
            for (int dz = -chunkRadius; dz <= chunkRadius; dz++) {
                ArrayDeque<BulletHoleDecal> bucket = BY_CHUNK.get(chunkKey(cameraChunkX + dx, cameraChunkZ + dz));
                if (bucket == null || bucket.isEmpty()) {
                    continue;
                }
                for (BulletHoleDecal decal : bucket) {
                    double allowed = Math.min(globalRenderDistance, decal.maxDistance);
                    double ddx = decal.centerX() - cameraPos.x;
                    double ddy = decal.centerY() - cameraPos.y;
                    double ddz = decal.centerZ() - cameraPos.z;
                    if (!BulletHoleBudget.isWithinDistance(ddx, ddy, ddz, allowed)) {
                        continue;
                    }
                    if (frustum != null && !frustum.isVisible(decal.bounds)) {
                        continue;
                    }
                    groups.computeIfAbsent(BulletHoleTextures.renderType(decal.texture, decal.depthLayer),
                            ignored -> new ArrayList<>()).add(decal);
                }
            }
        }
        if (groups.isEmpty()) {
            return;
        }

        poseStack.pushPose();
        for (Map.Entry<RenderType, List<BulletHoleDecal>> entry : groups.entrySet()) {
            List<BulletHoleDecal> decals = entry.getValue();
            collector.submitCustomGeometry(poseStack, entry.getKey(),
                    (pose, buffer) -> draw(pose, buffer, decals, gameTime, cameraPos));
        }
        poseStack.popPose();
    }

    private static void draw(PoseStack.Pose pose, VertexConsumer consumer, List<BulletHoleDecal> decals,
                             long gameTime, Vec3 cameraPos) {
        for (BulletHoleDecal decal : decals) {
            int alpha = decal.alpha(gameTime);
            if (alpha <= 0) {
                continue;
            }
            double[] corners = decal.corners;
            vertex(consumer, pose, decal, corners, 0, 0.0F, 0.0F, alpha, cameraPos);
            vertex(consumer, pose, decal, corners, 3, 1.0F, 0.0F, alpha, cameraPos);
            vertex(consumer, pose, decal, corners, 6, 1.0F, 1.0F, alpha, cameraPos);
            vertex(consumer, pose, decal, corners, 9, 0.0F, 1.0F, alpha, cameraPos);
        }
    }

    private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, BulletHoleDecal decal,
                               double[] corners, int index, float u, float v, int alpha, Vec3 cameraPos) {
        consumer.addVertex(pose,
                        (float) (corners[index] - cameraPos.x),
                        (float) (corners[index + 1] - cameraPos.y),
                        (float) (corners[index + 2] - cameraPos.z))
                .setColor(255, 255, 255, alpha)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(decal.light)
                .setNormal(pose, decal.normalX, decal.normalY, decal.normalZ);
    }
}
