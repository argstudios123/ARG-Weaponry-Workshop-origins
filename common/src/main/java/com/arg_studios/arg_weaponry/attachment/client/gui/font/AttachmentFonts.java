package com.arg_studios.arg_weaponry.attachment.client.gui.font;

import com.arg_studios.arg_weaponry.Constants;
import com.mojang.blaze3d.font.GlyphProvider;
import com.mojang.blaze3d.font.TrueTypeGlyphProvider;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GlyphSource;
import net.minecraft.client.gui.font.FontOption;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.client.gui.font.GlyphStitcher;
import net.minecraft.client.gui.font.glyphs.EffectGlyph;
import net.minecraft.client.gui.font.providers.FreeTypeUtil;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.freetype.FT_Face;
import org.lwjgl.util.freetype.FreeType;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

/**
 * Loads the attachment interface's bundled sans-serif face, independently of the resource manager.
 *
 * <h2>Why this does not use a font JSON</h2>
 * <p>A {@code assets/<namespace>/font/*.json} definition is resolved through the {@code ResourceManager}, which is a stack
 * of resource packs. However unique the identifier is, any pack loaded above this mod can shadow that file - and shadowing
 * it would silently change the typeface of one of this mod's own interfaces. A namespaced id is necessary, but it does not
 * make a file private.</p>
 *
 * <p>So the face is not loaded through the font provider registry at all. The bytes are read from this mod's own class
 * loader ({@code getResourceAsStream}), which only ever sees the mod's packaged resources, and the FreeType face, the glyph
 * provider, the glyph atlas and the {@link Font} are built here, in memory. No resource pack can reach any step of that
 * chain.</p>
 *
 * <h2>What is never touched</h2>
 * <p>The game's global font, the font manager and every other screen keep their own {@code Font}. This class produces one
 * {@code Font} instance and the attachment screen draws with it; nothing else ever sees it. Because the provider ignores
 * the requested {@link FontDescription} and always answers with the bundled glyph source, the screen's existing draw calls
 * need no change either.</p>
 *
 * <h2>Lifecycle</h2>
 * <p>The glyph atlas is stitched into a texture through the game's {@code TextureManager}, and a resource reload replaces
 * every texture. {@link #invalidate()} drops the instance (closing its atlas and its FreeType face) and both loaders call
 * it from their client reload listener, so the next frame rebuilds the font against the reloaded texture manager. A
 * failure at any step is reported once and the screen falls back to the game's font: a typeface is presentation, never a
 * prerequisite for the interface working.</p>
 */
public final class AttachmentFonts {

    /** The resource, inside this mod's own jar, that holds the bundled face. */
    public static final String FONT_RESOURCE = "/assets/arg_weaponry/fonts/attachments/arg_attachments.ttf";

    /** The texture identifier the glyph atlas is stitched into; namespaced so it cannot collide with another mod's font. */
    public static final Identifier ATLAS = Identifier.fromNamespaceAndPath(Constants.MOD_ID, "attachments_ui_font");

    /**
     * The rasterisation size, in pixels.
     *
     * <p>Ten is chosen against the game's own font rather than for its own sake: a TrueType face rasterised at ten pixels
     * has a cap height of about seven pixels, which is the cap height of the vanilla font this interface is laid out
     * against. The composition therefore keeps its proportions when the mode is switched.</p>
     */
    public static final float SIZE = 10.0F;

    /**
     * How many times the face is rasterised above its logical size.
     *
     * <p>The logical size ({@link #SIZE}) is what the glyph <em>metrics</em> are expressed in, so it has to match the game
     * font's cap height or the whole layout would shift. The oversample factor does not touch the metrics: it multiplies the
     * rasterisation resolution of the atlas, and the provider divides the sampled glyph back down by the same factor.
     * Sixteen times is a 160-pixel em for text whose metrics stay at ten pixels: enough real texels to survive the design
     * canvas zoom, the element scale and Minecraft's GUI scale without looking like a 10-pixel bitmap that was scaled up.
     * The atlas page is 256 pixels, so 160 still leaves padding around a full em.</p>
     */
    public static final float OVERSAMPLE = 16.0F;

    private static Font custom;
    private static FontSet atlas;
    private static GlyphProvider provider;
    private static ByteBuffer faceMemory;
    private static FT_Face face;
    private static boolean failed;

    private AttachmentFonts() {
    }

    /**
     * Resolves the font the attachment screen should draw with.
     *
     * @param minecraft the game's own font, used for {@link AttachmentFontMode#MINECRAFT} and as the fallback
     * @return the bundled face in {@link AttachmentFontMode#ARG_CUSTOM} mode, otherwise {@code minecraft}
     */
    public static Font resolve(Font minecraft) {
        if (AttachmentFontMode.current() != AttachmentFontMode.ARG_CUSTOM) {
            return minecraft;
        }
        Font loaded = custom();
        return loaded == null ? minecraft : loaded;
    }

    /** @return whether the bundled face is currently loaded and usable. */
    public static boolean isLoaded() {
        return custom != null;
    }

    /**
     * @param view a glyph atlas texture view
     * @return whether it belongs to this screen's bundled face, so it can be sampled linearly without touching vanilla text
     */
    public static boolean ownsTexture(GpuTextureView view) {
        if (view == null || view.isClosed()) {
            return false;
        }
        try {
            String label = view.texture().getLabel();
            if (label == null || label.isEmpty()) {
                return false;
            }
            String prefix = ATLAS.toString();
            return label.equals(prefix) || label.startsWith(prefix + "/");
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    /**
     * @return the bundled face, loading it on first use
     */
    private static synchronized Font custom() {
        if (custom != null) {
            return custom;
        }
        if (failed) {
            return null;
        }
        try {
            byte[] bytes = readBundledFace();
            faceMemory = ByteBuffer.allocateDirect(bytes.length);
            faceMemory.put(bytes);
            faceMemory.flip();
            face = newFace(faceMemory);
            provider = new TrueTypeGlyphProvider(faceMemory, face, SIZE, OVERSAMPLE, 0.0F, 0.0F, "");
            atlas = new FontSet(new GlyphStitcher(Minecraft.getInstance().getTextureManager(), ATLAS));
            // "Always pass" is the provider filter that ignores the game's force-unicode and Japanese-variant options:
            // this screen's text is entirely its own, so those options have nothing to say about it.
            atlas.reload(List.of(new GlyphProvider.Conditional(provider, FontOption.Filter.ALWAYS_PASS)), Set.of());
            custom = new Font(new BundledProvider());
            Constants.LOG.info("[ARG] Attachment interface font loaded from {} (size {}, oversample {})",
                    FONT_RESOURCE, SIZE, OVERSAMPLE);
            return custom;
        } catch (Throwable failure) {
            failed = true;
            Constants.LOG.warn("[ARG] The bundled attachment interface font could not be loaded; the game's font is "
                    + "used instead: {}", failure.toString());
            closeQuietly();
            return null;
        }
    }

    /**
     * Reads the face out of this mod's own class loader.
     *
     * <p>Deliberately not {@code Minecraft.getResourceManager()}: that is the resource-pack stack. The class loader only
     * resolves files packaged in the mod jar, which is what makes the typeface impossible to shadow.</p>
     *
     * @return the font file's bytes
     * @throws IOException when the resource is missing or empty
     */
    private static byte[] readBundledFace() throws IOException {
        try (InputStream stream = AttachmentFonts.class.getResourceAsStream(FONT_RESOURCE)) {
            if (stream == null) {
                throw new IOException("the bundled font resource " + FONT_RESOURCE + " is missing");
            }
            byte[] bytes = stream.readAllBytes();
            if (bytes.length < 64) {
                throw new IOException("the bundled font resource " + FONT_RESOURCE + " is empty");
            }
            return bytes;
        }
    }

    /**
     * Creates the FreeType face over the memory buffer.
     *
     * @param buffer the font bytes, already flipped and kept alive by the caller
     * @return the face
     */
    private static FT_Face newFace(ByteBuffer buffer) {
        long library = FreeTypeUtil.getLibrary();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            PointerBuffer reference = stack.mallocPointer(1);
            FreeTypeUtil.assertError(FreeType.FT_New_Memory_Face(library, buffer, 0L, reference),
                    "Initializing the bundled attachment interface font");
            return FT_Face.create(reference.get(0));
        }
    }


    /**
     * Drops the loaded face and its atlas.
     *
     * <p>Called from both loaders' client resource-reload listener: the atlas lives in a texture, and a reload replaces
     * every texture, so the next frame has to rebuild it.</p>
     */
    public static synchronized void invalidate() {
        closeQuietly();
        failed = false;
    }

    private static void closeQuietly() {
        custom = null;
        if (atlas != null) {
            try {
                atlas.close();
            } catch (RuntimeException ignored) {
                // A texture manager that is already gone is not an error worth reporting.
            }
            atlas = null;
        }
        if (provider != null) {
            try {
                provider.close();
            } catch (RuntimeException ignored) {
                // Same: the face is being dropped either way.
            }
            provider = null;
        }
        if (face != null) {
            try {
                FreeType.FT_Done_Face(face);
            } catch (RuntimeException ignored) {
                // FreeType is shutting down or the face was already released.
            }
            face = null;
        }
        faceMemory = null;
    }

    /** @return a readable description of the face the screen is drawing with, for diagnostics. */
    public static String describe() {
        if (AttachmentFontMode.current() != AttachmentFontMode.ARG_CUSTOM) {
            return "minecraft";
        }
        return isLoaded() ? "arg_custom (" + SIZE + "px)" : "arg_custom (unavailable, minecraft used)";
    }

    /** @return the licence note shipped beside the face, or an empty string when there is none. */
    public static String licence() {
        try (InputStream stream = AttachmentFonts.class.getResourceAsStream(FONT_RESOURCE + ".txt")) {
            if (stream == null) {
                return "";
            }
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8).trim();
        } catch (IOException missing) {
            return "";
        }
    }

    /**
     * The provider the bundled face is drawn through.
     *
     * <p>It answers every {@link FontDescription} - including the game's own - with the bundled glyph source, which is what
     * lets the screen keep drawing plain strings through the existing {@code Font} API while every glyph comes from the
     * bundled face.</p>
     */
    private static final class BundledProvider implements Font.Provider {

        @Override
        public GlyphSource glyphs(FontDescription description) {
            return atlas == null ? null : atlas.source(false);
        }

        @Override
        public EffectGlyph effect() {
            return atlas == null ? null : atlas.whiteGlyph();
        }
    }
}
