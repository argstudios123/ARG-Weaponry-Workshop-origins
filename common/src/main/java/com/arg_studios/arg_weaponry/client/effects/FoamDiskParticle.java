package com.arg_studios.arg_weaponry.client.effects;

import com.arg_studios.arg_weaponry.weapon.effects.EnvironmentalParticleOptions;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * The foam disk that is left on the fluid surface after a water or lava impact.
 *
 * <p>It is the only part of the splash that keeps a piece of geometry of its own: one flat, horizontal quad lying on the
 * surface. A fluid impact is round, so a camera-facing billboard would tilt with the player's view and betray the trick;
 * a quad fixed to the horizontal plane reads as a flat patch of foam from every angle, and the copy drawn with the
 * opposite normal keeps it visible from below as well.</p>
 *
 * <p>The disk expands while it fades, which is what sells the impact: it starts smaller than a droplet and spreads out
 * until it is more than three times that width before it disappears. Because it is a single quad, a whole volley of
 * shotgun pellets costs one quad per impact, so the particle budget stays low.</p>
 *
 * <p>A particle identifier whose path ends in {@code _foam} selects this renderer. Every other ARG-managed identifier
 * keeps the ordinary sprite particle, so a pack without a foam texture, or without a foam recipe at all, still gets the
 * complete 2D effect.</p>
 */
public final class FoamDiskParticle extends SingleQuadParticle {

    /** The disk width at scale {@code 1.0} before it starts expanding, in blocks. */
    private static final float BASE_SIZE = 0.10F;

    /** How much wider than {@link #BASE_SIZE} the disk becomes at the end of its life. */
    private static final float GROWTH = 2.6F;

    /** The opacity of the foam at the start of the expansion; the texture carries the rest of the look. */
    private static final float PEAK_ALPHA = 0.85F;

    /** The lifetime used when the recipe leaves it at {@code 0}. */
    private static final int DEFAULT_LIFETIME = 20;

    /** The fade starts at this fraction of the lifetime. */
    private static final float FADE_START = 0.35F;

    private static final float HALF_PI = (float) (Math.PI / 2.0D);
    private static final float TAU = (float) (Math.PI * 2.0D);

    /** The smallest per-disk size multiplier; two impacts of the same weapon still cover a different area. */
    private static final float SIZE_JITTER_FLOOR = 0.92F;
    private static final float SIZE_JITTER_RANGE = 0.16F;
    private static final float LIFETIME_JITTER_FLOOR = 0.90F;
    private static final float LIFETIME_JITTER_RANGE = 0.20F;

    private final float baseSize;
    /** The rotation of the foam texture around the vertical axis; the bubble ring never lands twice the same way. */
    private final float yaw;
    private final Quaternionf rotation = new Quaternionf();

    private FoamDiskParticle(ClientLevel level, double x, double y, double z, TextureAtlasSprite sprite,
                             EnvironmentalParticleOptions options) {
        super(level, x, y, z, sprite);
        this.baseSize = BASE_SIZE * options.scale()
                * (SIZE_JITTER_FLOOR + this.random.nextFloat() * SIZE_JITTER_RANGE);
        this.yaw = this.random.nextFloat() * TAU;
        this.gravity = 0.0F;
        this.friction = 1.0F;
        this.hasPhysics = false;
        this.quadSize = this.baseSize;
        this.setSize(this.baseSize, 0.0F);
        this.alpha = PEAK_ALPHA;
        int base = options.lifetime() > 0 ? options.lifetime() : DEFAULT_LIFETIME;
        this.lifetime = Math.max(4, Math.round(base
                * (LIFETIME_JITTER_FLOOR + this.random.nextFloat() * LIFETIME_JITTER_RANGE)));
    }

    /**
     * @param level   the client level
     * @param x       the impact x
     * @param y       the impact y
     * @param z       the impact z
     * @param sprites the sprite set of the foam particle type, never {@code null}
     * @param options the resolved recipe
     * @return the disk, or {@code null} when this client resolved no foam sprite and the 2D particle must be used instead
     */
    static FoamDiskParticle create(ClientLevel level, double x, double y, double z, SpriteSet sprites,
                                   EnvironmentalParticleOptions options) {
        TextureAtlasSprite sprite = sprites.first();
        return sprite == null ? null : new FoamDiskParticle(level, x, y, z, sprite, options);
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
        float progress = this.age / (float) Math.max(1, this.lifetime);
        this.alpha = PEAK_ALPHA * (1.0F - ParticleEasing.smoothstep(FADE_START, 1.0F, progress));
    }

    @Override
    public void extract(QuadParticleRenderState state, Camera camera, float partialTick) {
        if (this.alpha <= 0.0F) {
            return;
        }
        Vec3 cameraPos = camera.position();
        float x = (float) (this.x - cameraPos.x());
        // A hair above the fluid surface keeps the disk from z-fighting with the water or lava top face.
        float y = (float) (this.y - cameraPos.y()) + 0.012F;
        float z = (float) (this.z - cameraPos.z());
        float progress = Mth.clamp((this.age + partialTick) / Math.max(1, this.lifetime), 0.0F, 1.0F);
        float size = this.baseSize * (0.55F + GROWTH * progress);
        int color = ARGB.colorFromFloat(Mth.clamp(this.alpha, 0.0F, 1.0F), 1.0F, 1.0F, 1.0F);
        int light = this.getLightCoords(partialTick);
        float u0 = this.sprite.getU0();
        float u1 = this.sprite.getU1();
        float v0 = this.sprite.getV0();
        float v1 = this.sprite.getV1();
        // The particle pipeline culls back faces, so the disk is emitted once per side.
        for (int face = 0; face < 2; face++) {
            this.rotation.identity().rotateY(this.yaw).rotateX(face == 0 ? HALF_PI : -HALF_PI);
            state.add(getLayer(), x, y, z, this.rotation.x, this.rotation.y, this.rotation.z, this.rotation.w,
                    size, u0, u1, v0, v1, color, light);
        }
    }

    @Override
    protected SingleQuadParticle.Layer getLayer() {
        // The particle atlas is translucent; the foam PNG carries its own alpha.
        return SingleQuadParticle.Layer.TRANSLUCENT;
    }
}
