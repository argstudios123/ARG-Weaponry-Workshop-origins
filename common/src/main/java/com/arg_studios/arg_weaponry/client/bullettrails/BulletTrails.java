package com.arg_studios.arg_weaponry.client.bullettrails;

import com.arg_studios.arg_weaponry.network.BulletTrailPayload;
import com.arg_studios.arg_weaponry.weapon.bullettrails.BulletTrailConfig;
import com.arg_studios.arg_weaponry.weapon.bullettrails.BulletTrailConfigs;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;


public final class BulletTrails {

    /** How many shots may be traced at once; the oldest is dropped first. */
    private static final int MAX_PROJECTILES = 192;

    /** How many segments may be alive at once; the oldest are dropped first, which bounds the frame cost. */
    private static final int MAX_PARTICLES = 2048;

    /** The furthest a trail is drawn from the camera, in blocks. */
    private static final double MAX_DISTANCE = 192.0D;

    private static final List<BulletTrailProjectile> PROJECTILES = new ArrayList<>();
    private static final List<BulletTrailParticle> PARTICLES = new ArrayList<>();
    private static ClientLevel level;

    private BulletTrails() {
    }

    /**
     * Handles one server-confirmed shot. Called for every accepted shot, whether it hit terrain, an entity or nothing.
     *
     * @param payload the shot's ray
     */
    public static void accept(BulletTrailPayload payload) {
        if (payload == null) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel currentLevel = minecraft.level;
        if (currentLevel == null || minecraft.player == null) {
            return;
        }
        Identifier weaponId = Identifier.tryParse(payload.weaponId());
        if (weaponId == null) {
            return;
        }
        BulletTrailConfig configuration = BulletTrailConfigs.forItem(weaponId);
        if (!configuration.enabled()) {
            return;
        }
        Identifier texture = BulletTrailTextures.resolve(configuration.texture());
        if (texture == null) {
            return;
        }
        Vec3 start = payload.start();
        Vec3 end = payload.end();
        if (start.distanceToSqr(end) < 1.0E-4D) {
            // A ray shorter than this has no direction to fly along.
            return;
        }
        // One cheap rejection before storing: neither end may be further than a trail is ever drawn.
        Vec3 eyes = minecraft.player.position();
        if (eyes.distanceToSqr(start) > MAX_DISTANCE * MAX_DISTANCE
                && eyes.distanceToSqr(end) > MAX_DISTANCE * MAX_DISTANCE) {
            return;
        }
        ensureLevel(currentLevel);
        BulletTrail effect = BulletTrail.of(configuration, texture);
        PROJECTILES.add(new BulletTrailProjectile(effect, start, end, configuration.startDistance()));
        while (PROJECTILES.size() > MAX_PROJECTILES) {
            PROJECTILES.remove(0);
        }
    }

    /**
     * Advances the feature once per client tick: every live segment ages, the projectiles that are still flying hand out
     * the segment of the step they just took, and everything that is over is forgotten.
     *
     * <p>This is Point Blank's ordering: the particle engine ages and removes particles while the projectile ticks and
     * launches the next segment of its trail. Segments that already exist are never touched by their projectile's end,
     * so a shot keeps its tail for the whole of the effect's duration after the projectile stopped.</p>
     *
     * @param minecraft the client, may be {@code null}
     */
    public static void tick(Minecraft minecraft) {
        ClientLevel currentLevel = minecraft == null ? null : minecraft.level;
        if (currentLevel == null) {
            clear();
            return;
        }
        ensureLevel(currentLevel);
        for (BulletTrailParticle particle : PARTICLES) {
            particle.tick();
        }
        PARTICLES.removeIf(particle -> !particle.isAlive());
        for (BulletTrailProjectile projectile : PROJECTILES) {
            BulletTrailParticle particle = projectile.tick();
            if (particle != null) {
                PARTICLES.add(particle);
            }
        }
        PROJECTILES.removeIf(BulletTrailProjectile::isFinished);
        while (PARTICLES.size() > MAX_PARTICLES) {
            PARTICLES.remove(0);
        }
    }

    /** Drops every trail and the cached world reference. */
    public static void clear() {
        PROJECTILES.clear();
        PARTICLES.clear();
        level = null;
    }

    /** Drops everything the feature caches, including the resolved textures; used when leaving a world. */
    public static void reset() {
        clear();
        BulletTrailTextures.clear();
        BulletTrailConfigs.clearCache();
    }

    /** Re-resolves the textures after a resource reload; live trails are dropped because their texture may be gone. */
    public static void onResourceReload() {
        clear();
        BulletTrailTextures.clear();
    }

    private static void ensureLevel(ClientLevel currentLevel) {
        if (level != currentLevel) {
            PROJECTILES.clear();
            PARTICLES.clear();
            level = currentLevel;
        }
    }

    /**
     * Submits every visible segment to the level renderer.
     *
     * <p>Called from the loader's level-render hook. The live segments are grouped by render type and each group becomes a
     * single custom-geometry submission, which is exactly what Point Blank's {@code EffectParticleGroupRenderState} does,
     * so an automatic weapon firing a burst still costs one draw per texture.</p>
     *
     * @param levelState the current level render state
     * @param collector  the submit collector
     * @param poseStack  the level pose stack
     */
    public static void submit(LevelRenderState levelState, SubmitNodeCollector collector, PoseStack poseStack) {
        if (levelState == null || collector == null || poseStack == null || PARTICLES.isEmpty()) {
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
        float partialTick = levelState.worldPartialTicks;
        Vec3 cameraPos = camera.pos;
        Vec3 viewDirection = viewDirection(camera);

        Map<RenderType, List<BulletTrailParticle>> groups = new LinkedHashMap<>();
        for (BulletTrailParticle particle : PARTICLES) {
            if (!particle.isAlive() || !isWithin(particle, cameraPos)) {
                continue;
            }
            RenderType renderType = BulletTrailTextures.renderType(particle.texture());
            groups.computeIfAbsent(renderType, ignored -> new ArrayList<>()).add(particle);
        }
        if (groups.isEmpty()) {
            return;
        }

        poseStack.pushPose();
        for (Map.Entry<RenderType, List<BulletTrailParticle>> entry : groups.entrySet()) {
            List<BulletTrailParticle> particles = entry.getValue();
            collector.submitCustomGeometry(poseStack, entry.getKey(),
                    (pose, buffer) -> draw(pose, buffer, particles, cameraPos, viewDirection, partialTick));
        }
        poseStack.popPose();
    }

    private static void draw(PoseStack.Pose pose, VertexConsumer consumer, List<BulletTrailParticle> particles,
                             Vec3 cameraPos, Vec3 viewDirection, float partialTick) {
        for (BulletTrailParticle particle : particles) {
            particle.render(pose, consumer, cameraPos, viewDirection, partialTick);
        }
    }

    /**
     * @param particle  one live segment
     * @param cameraPos the camera position
     * @return whether the camera is close enough to see it
     */
    private static boolean isWithin(BulletTrailParticle particle, Vec3 cameraPos) {
        return cameraPos.distanceToSqr(particle.position()) <= MAX_DISTANCE * MAX_DISTANCE;
    }

    /**
     * The camera's forward axis, which is what the reference orients a trail with.
     *
     * @param camera the camera render state
     * @return the unit forward axis of the camera
     */
    private static Vec3 viewDirection(CameraRenderState camera) {
        Quaternionf orientation = camera.orientation;
        if (orientation == null) {
            return new Vec3(0.0D, 0.0D, -1.0D);
        }
        Vector3f forward = orientation.transform(new Vector3f(0.0F, 0.0F, -1.0F));
        Vec3 view = new Vec3(forward.x, forward.y, forward.z);
        return view.lengthSqr() < 1.0E-8D ? new Vec3(0.0D, 0.0D, -1.0D) : view.normalize();
    }
}
