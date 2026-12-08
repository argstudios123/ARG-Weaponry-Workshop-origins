package com.arg_studios.arg_weaponry.weapon.animation;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.Vec3;
import com.google.gson.JsonElement;

/**
 * The landing reaction must return to the idle pose with no step (Issue 1: "Landing -> Idle snaps").
 *
 * <h2>The snap this pins</h2>
 * <p>The shipped landing clips animate the {@code base} bone with an <em>absolute</em> root (its opening height continues the
 * airborne hold). The movement layer is composed <em>additively</em> over the idle base clip, which already carries the
 * idle's own root height and sway. Before the fix a standing landing fed the whole frozen idle root into the reaction, so the
 * composed root sat at roughly <em>twice</em> the idle height for the length of the reaction and then dropped back to the single
 * idle height the tick the reaction ended - the visible landing-to-idle snap. The fix makes a standing landing contribute only
 * the reaction <em>delta</em>, so the composed pose dips with the reaction's arc and settles exactly onto the idle with no step.</p>
 *
 * <p>The base pose here has a non-zero root height and rotation - a real idle sways the root - so the additive double is
 * unmistakable. A base pose whose root is zero (as most movement tests use) cannot tell the two behaviours apart.</p>
 */
class MovementLayerLandingIdleContinuityTest {

    private static final double TICK = 0.05;

    /** The idle base root: a height and a yaw, both non-zero, so an additive double of the idle root shows up. */
    private static final Vec3 IDLE_ROOT_POSITION = new Vec3(0.0F, 0.4F, 0.0F);

    @Test
    void aStandingLandingSettlesBackOntoTheIdleWithNoStep() throws Exception {
        MovementLayer layer = new MovementLayer();
        layer.bind(parse());
        WeaponPose base = basePose();
        double baseY = IDLE_ROOT_POSITION.y();

        for (int tick = 0; tick < 8; tick++) {
            layer.update(MovementState.STILL, TICK, true, 1.0, false, false, base);
        }
        for (int tick = 0; tick < 5; tick++) {
            layer.update(airborne(0.42), TICK, true, 1.0, false, false, base);
        }
        for (int tick = 0; tick < 6; tick++) {
            layer.update(airborne(0.0), TICK, true, 1.0, false, false, base);
        }

        double previousComposed = Double.NaN;
        double maxStep = 0.0;
        double minComposed = Double.MAX_VALUE;
        double lastComposed = Double.NaN;
        for (int tick = 0; tick < 28; tick++) {
            layer.update(MovementState.STILL, TICK, true, 1.0, false, false, base);
            double composed = composedRootY(layer, baseY);
            minComposed = Math.min(minComposed, composed);
            // Skip the first few standing ticks: those are the airborne->ground cross-fade (the jump settling), which is a
            // different transition from the end of the landing reaction this test is about.
            if (tick >= 5 && !Double.isNaN(previousComposed)) {
                maxStep = Math.max(maxStep, Math.abs(composed - previousComposed));
            }
            previousComposed = composed;
            lastComposed = composed;
        }
        assertTrue(minComposed < baseY - 0.3,
                "the reaction still dips the weapon visibly below the idle (lowest " + minComposed + ")");
        assertTrue(maxStep < 0.3,
                "no single tick steps the composed root as the reaction ends (the old double-to-single tick was ~" + baseY
                        + "); the largest step is " + maxStep);
        assertTrue(Math.abs(lastComposed - baseY) < 0.15,
                "and it settles exactly on the idle pose (" + lastComposed + " vs " + baseY + ")");
    }

    private static double composedRootY(MovementLayer layer, double baseY) {
        WeaponPose pose = layer.pose(0.0);
        if (pose == null || pose.bone("base") == null || pose.bone("base").position() == null) {
            return baseY;
        }
        return pose.bone("base").position().y() + baseY;
    }

    private static WeaponPose basePose() {
        return new WeaponPose("anim.model.idle", 0.0,
                Map.of("base", new SampledBone("base", Vec3.ZERO, IDLE_ROOT_POSITION, null),
                        "left_hand", new SampledBone("left_hand", Vec3.ZERO, new Vec3(1.0F, 2.0F, 3.0F), null)),
                List.of());
    }

    private static MovementState airborne(double verticalVelocity) {
        return MovementState.of(0.0, 0.0, false, true, LocomotionIntent.NONE, verticalVelocity);
    }

    private static AnimationFile parse() throws Exception {
        String resource = "assets/arg_weaponry/weapon_packs/arg_default_pack/assets/arg_pack/"
                + "default_animations/weapons/assault_rifles/rifle_default_anims.animation.json";
        InputStream stream = MovementLayerLandingIdleContinuityTest.class.getClassLoader().getResourceAsStream(resource);
        String text;
        if (stream != null) {
            text = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } else {
            Path path = Path.of("src/main/resources", resource);
            if (!Files.exists(path)) {
                path = Path.of("common/src/main/resources", resource);
            }
            text = Files.readString(path, StandardCharsets.UTF_8);
        }
        JsonElement root = JsoncReader.parse(text);
        ValidationReport report = new ValidationReport();
        return BedrockAnimationParser.parse("arg_default_pack",
                new ResourceId("arg_pack", "landing_continuity"), resource, root.getAsJsonObject(), report);
    }
}
