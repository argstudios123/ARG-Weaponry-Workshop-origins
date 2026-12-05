package com.arg_studios.arg_weaponry.weapon.fluidimpacts;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;


public final class FluidImpactService {

    /** How far apart the backward probes are, in blocks. */
    private static final double PROBE_STEP = 0.05D;

    /**
     * How far back along the shot the detector looks for the fluid, in blocks.
     *
     * <p>One block plus a small margin: the impact can sit anywhere on the face of the block behind the fluid, and the
     * probe only needs to step off that block into the medium.</p>
     */
    private static final double MAX_PROBE_DISTANCE = 1.5D;

    private static final double EPSILON = 1.0E-6D;

    private FluidImpactService() {
    }

    /**
     * Handles one block impact.
     *
     * <p>Called once per impact from the authoritative shot resolution, after damage has been applied. It only reads the
     * world and plays a sound, so it can never change what a shot hit or how much damage it dealt.</p>
     *
     * @param player     the shooter, server side
     * @param definition the fired weapon's definition, may be {@code null}
     * @param rayStart   the authoritative ray start, used to look back along the shot; may be {@code null}
     * @param hit        the resolved block hit
     */
    public static void onBlockImpact(ServerPlayer player, WeaponDefinition definition, Vec3 rayStart,
                                     BlockHitResult hit) {
        if (player == null || hit == null) {
            return;
        }
        try {
            FluidImpactConfig config = definition == null || definition.fluidImpacts() == null
                    ? FluidImpactConfig.defaults()
                    : definition.fluidImpacts();
            if (!config.enabled() || !config.hasSounds()) {
                return;
            }
            ServerLevel level = player.level();
            FluidState fluid = fluidAt(level, rayStart, hit.getLocation());
            if (fluid == null || fluid.isEmpty()) {
                return;
            }
            Identifier fluidId = BuiltInRegistries.FLUID.getKey(fluid.getType());
            if (fluidId == null) {
                return;
            }
            // The medium the round started in is the fluid at the shot's origin, so a weapon fired while submerged does not
            // splash against the fluid it never left. A fluid and its flowing form count as the same medium.
            FluidState startingFluid = fluidAtOrigin(level, player, rayStart);
            boolean sameFluid = startingFluid != null && !startingFluid.isEmpty()
                    && fluid.getType().isSame(startingFluid.getType());
            String startingFluidId = startingFluid == null || startingFluid.isEmpty()
                    ? null
                    : identifierOf(startingFluid);
            if (!FluidImpactConfig.entersFromDifferentMedium(fluidId.toString(), startingFluidId, sameFluid)) {
                return;
            }
            Optional<FluidImpactSound> configured = config.match(fluidId.toString(), tag -> isInTag(fluid, tag));
            if (configured.isEmpty()) {
                return;
            }
            play(level, hit.getLocation(), configured.get());
        } catch (RuntimeException exception) {
            // Presentation must never break the authoritative shot: the round is spent and the damage is applied, so an
            // unusable fluid-impact configuration is reported and the shot still completes.
            Constants.LOG.warn("[ARG] Fluid impact for '{}' could not be processed: {}",
                    definition == null ? "unknown weapon" : definition.name(), exception.toString());
        }
    }

    /**
     * @param fluid the fluid state at the impact
     * @param tag   a fluid tag identifier
     * @return whether the fluid belongs to that tag
     */
    private static boolean isInTag(FluidState fluid, String tag) {
        Identifier identifier = Identifier.tryParse(tag);
        if (identifier == null) {
            return false;
        }
        return fluid.is(TagKey.create(Registries.FLUID, identifier));
    }

    /**
     * Finds the fluid the shot actually came to rest in.
     *
     * @param level    the level to read
     * @param rayStart the ray start, may be {@code null}
     * @param hitPoint the impact point
     * @return the fluid state, or {@code null} when the impact is not in or immediately behind a fluid
     */
    private static FluidState fluidAt(ServerLevel level, Vec3 rayStart, Vec3 hitPoint) {
        // A hit inside the fluid itself, or on a waterlogged block, is answered directly.
        FluidState atImpact = level.getFluidState(BlockPos.containing(hitPoint));
        if (!atImpact.isEmpty()) {
            return atImpact;
        }
        if (rayStart == null) {
            return null;
        }
        Vec3 travel = hitPoint.subtract(rayStart);
        if (travel.lengthSqr() < EPSILON) {
            return null;
        }
        Vec3 direction = travel.normalize();
        // Walk back along the shot: the clip stops on the solid block behind the fluid, so the medium the round passed
        // through sits immediately before the impact.
        for (double back = PROBE_STEP; back <= MAX_PROBE_DISTANCE + EPSILON; back += PROBE_STEP) {
            FluidState probe = level.getFluidState(BlockPos.containing(hitPoint.subtract(direction.scale(back))));
            if (!probe.isEmpty()) {
                return probe;
            }
        }
        return null;
    }

    /**
     * Finds the fluid the shot started in.
     *
     * <p>The authoritative ray start is the muzzle position the server used, so the medium there is exactly the medium the
     * round began its flight in: a shooter whose eyes are above the surface starts in air even when standing in water, which
     * is what makes a downward shot into the water still splash.</p>
     *
     * @param level    the level to read
     * @param player   the shooter, used only when the ray start is unavailable
     * @param rayStart the authoritative ray start, may be {@code null}
     * @return the fluid state at the origin, empty when the shot began in air
     */
    private static FluidState fluidAtOrigin(ServerLevel level, ServerPlayer player, Vec3 rayStart) {
        Vec3 origin = rayStart != null ? rayStart : player.getEyePosition();
        return level.getFluidState(BlockPos.containing(origin));
    }

    /**
     * @param fluid a fluid state
     * @return its registry identifier, or {@code null} when the fluid is not registered
     */
    private static String identifierOf(FluidState fluid) {
        Identifier identifier = BuiltInRegistries.FLUID.getKey(fluid.getType());
        return identifier == null ? null : identifier.toString();
    }

    /**
     * Plays one configured sound at the impact point.
     *
     * <p>The identifier becomes a variable-range {@link SoundEvent}, exactly like ARG's other identifier-driven sounds, so
     * a vanilla sound, an ARG sound and another mod's sound all work without a registry lookup here, and an unknown
     * identifier is silent rather than fatal.</p>
     *
     * @param level    the level to play in
     * @param location the impact point
     * @param sound    the configured sound
     */
    private static void play(ServerLevel level, Vec3 location, FluidImpactSound sound) {
        if (sound == null || !sound.isUsable() || location == null) {
            return;
        }
        Identifier identifier = Identifier.tryParse(sound.sound());
        if (identifier == null) {
            return;
        }
        level.playSound(null, location.x, location.y, location.z,
                SoundEvent.createVariableRangeEvent(identifier), SoundSource.BLOCKS, sound.volume(), sound.pitch());
    }
}
