package com.arg_studios.arg_weaponry.client.bulletholes;

import com.arg_studios.arg_weaponry.config.ArgConfig;
import com.arg_studios.arg_weaponry.network.BulletHoleImpactPayload;
import com.arg_studios.arg_weaponry.weapon.bulletholes.BulletHoleConfiguration;
import com.arg_studios.arg_weaponry.weapon.bulletholes.BulletHoleConfigurations;
import com.arg_studios.arg_weaponry.weapon.bulletholes.BulletHoleDefaults;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.Identifier;

/**
 * The client entry point of the Bullet Holes feature.
 *
 * <p>One impact packet is turned into exactly one sound, at most one particle burst and one decal. Every effect is
 * independently gated: the global switch disables all three, the weapon flag disables all three for that weapon, and the
 * sound flag disables only the sound. Decal rendering is never tied to the sound configuration.</p>
 */
public final class BulletHoleClient {

    private BulletHoleClient() {
    }

    /**
     * Handles one server-confirmed block impact.
     *
     * @param payload the impact
     */
    public static void onImpact(BulletHoleImpactPayload payload) {
        if (payload == null || !ArgConfig.bulletHolesEnabled()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null || minecraft.player == null) {
            return;
        }
        Identifier weaponId = Identifier.tryParse(payload.weaponId());
        if (weaponId == null) {
            return;
        }
        BulletHoleConfiguration configuration = BulletHoleConfigurations.forItem(weaponId);
        if (!configuration.enabled()) {
            return;
        }
        if (minecraft.player.position().distanceToSqr(payload.location())
                > BulletHoleDefaults.MAX_IMPACT_DISTANCE * BulletHoleDefaults.MAX_IMPACT_DISTANCE) {
            return;
        }
        BulletHoleSounds.play(configuration, payload.soundId(), payload.impactVolume(), payload.location());
        BulletHoleParticles.spawn(configuration, payload.pos(), payload.face(), payload.location());
        BulletHoleDecals.accept(weaponId, payload.pos(), payload.face(), payload.location());
    }

    /**
     * Advances the decal lifetime and support checks once per client tick.
     *
     * @param minecraft the client
     */
    public static void tick(Minecraft minecraft) {
        BulletHoleDecals.tick(minecraft);
    }

    /** Drops every world-scoped decal and the resolved texture cache. */
    public static void reset() {
        BulletHoleDecals.clear();
        BulletHoleTextures.clear();
        BulletHoleConfigurations.clearCache();
    }

    /** Re-resolves decal textures after a resource reload. */
    public static void onResourceReload() {
        BulletHoleTextures.clear();
        BulletHoleDecals.clear();
    }
}
