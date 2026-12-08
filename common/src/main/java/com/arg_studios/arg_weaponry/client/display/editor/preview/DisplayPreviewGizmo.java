package com.arg_studios.arg_weaponry.client.display.editor.preview;

/**
 * Move/rotate gizmo hit-testing and drag math for the display editor preview.
 *
 * <p>Axes are projected into the preview rectangle from the orbit camera (or identity in first-person).
 * Dragging an axis updates one TX/TY/TZ or RX/RY/RZ value. Pure, so tests can pin the mapping.</p>
 */
public final class DisplayPreviewGizmo {

    public enum Mode {
        MOVE, ROTATE
    }

    public enum Axis {
        X, Y, Z
    }

    /** Pixel length of each axis from the origin. */
    public static final int ARM = 42;

    /** Hit slop around an axis, in pixels. */
    public static final float HIT = 10.0F;

    private DisplayPreviewGizmo() {
    }

    /**
     * Screen-space direction of one world axis after the orbit camera.
     *
     * @param yawDeg   camera yaw
     * @param pitchDeg camera pitch
     * @param axis     the world axis
     * @param firstPerson whether the view is locked first-person (identity)
     * @return {dx, dy} in GUI pixels, y-down
     */
    public static float[] screenAxis(float yawDeg, float pitchDeg, Axis axis, boolean firstPerson) {
        float x;
        float y;
        float z;
        switch (axis) {
            case X -> {
                x = 1.0F;
                y = 0.0F;
                z = 0.0F;
            }
            case Y -> {
                x = 0.0F;
                y = 1.0F;
                z = 0.0F;
            }
            default -> {
                x = 0.0F;
                y = 0.0F;
                z = 1.0F;
            }
        }
        if (!firstPerson) {
            float yaw = (float) Math.toRadians(-yawDeg);
            float pitch = (float) Math.toRadians(pitchDeg);
            float cosY = (float) Math.cos(yaw);
            float sinY = (float) Math.sin(yaw);
            float x1 = x * cosY + z * sinY;
            float z1 = -x * sinY + z * cosY;
            float cosP = (float) Math.cos(pitch);
            float sinP = (float) Math.sin(pitch);
            float y2 = y * cosP - z1 * sinP;
            float z2 = y * sinP + z1 * cosP;
            x = x1;
            y = y2;
            z = z2;
        }
        return new float[] {x * ARM, -y * ARM};
    }

    /**
     * @param mx      mouse X
     * @param my      mouse Y
     * @param ox      gizmo origin X
     * @param oy      gizmo origin Y
     * @param axes    screen axes for X, Y, Z
     * @return the nearest axis within {@link #HIT}, or {@code null}
     */
    public static Axis hit(float mx, float my, float ox, float oy, float[][] axes) {
        Axis best = null;
        float bestDist = HIT;
        Axis[] order = Axis.values();
        for (int i = 0; i < order.length; i++) {
            float dist = distanceToSegment(mx, my, ox, oy, ox + axes[i][0], oy + axes[i][1]);
            if (dist < bestDist) {
                bestDist = dist;
                best = order[i];
            }
        }
        return best;
    }

    /**
     * @param mx     mouse X
     * @param my     mouse Y
     * @param rings  projected ring polylines for X,Y,Z
     * @return the nearest ring within {@link #HIT}, or {@code null}
     */
    public static Axis hitRing(float mx, float my, float[][][] rings) {
        Axis best = null;
        float bestDist = HIT;
        Axis[] order = Axis.values();
        for (int i = 0; i < order.length; i++) {
            float[][] ring = rings[i];
            for (int p = 0; p < ring.length; p++) {
                float[] a = ring[p];
                float[] b = ring[(p + 1) % ring.length];
                float dist = distanceToSegment(mx, my, a[0], a[1], b[0], b[1]);
                if (dist < bestDist) {
                    bestDist = dist;
                    best = order[i];
                }
            }
        }
        return best;
    }

    /**
     * Move drag: mouse delta projected onto the screen axis, in display-view units.
     *
     * @param dx         mouse delta X
     * @param dy         mouse delta Y
     * @param axisScreen the screen axis
     * @return the translation delta
     */
    public static float moveDelta(float dx, float dy, float[] axisScreen) {
        float len = length(axisScreen[0], axisScreen[1]);
        if (len < 1.0E-3F) {
            return 0.0F;
        }
        float t = (dx * axisScreen[0] + dy * axisScreen[1]) / (len * len);
        return t * 8.0F;
    }

    /**
     * Rotate drag: change in angle around the gizmo origin, in degrees.
     *
     * @param ox   origin X
     * @param oy   origin Y
     * @param px   previous mouse X
     * @param py   previous mouse Y
     * @param mx   current mouse X
     * @param my   current mouse Y
     * @return degrees
     */
    public static float rotateDelta(float ox, float oy, float px, float py, float mx, float my) {
        float a0 = (float) Math.atan2(py - oy, px - ox);
        float a1 = (float) Math.atan2(my - oy, mx - ox);
        float deg = (float) Math.toDegrees(a1 - a0);
        if (deg > 180.0F) {
            deg -= 360.0F;
        }
        if (deg < -180.0F) {
            deg += 360.0F;
        }
        return deg;
    }

    private static float distanceToSegment(float px, float py, float ax, float ay, float bx, float by) {
        float abx = bx - ax;
        float aby = by - ay;
        float len2 = abx * abx + aby * aby;
        if (len2 < 1.0E-4F) {
            return length(px - ax, py - ay);
        }
        float t = ((px - ax) * abx + (py - ay) * aby) / len2;
        t = Math.max(0.0F, Math.min(1.0F, t));
        return length(px - (ax + t * abx), py - (ay + t * aby));
    }

    private static float length(float x, float y) {
        return (float) Math.sqrt(x * x + y * y);
    }
}
