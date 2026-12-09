package com.arg_studios.arg_weaponry.client.display.editor.preview;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.arg_studios.arg_weaponry.client.display.DisplayTransform;
import com.arg_studios.arg_weaponry.client.display.DisplayTransformMatrix;
import com.arg_studios.arg_weaponry.client.render.ViewBoneTransform;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

/**
 * Identity first-person placement keeps a cube's projected aspect, matching a vanilla centred item.
 */
class AttachmentFirstPersonAspectTest {

    @Test
    void identityAttachmentAndVanillaCubeShareFirstPersonAspect() {
        DisplayPreviewCamera live = new DisplayPreviewCamera();
        live.syncContext("firstperson_righthand");
        DisplayPreviewProjection.Camera camera = DisplayPreviewProjection.of(live, 8, 8, 900, 700);
        Matrix4f hand = DisplayPreviewVanilla.firstPersonItem(false);
        Matrix4f attachment = new Matrix4f(hand)
                .mul(DisplayTransformMatrix.of(DisplayTransform.IDENTITY))
                .mul(ViewBoneTransform.staticItemPlacement());
        Matrix4f vanilla = new Matrix4f(hand).translate(-0.5F, -0.5F, -0.5F);
        float attachmentAspect = projectedAspect(camera, attachment, attachmentCube());
        float vanillaAspect = projectedAspect(camera, vanilla, vanillaCube());
        assertEquals(vanillaAspect, attachmentAspect, 0.05F,
                "identity first-person attachment aspect=" + attachmentAspect + " vanilla=" + vanillaAspect);
    }

    private static float[][] attachmentCube() {
        return new float[][] {
                {-8, 0, -8}, {8, 0, -8}, {-8, 16, -8}, {8, 16, -8},
                {-8, 0, 8}, {8, 0, 8}, {-8, 16, 8}, {8, 16, 8}
        };
    }

    private static float[][] vanillaCube() {
        return new float[][] {
                {0, 0, 0}, {1, 0, 0}, {0, 1, 0}, {1, 1, 0},
                {0, 0, 1}, {1, 0, 1}, {0, 1, 1}, {1, 1, 1}
        };
    }

    private static float projectedAspect(DisplayPreviewProjection.Camera camera, Matrix4f item, float[][] corners) {
        float minX = Float.POSITIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY;
        float maxY = Float.NEGATIVE_INFINITY;
        for (float[] corner : corners) {
            Matrix4f at = new Matrix4f(item).translate(corner[0], corner[1], corner[2]);
            float[] p = DisplayPreviewProjection.projectItemOrigin(camera, at);
            minX = Math.min(minX, p[0]);
            minY = Math.min(minY, p[1]);
            maxX = Math.max(maxX, p[0]);
            maxY = Math.max(maxY, p[1]);
        }
        float height = Math.max(1.0E-4F, maxY - minY);
        return (maxX - minX) / height;
    }
}
