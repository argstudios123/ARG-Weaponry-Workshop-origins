package com.arg_studios.arg_weaponry.attachment;

import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.LEFT;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.add;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.assertNear;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.distance;
import static com.arg_studios.arg_weaponry.attachment.ArmCompositionFixture.subtract;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.weapon.animation.WeaponPose;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

/**
 * The end-to-end arm pipeline of one held weapon: the installed attachment's locator is the base, and the authored clip is
 * the offset.
 *
 * <p>The contract is the one the animator authored: a clip that carries the arm away from its rest pose is drawn as its
 * authored frame, and the locator base is drawn while the clip holds the rest pose. The offset copy of the authored frame the
 * composition used to draw put the hand beside the magazine instead of on it.</p>
 */
class ArmPosePipelineTest {

    @Test
    void theAuthoredFrameIsWhatTheRendererReceives(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        WeaponPose authored = fixture.sample("anim.model.reload", 1.1);
        Vec3 base = fixture.base(authored).bone(LEFT).position();
        Vec3 reference = fixture.reference().bone(LEFT).position();
        WeaponPose drawn = fixture.compose(authored, fixture.influence("anim.model.reload", 1.1),
                fixture.base(authored), null, 0.0F, 1.0F);

        assertNear(authored.bone(LEFT).position(), drawn.bone(LEFT).position(), 1.0E-4,
                "the clip's authored arm frame is exactly what the renderer receives");
        assertTrue(distance(drawn.bone(LEFT).position(), base) > 1.0F,
                "and it is away from the locator, because the clip carries the hand to the magazine");
    }

    @Test
    void theGripBaseIsTheFoundationOfEveryArmAnimation(@TempDir Path root) throws Exception {
        ArmCompositionFixture fixture = new ArmCompositionFixture(root);
        Vec3 reference = fixture.reference().bone(LEFT).position();
        for (String clip : List.of("anim.model.idle", "anim.model.reload", "anim.model.inspect",
                "anim.model.fire", "anim.model.draw", "anim.model.holster", "anim.model.melee_1")) {
            WeaponPose authored = fixture.sample(clip, 0.5);
            Vec3 base = fixture.base(authored).bone(LEFT).position();
            WeaponPose drawn = fixture.compose(authored, fixture.influence(clip, 0.5), fixture.base(authored),
                    null, 0.0F, 1.0F);
            fixture.assertDrawnArm(authored, drawn, clip);
            assertNotNull(drawn.bone(LEFT).rotation(), clip + " always composes the arm's rotation");
        }
    }
}
