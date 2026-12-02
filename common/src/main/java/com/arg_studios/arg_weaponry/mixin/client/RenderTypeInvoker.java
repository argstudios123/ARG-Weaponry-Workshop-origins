package com.arg_studios.arg_weaponry.mixin.client;

import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Exposes vanilla's package-private {@code RenderType.create(String, RenderSetup)} to the bullet-hole renderer.
 *
 * <p>Vanilla's public factories do not offer a translucent entity render type with a view-space layering transform. The
 * reference implementation built exactly that type, and the layering transform is what keeps a decal from sharing the
 * block's depth value. This accessor keeps that fix inside Minecraft's own render-type machinery: the resulting type is a
 * normal vanilla {@link RenderType} backed by the public {@code RenderPipelines.ENTITY_TRANSLUCENT} pipeline, so Sodium,
 * Iris and other backends still see a vanilla object.</p>
 */
@Mixin(RenderType.class)
public interface RenderTypeInvoker {

    /**
     * Invokes {@code RenderType.create}.
     *
     * @param name  the diagnostic name
     * @param setup the prepared render setup
     * @return the new render type
     */
    @Invoker("create")
    static RenderType argWeaponry$create(String name, RenderSetup setup) {
        throw new AssertionError("Mixin invoker was not applied");
    }
}
