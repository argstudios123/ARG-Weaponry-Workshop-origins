package com.arg_studios.arg_weaponry.weapon.aiming;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import com.arg_studios.arg_weaponry.weapon.animation.AnimationChannel;
import com.arg_studios.arg_weaponry.weapon.animation.AnimationFile;
import com.arg_studios.arg_weaponry.weapon.animation.BedrockAnimation;
import com.arg_studios.arg_weaponry.weapon.animation.BoneAnimation;
import com.arg_studios.arg_weaponry.weapon.animation.GlobalAdsOffsetLayer;
import com.arg_studios.arg_weaponry.weapon.animation.LoopMode;
import com.arg_studios.arg_weaponry.weapon.animation.SampledBone;
import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;

/**
 * Exclusive per-clip ownership of the {@code ads_offset} bone between the global {@code all_ads_offset} fallback and the
 * individual animation clips.
 *
 * <p>The rule is a priority, not a composition. A clip whose own authored data contains the {@code ads_offset} bone owns it
 * while it is the active animation: the global offset contributes <em>nothing</em> (no add, no replace, no blend) and the
 * clip's position, rotation and scale are preserved exactly. A clip that authors no {@code ads_offset} at all receives the
 * global offset. Ownership is read from the clip's bone list (the authored data), never from the sampled pose, so an authored
 * zero still owns the bone.</p>
 */
class GlobalAdsOffsetOwnershipTest {

    private static final String IDLE = "anim.model.idle";
    private static final String WALK = "anim.model.walk";
    private static final String RELOAD = "anim.model.reload";
    private static final String INSPECT = "anim.model.inspect";
    private static final String PLAIN = "anim.model.plain";
    private static final String GLOBAL = "anim.model.all_ads_offset";

    private static final Vec3 GLOBAL_ROT = new Vec3(-0.1F, -0.1F, 0.2F);
    private static final Vec3 GLOBAL_POS = new Vec3(-0.1F, 0.2F, 0.2F);

    private static final Vec3 RELOAD_ROT = new Vec3(3.0F, -4.0F, 5.0F);
    private static final Vec3 RELOAD_POS = new Vec3(1.0F, 2.0F, 3.0F);
    private static final Vec3 RELOAD_SCALE = new Vec3(1.5F, 0.5F, 2.0F);

    private static final Vec3 INSPECT_ROT = new Vec3(0.5F, 0.25F, -0.15F);
    private static final Vec3 INSPECT_POS = new Vec3(0.4F, -0.3F, 0.2F);

    private static final WeaponDefinition.AdsConstraint FULL_WEIGHT =
            new WeaponDefinition.AdsConstraint(true, true, 0.5, 1.0);

    @BeforeEach
    void setUp() {
        GlobalAdsOffsetLayer.reset();
    }

    // ---- 1. A clip without its own ads_offset receives the global offset -------------------------

    @Test
    void aClipWithoutItsOwnAdsOffsetReceivesTheGlobalOffset() {
        bindGlobal(document());
        WeaponPose idle = pose(IDLE, null);
        WeaponPose result = GlobalAdsOffsetLayer.apply(idle, FULL_WEIGHT, 1.0, 0.0F);
        assertNotNull(result.bone("ads_offset"), "the global offset provided the bone");
        assertAndVector(GLOBAL_ROT, result.bone("ads_offset").rotation(), "the global rotation is applied");
        assertAndVector(GLOBAL_POS, result.bone("ads_offset").position(), "the global position is applied");
    }

    // ---- 2 + 3. A clip with its own ads_offset keeps it; the global contributes NOTHING ----------

    @Test
    void aClipWithItsOwnAdsOffsetRetainsItsExactLocalTransform() {
        bindGlobal(document());
        WeaponPose reload = pose(RELOAD, new SampledBone("ads_offset", RELOAD_ROT, RELOAD_POS, RELOAD_SCALE));
        WeaponPose result = GlobalAdsOffsetLayer.apply(reload, FULL_WEIGHT, 1.0, 0.0F);
        assertSame(reload, result, "the pose is returned untouched when the clip owns the bone");
        assertAndVector(RELOAD_ROT, result.bone("ads_offset").rotation(), "the clip's own rotation is preserved exactly");
        assertAndVector(RELOAD_POS, result.bone("ads_offset").position(), "the clip's own position is preserved exactly");
        assertAndVector(RELOAD_SCALE, result.bone("ads_offset").scale(), "the clip's own scale is preserved exactly");
    }

    @Test
    void theGlobalOffsetContributesNothingToAClipThatOwnsAdsOffset() {
        bindGlobal(document());
        WeaponPose inspect = pose(INSPECT, new SampledBone("ads_offset", INSPECT_ROT, INSPECT_POS, null));
        WeaponPose result = GlobalAdsOffsetLayer.apply(inspect, FULL_WEIGHT, 1.0, 0.0F);
        // The owner's value is not the sum of its own offset and the global one.
        assertNotEqualsVec(new Vec3(INSPECT_ROT.x() + GLOBAL_ROT.x(), INSPECT_ROT.y() + GLOBAL_ROT.y(),
                INSPECT_ROT.z() + GLOBAL_ROT.z()), result.bone("ads_offset").rotation(),
                "the global rotation is NOT added to the owner's rotation");
        assertNotEqualsVec(new Vec3(INSPECT_POS.x() + GLOBAL_POS.x(), INSPECT_POS.y() + GLOBAL_POS.y(),
                INSPECT_POS.z() + GLOBAL_POS.z()), result.bone("ads_offset").position(),
                "the global position is NOT added to the owner's position");
        assertAndVector(INSPECT_ROT, result.bone("ads_offset").rotation(), "the owner's rotation is used as-is");
        assertAndVector(INSPECT_POS, result.bone("ads_offset").position(), "the owner's position is used as-is");
    }

    // ---- 4. Ownership comes from clip data, not from a non-neutral sample ------------------------

    @Test
    void aClipThatAuthorsAdsOffsetAtZeroStillOwnsTheBone() {
        bindGlobal(document());
        // The clip authors ads_offset (its data has the bone) but the sampled value is exactly zero: it must still own it.
        WeaponPose zero = pose(RELOAD, new SampledBone("ads_offset", Vec3.ZERO, Vec3.ZERO, null));
        WeaponPose result = GlobalAdsOffsetLayer.apply(zero, FULL_WEIGHT, 1.0, 0.0F);
        assertSame(zero, result, "an authored zero still owns the bone and gets no global offset");
        assertEquals(0.0F, result.bone("ads_offset").position().y(), 1.0E-6F,
                "the global offset must not leak onto the owned bone");
    }


    // ---- 5 + 6. Transitions between clips with different ownership ------------------------------

    @Test
    void theGlobalResumesWhenTransitioningBackToAClipWithoutItsOwnAdsOffset() {
        bindGlobal(document());
        // Owner (reload): the global contributes nothing.
        WeaponPose reload = pose(RELOAD, new SampledBone("ads_offset", RELOAD_ROT, RELOAD_POS, RELOAD_SCALE));
        assertSame(reload, GlobalAdsOffsetLayer.apply(reload, FULL_WEIGHT, 1.0, 0.0F),
                "the reload owns the bone, so the global is not applied");
        // Transitioned back to idle (authors no ads_offset): the global must take over again.
        WeaponPose idle = pose(IDLE, null);
        WeaponPose idleResult = GlobalAdsOffsetLayer.apply(idle, FULL_WEIGHT, 1.0, 0.0F);
        assertAndVector(GLOBAL_POS, idleResult.bone("ads_offset").position(),
                "the global offset resumes once the active clip no longer owns the bone");
    }

    @Test
    void ownershipIsDecidedPerClipNotPerPose() {
        bindGlobal(document());
        // Same pose shape, different active clip: one owns the bone, the other does not.
        Map<String, SampledBone> bones = new LinkedHashMap<>();
        bones.put("base", new SampledBone("base", null, new Vec3(0, 1, 0), null));
        WeaponPose ownerPose = new WeaponPose(RELOAD, 0.0, bones, List.of());
        WeaponPose plainPose = new WeaponPose(PLAIN, 0.0, bones, List.of());
        assertSame(ownerPose, GlobalAdsOffsetLayer.apply(ownerPose, FULL_WEIGHT, 1.0, 0.0F),
                "no ads_offset on the pose, but the reload clip owns the bone, so nothing is applied");
        assertNotNull(GlobalAdsOffsetLayer.apply(plainPose, FULL_WEIGHT, 1.0, 0.0F).bone("ads_offset"),
                "the same pose from a clip that authors no ads_offset receives the global offset");
    }

    // ---- Edges ----------------------------------------------------------------------------------

    @Test
    void whenNoDocumentIsBoundTheGlobalAppliesToEveryClip() {
        // Ownership cannot be resolved without the document, so the global offset falls back to applying to every clip.
        GlobalAdsOffsetLayer.tick(globalClip(), 0.0);
        WeaponPose reload = pose(RELOAD, new SampledBone("ads_offset", RELOAD_ROT, RELOAD_POS, RELOAD_SCALE));
        WeaponPose result = GlobalAdsOffsetLayer.apply(reload, FULL_WEIGHT, 1.0, 0.0F);
        assertNotNull(result.bone("ads_offset"), "the global offset still applies without a document");
        assertNotEqualsVec(RELOAD_POS, result.bone("ads_offset").position(),
                "the global position was composed (no ownership to exclude it)");
    }

    @Test
    void theGlobalContributesNothingBeforeAiming() {
        bindGlobal(document());
        WeaponPose idle = pose(IDLE, null);
        WeaponPose result = GlobalAdsOffsetLayer.apply(idle, FULL_WEIGHT, 0.0, 0.0F);
        assertEquals(null, result.bone("ads_offset"), "at zero ADS progress the global offset provides nothing");
    }

    @Test
    void theDocumentReportsOwnershipFromTheClipData() {
        AnimationFile document = document();
        assertTrue(GlobalAdsOffsetLayer.authorsAdsOffset(document, RELOAD), "the reload clip authors ads_offset");
        assertTrue(GlobalAdsOffsetLayer.authorsAdsOffset(document, INSPECT), "the inspect clip authors ads_offset");
        assertTrue(!GlobalAdsOffsetLayer.authorsAdsOffset(document, IDLE), "the idle clip authors no ads_offset");
        assertTrue(!GlobalAdsOffsetLayer.authorsAdsOffset(document, "anim.model.missing"), "an unknown clip owns nothing");
    }


    // ---------------------------------------------------------------- helpers

    private static void bindGlobal(AnimationFile document) {
        // A zero-length tick binds both the clip and the document without advancing the clock (samples frame 0).
        GlobalAdsOffsetLayer.tick(globalClip(), document, 0.0);
        assertNotNull(GlobalAdsOffsetLayer.clip(), "the global clip is bound");
        assertNotNull(GlobalAdsOffsetLayer.file(), "the document is bound so ownership can be resolved");
    }

    private static WeaponPose pose(String animationName, SampledBone adsOffset) {
        Map<String, SampledBone> bones = new LinkedHashMap<>();
        bones.put("base", new SampledBone("base", null, new Vec3(0, 1, 0), null));
        if (adsOffset != null) {
            bones.put("ads_offset", adsOffset);
        }
        return new WeaponPose(animationName, 0.0, bones, List.of());
    }

    private static BedrockAnimation globalClip() {
        return new BedrockAnimation(GLOBAL, 1.0, LoopMode.LOOP, Map.of("ads_offset",
                new BoneAnimation("ads_offset",
                        AnimationChannel.Constant.ofVector(GLOBAL_ROT),
                        AnimationChannel.Constant.ofVector(GLOBAL_POS),
                        null)));
    }

    /**
     * A weapon document where idle/walk/plain author no {@code ads_offset} and reload/inspect do - the ownership split the
     * tests rely on.
     */
    private static AnimationFile document() {
        Map<String, BedrockAnimation> clips = new LinkedHashMap<>();
        clips.put(IDLE, nonOwnerClip(IDLE));
        clips.put(WALK, nonOwnerClip(WALK));
        clips.put(PLAIN, nonOwnerClip(PLAIN));
        clips.put(RELOAD, ownerClip(RELOAD, RELOAD_ROT, RELOAD_POS, RELOAD_SCALE));
        clips.put(INSPECT, ownerClip(INSPECT, INSPECT_ROT, INSPECT_POS, null));
        return new AnimationFile(new ResourceId("test", "anim"), "1.8.0", clips);
    }

    private static BedrockAnimation nonOwnerClip(String name) {
        return new BedrockAnimation(name, 1.0, LoopMode.LOOP, Map.of("base",
                new BoneAnimation("base", null, AnimationChannel.Constant.ofVector(new Vec3(0, 1, 0)), null)));
    }

    private static BedrockAnimation ownerClip(String name, Vec3 rotation, Vec3 position, Vec3 scale) {
        Map<String, BoneAnimation> bones = new LinkedHashMap<>();
        bones.put("base", new BoneAnimation("base", null, AnimationChannel.Constant.ofVector(new Vec3(0, 1, 0)), null));
        bones.put("ads_offset", new BoneAnimation("ads_offset",
                AnimationChannel.Constant.ofVector(rotation),
                AnimationChannel.Constant.ofVector(position),
                scale == null ? null : AnimationChannel.Constant.ofVector(scale)));
        return new BedrockAnimation(name, 1.0, LoopMode.LOOP, bones);
    }

    private static void assertAndVector(Vec3 expected, Vec3 actual, String message) {
        assertNotNull(actual, message);
        assertEquals(expected.x(), actual.x(), 1.0E-5F, message + " (x)");
        assertEquals(expected.y(), actual.y(), 1.0E-5F, message + " (y)");
        assertEquals(expected.z(), actual.z(), 1.0E-5F, message + " (z)");
    }

    private static void assertNotEqualsVec(Vec3 unexpected, Vec3 actual, String message) {
        assertNotNull(actual, message);
        boolean same = Math.abs(unexpected.x() - actual.x()) < 1.0E-4F
                && Math.abs(unexpected.y() - actual.y()) < 1.0E-4F
                && Math.abs(unexpected.z() - actual.z()) < 1.0E-4F;
        assertTrue(!same, message);
    }
}

