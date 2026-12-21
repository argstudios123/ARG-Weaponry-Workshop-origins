package com.arg_studios.arg_weaponry.optimization;

import com.arg_studios.arg_weaponry.weapon.model.BoneMesh;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;


public interface FastVertexWriter {


    boolean write(BoneMesh mesh, PoseStack.Pose pose, VertexConsumer buffer, int lightCoords, int[] cornerOrder);

    /** @return a short name for the log */
    String name();
}
