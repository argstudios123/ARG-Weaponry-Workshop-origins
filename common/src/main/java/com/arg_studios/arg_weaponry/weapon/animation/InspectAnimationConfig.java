package com.arg_studios.arg_weaponry.weapon.animation;


public final class InspectAnimationConfig {


    public static final float SPRINT_MOVEMENT_ANIMATION_SPEED = 1.19F;

    private InspectAnimationConfig() {
    }

    /**
     * @return {@link #SPRINT_MOVEMENT_ANIMATION_SPEED} as a safe rate multiplier: the configured value when it is finite
     *         and positive, {@code 1.0} (the ordinary walking rate) otherwise
     */
    public static double sprintMovementRate() {
        float configured = SPRINT_MOVEMENT_ANIMATION_SPEED;
        return Float.isFinite(configured) && configured > 0.0F ? configured : 1.0D;
    }
}
