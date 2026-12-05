package com.arg_studios.arg_weaponry.client.effects;

import com.arg_studios.arg_weaponry.weapon.effects.EnvironmentalParticleOptions;
import com.arg_studios.arg_weaponry.weapon.effects.ParticleAnimation;
import com.arg_studios.arg_weaponry.weapon.effects.ParticleSpec;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;

import java.util.Objects;

/**
 * One ARG-managed sprite particle: the single renderer behind every water droplet, lava droplet, 2D splash frame,
 * block-debris variant and underwater bubble.
 *
 * <p>Everything it draws is a camera-facing quad showing one sprite cell, which is exactly the shape Minecraft uses for
 * its own water and lava particles, so a droplet never turns into a cube or a handmade polygon.</p>
 *
 * <p>A sheet recipe points the particle at one 4x4 pixel-art spritesheet. With {@code age} the particle walks all sixteen
 * cells once (the animated splash); with {@code random} it keeps one randomly chosen cell for its whole life (the
 * droplets, so a burst shows a mixture of drop shapes); with {@code first} it always uses the top-left cell.</p>
 *
 * <h2>Why every impact looks different</h2>
 * <p>Nothing about a burst is shared: each particle draws its own sprite cell, its own horizontal mirroring, its own size
 * (a wide spread for droplets, a narrow one for the splash animation), its own lifetime and, for the free-running sprites,
 * its own screen-space tilt. Ten droplets therefore never form the same pattern twice, and the single splash crown flips
 * between impacts.</p>
 *
 * <h2>Why this overrides {@code tick()}</h2>
 * <p>The vanilla {@code Particle} constructor does not keep the velocity it is given: it normalises the vector to a small
 * random speed and adds {@code +0.1} to the vertical component. That is fine for decorative vanilla particles, but it makes
 * a splash impossible - every droplet would drift upward no matter what the effect configured. The constructor therefore
 * passes a zero velocity and {@link #setParticleSpeed} installs the real one immediately afterwards.</p>
 *
 * <p>Vanilla water-drop particles also treat {@code gravity} as a <strong>direct per-tick acceleration</strong>
 * ({@code yd -= gravity}), while the base {@code Particle.tick()} multiplies it by {@code 0.04}. This class follows the
 * water-drop convention, so the documented values behave like the vanilla particles they imitate: {@code 0.04}-{@code 0.06}
 * falls naturally, a small negative value rises slowly like a bubble.</p>
 *
 * <p>A water-bound recipe (used by the underwater trail) is removed as soon as it leaves water, exactly like vanilla
 * {@code BubbleParticle}. That is what keeps an underwater trail from becoming a column of rings above the surface.</p>
 */
public final class ImpactParticle extends SingleQuadParticle {

    /** The lifetime used when the recipe leaves it at {@code 0}. */
    private static final int DEFAULT_LIFETIME = 12;

    /** The quad width at scale {@code 1.0}, before the per-particle jitter, in blocks. */
    private static final float BASE_QUAD_SIZE = 0.1F;

    /** The fraction of the lifetime spent growing from {@link #GROWTH_FLOOR} to the full size. */
    private static final float GROWTH_END = 0.22F;

    /** The size a droplet starts at, relative to its configured size. */
    private static final float GROWTH_FLOOR = 0.55F;

    /** The fraction of the lifetime after which the particle starts to fade out. */
    private static final float FADE_START = 0.62F;

    /** The smallest size multiplier of the per-particle size jitter. */
    private static final float SIZE_JITTER_FLOOR = 0.72F;

    /** The width of the per-particle size jitter, so a droplet is between 0.72 and 1.32 of its configured scale. */
    private static final float SIZE_JITTER_RANGE = 0.60F;

    /** An animated splash keeps a stable size; only a slight variation is wanted, so the burst stays readable. */
    private static final float SPLASH_SIZE_FLOOR = 0.92F;
    private static final float SPLASH_SIZE_RANGE = 0.16F;

    /** The smallest lifetime multiplier of the per-particle lifetime jitter. */
    private static final float LIFETIME_JITTER_FLOOR = 0.85F;

    /** The width of the per-particle lifetime jitter, so a droplet lives between 0.85 and 1.15 of its recipe. */
    private static final float LIFETIME_JITTER_RANGE = 0.30F;

    /** The largest screen-space tilt of a non-animated sprite, in radians; droplets lean a little either way. */
    private static final float MAX_ROLL = 0.55F;

    /** A splash sheet is a {@value #SHEET_GRID} x {@value #SHEET_GRID} grid of equally sized cells. */
    private static final int SHEET_GRID = 4;

    /** The number of cells in a sheet. */
    private static final int SHEET_FRAMES = SHEET_GRID * SHEET_GRID;

    private final SpriteSet sprites;
    private final EnvironmentalParticleOptions options;
    private final boolean sheet;
    private final float baseQuadSize;
    /** The fixed 4x4 cell of this particle, used when the recipe does not animate the sheet. */
    private final int sheetCell;
    /** Whether this particle draws its sprite horizontally flipped, so no two bursts look stamped out. */
    private final boolean mirrored;

    /** The UV rectangle of the current sheet cell; only meaningful when {@link #sheet} is set. */
    private float u0;
    private float u1;
    private float v0;
    private float v1;

    ImpactParticle(ClientLevel level, double x, double y, double z, double velocityX, double velocityY,
                   double velocityZ, SpriteSet sprites, EnvironmentalParticleOptions options, RandomSource random) {
        super(level, x, y, z, 0.0D, 0.0D, 0.0D, initialSprite(sprites, options, random));
        this.sprites = sprites;
        this.options = options;
        this.sheet = isSheet(sprites);
        this.sheetCell = this.sheet ? initialCell(options.animation(), random) : 0;
        // Half of all particles are drawn flipped. The choice is made per particle, so the ten droplets of one burst mix
        // both orientations and the single splash crown differs between two consecutive impacts.
        this.mirrored = random.nextBoolean();
        // Replace the base constructor's normalised velocity (and its +0.1 upward bias) with the resolved recipe's motion.
        setParticleSpeed(velocityX, velocityY, velocityZ);
        this.baseQuadSize = BASE_QUAD_SIZE * options.scale() * sizeFactor(options.animation(), random);
        this.setSize(0.05F, 0.05F);
        this.lifetime = jitteredLifetime(options, random);
        this.gravity = options.gravity();
        this.friction = options.friction();
        this.hasPhysics = !options.waterBound();
        this.setAlpha(alphaAt(0.0F));
        // A rotated sprite is what keeps a burst of droplets from looking like a grid of beads. An animated sheet is left
        // upright: the crown has to stand on the water, so only the individually chosen sprites are tilted.
        if (options.animation() != ParticleSpec.Animation.AGE) {
            this.roll = (random.nextFloat() - 0.5F) * 2.0F * MAX_ROLL;
            this.oRoll = this.roll;
        }
        updateCell();
    }

    /**
     * @param animation how the recipe selects the sprite
     * @param random    the spawn random
     * @return the per-particle size multiplier: a wide spread for free-running droplets, a narrow one for the splash
     *         animation, whose silhouette has to stay recognisable
     */
    private static float sizeFactor(ParticleSpec.Animation animation, RandomSource random) {
        if (animation == ParticleSpec.Animation.AGE) {
            return SPLASH_SIZE_FLOOR + random.nextFloat() * SPLASH_SIZE_RANGE;
        }
        return SIZE_JITTER_FLOOR + random.nextFloat() * SIZE_JITTER_RANGE;
    }

    /**
     * @param progress the fraction of the lifetime already lived, {@code 0..1}
     * @return the opacity for that moment: a short fade in, a long hold and a smooth fade out
     */
    private static float alphaAt(float progress) {
        return ParticleEasing.smoothstep(0.0F, GROWTH_END, progress)
                * (1.0F - ParticleEasing.smoothstep(FADE_START, 1.0F, progress));
    }

    /**
     * @param options the recipe
     * @param random  the spawn random
     * @return the lifetime this particle lives, varied a little so a burst does not blink out all at once
     */
    private static int jitteredLifetime(EnvironmentalParticleOptions options, RandomSource random) {
        int lifetime = options.lifetime() > 0 ? options.lifetime() : DEFAULT_LIFETIME + random.nextInt(6);
        if (options.animation() == ParticleSpec.Animation.AGE) {
            // One tick per frame keeps the sixteen frame animation exact; only free-running sprites may vary.
            return lifetime;
        }
        float scale = LIFETIME_JITTER_FLOOR + random.nextFloat() * LIFETIME_JITTER_RANGE;
        return Math.max(2, Math.round(lifetime * scale));
    }

    /**
     * @param sprites the sprite set, never {@code null}
     * @return whether the single sprite is a static square sheet of 4x4 equally sized cells
     */
    private static boolean isSheet(SpriteSet sprites) {
        TextureAtlasSprite first = sprites.first();
        if (first == null || first.isAnimated()) {
            return false;
        }
        // A multi-sprite sequence steps through its entries and must not be subdivided. SpriteSet#get(1, 1) maps one
        // index onto the last entry, so it differs from the first only when the set holds more than one sprite.
        if (sprites.get(1, 1) != first) {
            return false;
        }
        int width = first.contents().width();
        int height = first.contents().height();
        return width == height && width >= 64 && width % SHEET_GRID == 0;
    }

    /**
     * @param animation how the recipe selects the sprite
     * @param random    the spawn random
     * @return the 4x4 cell this particle keeps for its whole life; only {@code random} picks it per particle
     */
    private static int initialCell(ParticleSpec.Animation animation, RandomSource random) {
        return animation == ParticleSpec.Animation.RANDOM ? random.nextInt(SHEET_FRAMES) : 0;
    }

    @Override
    protected SingleQuadParticle.Layer getLayer() {
        // The particle atlas is translucent; the PNGs carry their own alpha.
        return SingleQuadParticle.Layer.TRANSLUCENT;
    }

    @Override
    public void tick() {
        this.xo = this.x;
        this.yo = this.y;
        this.zo = this.z;
        if (++this.age >= this.lifetime) {
            this.remove();
            return;
        }
        updateCell();
        // Vanilla water-drop convention: gravity is a direct acceleration, not the base 0.04 scaling.
        this.yd -= this.gravity;
        this.move(this.xd, this.yd, this.zd);
        this.xd *= this.friction;
        this.yd *= this.friction;
        this.zd *= this.friction;
        if (this.onGround) {
            this.xd *= 0.7F;
            this.zd *= 0.7F;
        }
        // A droplet grows out of nothing and fades away instead of appearing and vanishing at full size. Both ramps are
        // smooth and short enough to stay under one second at a normal lifetime.
        this.setAlpha(alphaAt(this.age / (float) Math.max(1, this.lifetime)));
        if (this.options.waterBound()
                && !this.level.getFluidState(BlockPos.containing(this.x, this.y, this.z)).is(FluidTags.WATER)) {
            // A bubble that leaves the water pops, exactly like vanilla BubbleParticle.
            this.remove();
            return;
        }
        if (this.options.animation() == ParticleSpec.Animation.AGE && !this.sheet) {
            // Walk the whole sequence exactly once. The vanilla setSpriteFromAge(sprites) helper passes the lifetime as
            // the modulus and therefore never reaches the final frame; ParticleAnimation.step uses lifetime - 1 so every
            // frame, including the last one, is shown exactly once.
            ParticleAnimation.Step step = ParticleAnimation.step(this.age, this.lifetime);
            setSprite(this.sprites.get(step.index(), step.max()));
        }
    }

    @Override
    public float getQuadSize(float partialTick) {
        // The partial-tick interpolation keeps the growth smooth even though the size is derived from the whole-tick age.
        float progress = (this.age + partialTick) / Math.max(1, this.lifetime);
        return this.baseQuadSize
                * (GROWTH_FLOOR + (1.0F - GROWTH_FLOOR) * ParticleEasing.smoothstep(0.0F, GROWTH_END, progress));
    }

    // --- 4x4 sheet frame selection ---

    @Override
    protected float getU0() {
        return this.mirrored ? rightEdge() : leftEdge();
    }

    @Override
    protected float getU1() {
        return this.mirrored ? leftEdge() : rightEdge();
    }

    @Override
    protected float getV0() {
        return sheet ? this.v0 : super.getV0();
    }

    @Override
    protected float getV1() {
        return sheet ? this.v1 : super.getV1();
    }

    /** @return the left texture coordinate of the current sprite, sheet cell or whole sprite. */
    private float leftEdge() {
        return this.sheet ? this.u0 : this.sprite.getU0();
    }

    /** @return the right texture coordinate of the current sprite, sheet cell or whole sprite. */
    private float rightEdge() {
        return this.sheet ? this.u1 : this.sprite.getU1();
    }

    /**
     * Resolves the UV rectangle of the current cell once per tick. Recomputing it inside the four getters would repeat
     * the same arithmetic for every quad of every frame, and the rectangle cannot change between ticks.
     */
    private void updateCell() {
        if (!this.sheet) {
            return;
        }
        // A random sheet keeps the one cell it drew at spawn; FIRST always uses the top-left cell.
        int frame = this.options.animation() == ParticleSpec.Animation.AGE
                ? ParticleAnimation.frame(this.age, this.lifetime, SHEET_FRAMES)
                : this.sheetCell;
        float du = (this.sprite.getU1() - this.sprite.getU0()) / SHEET_GRID;
        float dv = (this.sprite.getV1() - this.sprite.getV0()) / SHEET_GRID;
        this.u0 = this.sprite.getU0() + du * (frame % SHEET_GRID);
        this.u1 = this.u0 + du;
        this.v0 = this.sprite.getV0() + dv * (frame / SHEET_GRID);
        this.v1 = this.v0 + dv;
    }

    private static TextureAtlasSprite initialSprite(SpriteSet sprites, EnvironmentalParticleOptions options,
                                                    RandomSource random) {
        SpriteSet set = Objects.requireNonNull(sprites, "a sprite particle needs its sprite set");
        return switch (options.animation()) {
            case AGE, FIRST -> set.first();
            case RANDOM -> set.get(random);
        };
    }
}

