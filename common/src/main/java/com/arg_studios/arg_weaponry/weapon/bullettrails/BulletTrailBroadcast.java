package com.arg_studios.arg_weaponry.weapon.bullettrails;

import com.arg_studios.arg_weaponry.network.BulletTrailPayload;
import com.arg_studios.arg_weaponry.platform.Services;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * Server-authoritative broadcast of one shot's bullet trail.
 *
 * <p>It is called from the firing service with the two points of the ray that was actually used, so the streak cannot show
 * a path a bullet did not take: an entity hit ends the trail on the target, a block hit ends it on the wall and a miss ends
 * it at the range limit. Nothing is recomputed and nothing is predicted on the client.</p>
 *
 * <p>Only presentation data is sent. The weapon's tree is disabled at the source: a weapon whose {@code bullet_trails}
 * entry sets {@code enabled: false} produces no packet at all.</p>
 */
public final class BulletTrailBroadcast {

    /**
     * How far a trail is broadcast, in blocks.
     *
     * <p>A trail spans from the shooter to the impact, so a player may be far from one end and close to the other. Both
     * ends are therefore tested; the shooter always receives their own trail.</p>
     */
    private static final double BROADCAST_RADIUS = 96.0D;

    private BulletTrailBroadcast() {
    }

    /**
     * Announces one shot's trail.
     *
     * @param shooter        the player who fired; must be server-side
     * @param definition     the fired weapon's definition
     * @param weaponItemId   the weapon's registered item id
     * @param start          the authoritative ray start
     * @param end            the authoritative ray end
     * @param tracersVisible whether the fitted muzzle device still shows tracers; {@code false} sends nothing at all
     */
    public static void onShot(ServerPlayer shooter, WeaponDefinition definition, Identifier weaponItemId, Vec3 start,
                              Vec3 end, boolean tracersVisible) {
        if (!tracersVisible) {
            // A muffled muzzle device that hides tracers must not even spend a packet: the suppression is decided here,
            // from the configuration the shot was fired with, and not per receiving client.
            return;
        }
        onShot(shooter, definition, weaponItemId, start, end);
    }

    /**
     * Announces one shot's trail with the weapon's own tracer configuration.
     *
     * @param shooter      the player who fired; must be server-side
     * @param definition   the fired weapon's definition
     * @param weaponItemId the weapon's registered item id
     * @param start        the authoritative ray start
     * @param end          the authoritative ray end
     */
    public static void onShot(ServerPlayer shooter, WeaponDefinition definition, Identifier weaponItemId, Vec3 start,
                              Vec3 end) {
        if (shooter == null || weaponItemId == null || !isFinite(start) || !isFinite(end)) {
            return;
        }
        // A zero-length ray is not a trajectory; it would only produce a degenerate quad.
        if (start.distanceToSqr(end) < 1.0E-4) {
            return;
        }
        // Too long for the wire format. Skipping it keeps a presentation packet from ever failing a shot.
        if (start.distanceToSqr(end) > BulletTrailPayload.MAX_LENGTH * BulletTrailPayload.MAX_LENGTH) {
            return;
        }
        BulletTrailConfig configuration = BulletTrailConfigs.of(definition);
        if (!configuration.enabled()) {
            return;
        }
        BulletTrailPayload payload = new BulletTrailPayload(weaponItemId.toString(), start, end);

        ServerLevel level = shooter.level();
        double radiusSqr = BROADCAST_RADIUS * BROADCAST_RADIUS;
        for (ServerPlayer target : level.players()) {
            if (target != shooter && target.distanceToSqr(start) > radiusSqr
                    && target.distanceToSqr(end) > radiusSqr) {
                continue;
            }
            if (!Services.NETWORK.canSendToPlayer(target, BulletTrailPayload.TYPE)) {
                continue;
            }
            Services.NETWORK.sendToPlayer(target, payload);
        }
    }

    private static boolean isFinite(Vec3 vector) {
        return vector != null && Double.isFinite(vector.x) && Double.isFinite(vector.y) && Double.isFinite(vector.z);
    }
}
