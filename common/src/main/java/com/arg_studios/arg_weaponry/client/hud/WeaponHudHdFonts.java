package com.arg_studios.arg_weaponry.client.hud;

import com.arg_studios.arg_weaponry.Constants;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.font.GlyphProvider;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.JsonOps;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.font.AllMissingGlyphProvider;
import net.minecraft.client.gui.font.FontOption;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.client.gui.font.GlyphStitcher;
import net.minecraft.client.gui.font.providers.GlyphProviderDefinition;
import net.minecraft.client.gui.font.providers.TrueTypeGlyphProviderDefinition;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.jspecify.annotations.Nullable;

import java.io.Reader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Builds and caches genuine high-resolution variants of custom HUD fonts.
 *
 * <h2>How the resolution is applied</h2>
 * <p>Minecraft's TrueType provider rasterizes at {@code size * oversample} pixels and divides every glyph metric by
 * {@code oversample}. A variant is built by loading the same font definitions with {@code oversample * resolution_scale}; the
 * glyphs are therefore rasterized with more real detail while their advance, bearings and quad size remain the displayed size
 * they had before. Bitmap and unihex providers are copied into the private variant unchanged - upscaling a fixed bitmap would
 * only blur it, so those fonts keep their original rasterization while still getting an isolated identity for filtering and
 * single-pass bold/italic.</p>
 *
 * <h2>Why variants instead of changing the shared font</h2>
 * <p>A font resource is shared by every element that names it, but each element may request a different resolution, filtering
 * and style. Each (font, resolution, filtering) triple therefore gets its own synthetic font id and its own {@link FontSet};
 * {@code FontManagerMixin} hands that set to Minecraft's normal text pipeline. The original font id is never mutated, so menus,
 * other mods and other HUD elements can never be affected by one element's filtering. No element's configuration overwrites
 * another's.</p>
 *
 * <h2>Lifecycle and limits</h2>
 * <p>Variants are built only after a resolution has been requested for a short settle window, then reused for every frame. A
 * bounded cache and per-variant atlas-page cap keep memory finite; a failed allocation falls back to the base font without
 * changing its sampling. Every variant is closed and its textures released when the font manager reloads, updates options or
 * closes.</p>
 */
public final class WeaponHudHdFonts {

    /** Path prefix of every synthetic HD font id. */
    private static final String TEXTURE_PREFIX = HudFontRasterization.VARIANT_PATH_PREFIX;

    private static final HudFontVariantCache<Variant> VARIANTS =
            new HudFontVariantCache<>(HudFontRasterization.MAX_VARIANTS);

    private static final Map<Identifier, Variant> BY_ID = new HashMap<>();
    private static final Set<String> REPORTED = new HashSet<>();
    private static final HudFontSettleGate SETTLE = new HudFontSettleGate(HudFontRasterization.SETTLE_NANOS);
    private static int nextSuffix;

    private WeaponHudHdFonts() {
    }

    /**
     * Resolves the font id HUD text must use for one element.
     *
     * <p>Returns the base font while a new resolution settles, when the font has no scalable provider, when the cache is full or
     * when rasterization fails. The caller can therefore always draw something.</p>
     *
     * @param font            the base custom font id
     * @param resolutionScale the element's configured resolution multiplier
     * @param filtering       the element's configured sampling mode
     * @return the variant id, or {@code font} when no isolated variant is available
     */
    public static synchronized Identifier renderFont(Identifier font, double resolutionScale,
                                                     WeaponHudConfig.FontFiltering filtering) {
        if (font == null) {
            return null;
        }
        double scale = HudFontRasterization.normalizeResolution(resolutionScale);
        WeaponHudConfig.FontFiltering mode = filtering == null
                ? WeaponHudConfig.TextStyle.DEFAULT_FILTERING : filtering;
        String key = key(font, scale, mode);
        Variant cached = VARIANTS.get(key);
        if (cached != null) {
            return cached.id();
        }
        if (!SETTLE.ready(key, System.nanoTime())) {
            return font;
        }
        if (!VARIANTS.hasRoom()) {
            reportOnce("cap|" + key, "[ARG] The HUD font '" + font + "' at resolution " + scale + " (" + mode.key()
                    + ") was not cached: the HD font cache is full (" + HudFontRasterization.MAX_VARIANTS
                    + " variants). The base font is used without changing its sampling.");
            return font;
        }
        try {
            Variant variant = build(font, scale, mode);
            if (variant == null || !VARIANTS.put(key, variant)) {
                if (variant != null) {
                    variant.close();
                }
                reportOnce("failed|" + key, "[ARG] The isolated HUD font variant '" + key
                        + "' could not be built; the base font is used without changing its sampling.");
                return font;
            }
            BY_ID.put(variant.id(), variant);
            reportOnce("built|" + key, "[ARG] HUD font variant '" + font + "' ready at resolution " + scale
                    + ", filtering " + mode.key() + " (rasterized oversample " + variant.oversample() + ").");
            return variant.id();
        } catch (Throwable error) {
            reportOnce("failed|" + key, "[ARG] The HD variant of HUD font '" + font + "' at resolution " + scale
                    + " could not be built; the base font is used: " + error.getMessage());
            return font;
        }
    }

    /**
     * @param id a synthetic id handed to the text pipeline
     * @return the variant's font set, or {@code null} when the id is not one of ours
     */
    public static synchronized @Nullable FontSet fontSet(Identifier id) {
        Variant variant = BY_ID.get(id);
        return variant == null ? null : variant.fontSet();
    }

    /**
     * @param id a font id used by text
     * @return whether the id is one of this manager's private HUD variants
     */
    public static boolean isVariant(Identifier id) {
        return id != null && HudFontRasterization.isVariantId(id.getNamespace(), id.getPath());
    }

    /**
     * @param texturePrefix a font atlas texture prefix
     * @return whether the prefix belongs to a private HUD variant
     */
    public static boolean owns(Identifier texturePrefix) {
        return isVariant(texturePrefix);
    }

    /** @return the number of atlas pages one variant may allocate */
    public static int maxAtlasPages() {
        return HudFontRasterization.MAX_ATLAS_PAGES_PER_FONT;
    }

    /** Logs, once per atlas, that an HD font hit its page limit. */
    public static synchronized void reportAtlasLimit(Identifier texturePrefix) {
        reportOnce("atlas|" + texturePrefix, "[ARG] The HD HUD font atlas '" + texturePrefix + "' reached its "
                + HudFontRasterization.MAX_ATLAS_PAGES_PER_FONT + "-page limit; further glyphs use the missing glyph "
                + "until resources reload.");
    }

    /** Closes every variant and releases its atlases and providers. */
    public static synchronized void clearAll() {
        VARIANTS.clear(Variant::close);
        BY_ID.clear();
        REPORTED.clear();
        SETTLE.clear();
        WeaponHudFontFilters.clear();
    }

    private static String key(Identifier font, double scale, WeaponHudConfig.FontFiltering filtering) {
        return HudFontRasterization.variantKey(font.toString(), scale, filtering.key());
    }

    private static void reportOnce(String key, String message) {
        if (REPORTED.add(key)) {
            Constants.LOG.info(message);
        }
    }

    private static @Nullable Variant build(Identifier baseFont, double scale,
                                           WeaponHudConfig.FontFiltering filtering) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.getResourceManager() == null || minecraft.getTextureManager() == null) {
            return null;
        }
        Build build = new Build(scale, minecraft.getResourceManager());
        GlyphStitcher stitcher = null;
        FontSet fontSet = null;
        try {
            List<GlyphProvider.Conditional> providers = build.resolve(baseFont, new HashSet<>());
            if (providers == null || providers.isEmpty()) {
                build.close();
                return null;
            }
            Identifier id = nextId(baseFont, scale, filtering);
            stitcher = new GlyphStitcher(minecraft.getTextureManager(), id);
            fontSet = new FontSet(stitcher);
            List<GlyphProvider.Conditional> ordered = new ArrayList<>(providers.size() + 1);
            ordered.add(new GlyphProvider.Conditional(new AllMissingGlyphProvider(),
                    FontOption.Filter.ALWAYS_PASS));
            ordered.addAll(providers);
            Collections.reverse(ordered);
            fontSet.reload(ordered, fontOptions(minecraft.options));
            return new Variant(id, fontSet, build.ownedProviders(), build.effectiveOversample);
        } catch (Throwable error) {
            if (fontSet != null) {
                try {
                    fontSet.close();
                } catch (Throwable closeError) {
                    Constants.LOG.warn("[ARG] Could not release a failed HD font atlas: {}", closeError.getMessage());
                }
            } else if (stitcher != null) {
                try {
                    stitcher.close();
                } catch (Throwable closeError) {
                    Constants.LOG.warn("[ARG] Could not release a failed HD font stitcher: {}",
                            closeError.getMessage());
                }
            }
            build.close();
            throw error;
        }
    }

    private static Identifier nextId(Identifier font, double scale, WeaponHudConfig.FontFiltering filtering) {
        String token = Double.toHexString(scale);
        String hash = Integer.toUnsignedString(Objects.hash(font, filtering.key()), 36);
        String path = TEXTURE_PREFIX + hash + "/" + token + "_" + filtering.key();
        Identifier candidate = Identifier.fromNamespaceAndPath(HudFontRasterization.VARIANT_NAMESPACE, path);
        while (BY_ID.containsKey(candidate)) {
            candidate = Identifier.fromNamespaceAndPath(HudFontRasterization.VARIANT_NAMESPACE,
                    path + "_" + ++nextSuffix);
        }
        return candidate;
    }

    private static TrueTypeGlyphProviderDefinition scale(TrueTypeGlyphProviderDefinition definition, double scale,
                                                         Build build) {
        float effective = HudFontRasterization.effectiveOversample(definition.oversample(), definition.size(), scale);
        if (!HudFontRasterization.increasesOversample(definition.oversample(), effective)) {
            return definition;
        }
        build.effectiveOversample = Math.max(build.effectiveOversample, effective);
        return new TrueTypeGlyphProviderDefinition(definition.location(), definition.size(), effective,
                definition.shift(), definition.skip());
    }

    private static Set<FontOption> fontOptions(Options options) {
        Set<FontOption> result = EnumSet.noneOf(FontOption.class);
        if (options != null) {
            if (options.forceUnicodeFont().get()) {
                result.add(FontOption.UNIFORM);
            }
            if (options.japaneseGlyphVariants().get()) {
                result.add(FontOption.JAPANESE_VARIANTS);
            }
        }
        return result;
    }

    /**
     * One variant build: parses the font resource stack and loads every provider, scaling TrueType providers.
     *
     * <p>The provider/lookup order mirrors {@code FontManager}'s own loading so a variant is a faithful copy of the base font,
     * only rasterized more densely.</p>
     */
    private static final class Build {

        private final double scale;
        private final ResourceManager resources;
        private final Map<Identifier, List<GlyphProvider.Conditional>> memo = new HashMap<>();
        private final Set<GlyphProvider> owned = Collections.newSetFromMap(new IdentityHashMap<>());
        private float effectiveOversample = 1.0F;

        private Build(double scale, ResourceManager resources) {
            this.scale = scale;
            this.resources = resources;
        }

        private @Nullable List<GlyphProvider.Conditional> resolve(Identifier fontId,
                                                                  Set<Identifier> visiting) {
            if (!visiting.add(fontId)) {
                Constants.LOG.warn("[ARG] The HD font graph contains a reference cycle at '{}'; the base font is used.",
                        fontId);
                return null;
            }
            try {
                List<GlyphProvider.Conditional> known = memo.get(fontId);
                if (known != null) {
                    return known;
                }
                Identifier file = Identifier.fromNamespaceAndPath(fontId.getNamespace(),
                        "font/" + fontId.getPath() + ".json");
                List<Resource> stack = resources.getResourceStack(file);
                List<GlyphProvider.Conditional> resolved = new ArrayList<>();
                for (Resource resource : stack) {
                    List<GlyphProviderDefinition.Conditional> definitions = parse(resource);
                    for (int index = definitions.size() - 1; index >= 0; index--) {
                        GlyphProviderDefinition.Conditional conditional = definitions.get(index);
                        GlyphProviderDefinition definition = conditional.definition();
                        Either<GlyphProviderDefinition.Loader, GlyphProviderDefinition.Reference> unpack =
                                definition.unpack();
                        Optional<GlyphProviderDefinition.Loader> loader = unpack.left();
                        if (loader.isPresent()) {
                            GlyphProvider provider = load(definition, loader.get());
                            if (provider != null) {
                                owned.add(provider);
                                resolved.add(new GlyphProvider.Conditional(provider, conditional.filter()));
                            }
                            continue;
                        }
                        Optional<GlyphProviderDefinition.Reference> reference = unpack.right();
                        if (reference.isPresent()) {
                            List<GlyphProvider.Conditional> referenced = resolve(reference.get().id(), visiting);
                            if (referenced == null) {
                                Constants.LOG.warn("[ARG] The HD font '{}' could not resolve its reference to '{}'; "
                                        + "the reference is skipped.", fontId, reference.get().id());
                                continue;
                            }
                            for (GlyphProvider.Conditional child : referenced) {
                                resolved.add(new GlyphProvider.Conditional(child.provider(),
                                        conditional.filter().merge(child.filter())));
                            }
                        }
                    }
                }
                if (resolved.isEmpty()) {
                    return null;
                }
                List<GlyphProvider.Conditional> copy = List.copyOf(resolved);
                memo.put(fontId, copy);
                return copy;
            } catch (Exception | OutOfMemoryError error) {
                Constants.LOG.warn("[ARG] The HD font '{}' could not be loaded; the base font is used: {}",
                        fontId, error.getMessage());
                return null;
            } finally {
                visiting.remove(fontId);
            }
        }

        private @Nullable GlyphProvider load(GlyphProviderDefinition definition,
                                             GlyphProviderDefinition.Loader loader) {
            try {
                if (definition instanceof TrueTypeGlyphProviderDefinition ttf) {
                    TrueTypeGlyphProviderDefinition scaled = scale(ttf, scale, this);
                    return scaled.unpack().left().get().load(resources);
                }
                return loader.load(resources);
            } catch (Exception | OutOfMemoryError error) {
                Constants.LOG.warn("[ARG] One font provider could not be loaded for the HD HUD font; it is skipped: {}",
                        error.getMessage());
                return null;
            }
        }

        private List<GlyphProviderDefinition.Conditional> parse(Resource resource) {
            try (Reader reader = resource.openAsReader()) {
                JsonElement json = JsonParser.parseReader(reader);
                if (!json.isJsonObject()) {
                    return List.of();
                }
                JsonElement providers = json.getAsJsonObject().get("providers");
                if (providers == null || !providers.isJsonArray()) {
                    return List.of();
                }
                return GlyphProviderDefinition.Conditional.CODEC.listOf()
                        .parse(JsonOps.INSTANCE, providers)
                        .getOrThrow(message -> new IllegalArgumentException(message));
            } catch (Exception | OutOfMemoryError error) {
                Constants.LOG.warn("[ARG] A HUD font definition could not be read for the HD variant: {}",
                        error.getMessage());
                return List.of();
            }
        }

        private List<GlyphProvider> ownedProviders() {
            return List.copyOf(owned);
        }

        private void close() {
            for (GlyphProvider provider : owned) {
                try {
                    provider.close();
                } catch (Throwable error) {
                    Constants.LOG.warn("[ARG] Could not close an uncommitted HD glyph provider: {}",
                            error.getMessage());
                }
            }
            owned.clear();
            memo.clear();
        }
    }

    private static final class Variant implements AutoCloseable {

        private final Identifier id;
        private final FontSet fontSet;
        private final List<GlyphProvider> providers;
        private final float oversample;
        private boolean closed;

        private Variant(Identifier id, FontSet fontSet, List<GlyphProvider> providers, float oversample) {
            this.id = id;
            this.fontSet = fontSet;
            this.providers = providers;
            this.oversample = oversample;
        }

        private Identifier id() {
            return id;
        }

        private FontSet fontSet() {
            return fontSet;
        }

        private float oversample() {
            return oversample;
        }

        @Override
        public void close() {
            if (closed) {
                return;
            }
            closed = true;
            try {
                fontSet.close();
            } catch (Throwable error) {
                Constants.LOG.warn("[ARG] Could not close the HD HUD font '{}': {}", id, error.getMessage());
            }
            for (GlyphProvider provider : providers) {
                try {
                    provider.close();
                } catch (Throwable error) {
                    Constants.LOG.warn("[ARG] Could not close an HD glyph provider of '{}': {}", id,
                            error.getMessage());
                }
            }
        }
    }
}
