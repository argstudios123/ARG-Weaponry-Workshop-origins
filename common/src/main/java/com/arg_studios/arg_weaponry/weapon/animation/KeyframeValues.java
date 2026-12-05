package com.arg_studios.arg_weaponry.weapon.animation;

import com.arg_studios.arg_weaponry.weapon.model.Vec3;


public final class KeyframeValues {

    private KeyframeValues() {
    }


    public static Vec3 outgoing(Keyframe keyframe) {
        return keyframe.value();
    }
    public static Vec3 incoming(Keyframe keyframe) {
        return keyframe.hasPre() ? keyframe.pre() : keyframe.value();
    }
    public static Vec3 exact(Keyframe keyframe) {
        return outgoing(keyframe);
    }
    public static boolean isDiscontinuous(Keyframe keyframe) {
        return keyframe.hasPre() && keyframe.hasPost() && !keyframe.pre().equals(keyframe.post());
    }
}
