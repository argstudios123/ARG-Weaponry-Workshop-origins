package com.arg_studios.arg_weaponry.weapon.bulletholes;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.config.ArgConfig;
import com.arg_studios.arg_weaponry.network.BulletHoleImpactPayload;
import com.arg_studios.arg_weaponry.platform.Services;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-authoritative handling of a bullet impact on a block.
 *
 * <p>This runs only after {@code WeaponFireService} accepted a shot and its hitscan ended on a block instead of an entity.
 * It enforces the global master switch and the weapon's own {@code enabled} flag <em>before</em> sending anything, so a
 * disabled system produces no packets, no decals, no sounds and no particles on any client. A weapon JSON cannot bypass
 * the global switch because the switch is checked here, on the authoritative side, not in a renderer.</p>
 *
 * <p>Every player within the broadcast radius (and always the shooter) receives the impact; each of them creates one local
 * decal. The weapon's {@code max_distance} controls how far that decal is rendered; the impact sound fades with
 * Minecraft's normal distance attenuation. There is no server-side decal entity, so there is nothing to duplicate and
 * nothing to remove later.</p>
 */
public final class BulletHoleImpacts {

    private static final Map<String, TagKey<Block>> TAG_CACHE = new ConcurrentHashMap<>();

    /**
     * How far an impact is broadcast, in blocks.
     *
     * <p>Deliberately independent of the weapon's {@code max_distance}: that value controls how far a decal is
     * <em>rendered</em>, while the impact still has to reach the players around the hit so they can create it. The
     * reference implementation uses 96 blocks, which covers every weapon range this schema allows while keeping the
     * packet count to the few players who could plausibly see the impact.</p>
     */
    private static final double BROADCAST_RADIUS = 96.0;

    private BulletHoleImpacts() {
    }

    /**
     * Handles one shot that ended on a block.
     *
     * @param shooter      the player who fired; must be server-side
     * @param definition   the fired weapon's definition
     * @param weaponItemId the weapon's registered item id
     * @param hit          the block hit result of the authoritative ray
     */
    public static void onBlockHit(ServerPlayer shooter, WeaponDefinition definition, Identifier weaponItemId,
                                  BlockHitResult hit) {
        if (shooter == null || definition == null || weaponItemId == null || hit == null
                || hit.getType() != HitResult.Type.BLOCK) {
            return;
        }
        if (!ArgConfig.bulletHolesEnabled()) {
            return;
        }
        BulletHoleConfiguration configuration = BulletHoleConfigurations.of(definition);
        if (!configuration.enabled()) {
            return;
        }

        ServerLevel level = shooter.level();
        BlockPos pos = hit.getBlockPos();
        BlockState state = level.getBlockState(pos);
        if (!isEligibleSupport(state) || state.getShape(level, pos).isEmpty()) {
            return;
        }

        Vec3 location = sanitizeLocation(hit.getLocation(), pos, hit.getDirection());
        String soundId = null;
        if (configuration.soundsEnabled()) {
            String blockId = String.valueOf(BuiltInRegistries.BLOCK.getKey(state.getBlock()));
            soundId = configuration.soundFor(blockId, tag -> state.is(tagKey(tag)));
            if (soundId != null && Identifier.tryParse(soundId) == null) {
                Constants.LOG.warn("[ARG] Bullet-hole sound '{}' is not an identifier; the impact stays silent",
                        soundId);
                soundId = null;
            }
        }

        BulletHoleImpactPayload payload = new BulletHoleImpactPayload(weaponItemId.toString(), pos,
                hit.getDirection(), location, soundId, configuration.sounds().impactVolume());

        double radius = Math.max(BROADCAST_RADIUS, configuration.maxDistance());
        double radiusSqr = radius * radius;
        int sent = 0;
        for (ServerPlayer target : level.players()) {
            // The shooter always receives their own impact, even on a shot longer than the broadcast radius; everyone else
            // is limited to the radius so distant players do not allocate decals they cannot see.
            if (target != shooter && target.distanceToSqr(location.x, location.y, location.z) > radiusSqr) {
                continue;
            }
            if (!Services.NETWORK.canSendToPlayer(target, BulletHoleImpactPayload.TYPE)) {
                continue;
            }
            Services.NETWORK.sendToPlayer(target, payload);
            sent++;
        }
        Constants.LOG.debug("[ARG] Bullet-hole impact on {} at {} sent to {} player(s) (radius {} blocks)",
                BuiltInRegistries.BLOCK.getKey(state.getBlock()), pos, sent, radius);
    }

    /**
     * @param state the hit block state
     * @return whether a decal can be attached to this block at all
     */
    public static boolean isEligibleSupport(BlockState state) {
        return state != null && !state.isAir() && state.getFluidState().isEmpty();
    }

    private static Vec3 sanitizeLocation(Vec3 location, BlockPos pos, net.minecraft.core.Direction face) {
        if (location != null && Double.isFinite(location.x) && Double.isFinite(location.y)
                && Double.isFinite(location.z)) {
            return location;
        }
        return Vec3.atCenterOf(pos).relative(face, 0.5);
    }

    private static TagKey<Block> tagKey(String tag) {
        return TAG_CACHE.computeIfAbsent(tag, id -> TagKey.create(Registries.BLOCK, Identifier.parse(id)));
    }
}
