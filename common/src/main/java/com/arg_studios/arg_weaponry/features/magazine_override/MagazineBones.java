package com.arg_studios.arg_weaponry.features.magazine_override;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.features.model_part_visibility.HiddenBones;
import com.arg_studios.arg_weaponry.weapon.model.ModelBone;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * The render-time half of {@code magazine_override}: which of the gun's magazine bones are drawn right now.
 *
 * <p>{@code magazine_bones} lists every magazine the model contains. Exactly one of them is visible - the
 * {@code show_bone} of the override that matches the fitted magazine, or the default bone when none matches - and every
 * other declared bone is hidden. A hidden bone is skipped together with its whole subtree by the renderer's existing walk,
 * so this class only has to name them.</p>
 *
 * <h2>Compiled once per weapon and model, resolved once per fitted configuration</h2>
 * <p>{@link #of(String, WeaponModel, Supplier)} compiles the feature against the model it belongs to: it drops bones the
 * model does not contain, drops a declared bone that <em>contains</em> another declared bone (a group such as
 * {@code magazine_with_ammo}, whose subtree also holds the ammunition), and warns once about both. The per-draw answer is
 * then cached per visible bone, so a frame that redraws the same fitted magazine pays one map lookup and returns the
 * identical {@link HiddenBones} instance - no allocation, no rule evaluation, no string work per bone.</p>
 *
 * <h2>Precedence against {@code model_part_visibility}</h2>
 * <p>The two features are independent and are combined by {@link HiddenBones#combine}: <strong>hiding wins</strong>. A
 * magazine bone that a {@code model_part_visibility} rule hides stays hidden even when the magazine swap selects it, and
 * this feature never re-shows a bone another rule removed.</p>
 *
 * <h2>Fallbacks</h2>
 * <p>A {@code show_bone} the model does not contain falls back to the default bone, and a missing default bone falls back
 * to the first declared bone the model does contain. When no usable bone is left - fewer than two distinct magazines, or
 * no declared bone exists in the model - nothing is hidden at all, so a broken declaration can never make the gun
 * invisible.</p>
 */
public final class MagazineBones {

    /** How many resolved visible-bone configurations one compiled resolver remembers before it starts over. */
    private static final int MAX_RESOLVED = 16;

    /** Compiled resolvers, keyed by item and model, so a draw never re-reads a definition. */
    private static final Map<String, MagazineBones> CACHE = new HashMap<>();

    /** Findings already logged, keyed by item and model, so a warning cannot repeat per frame. */
    private static final Set<String> REPORTED = new LinkedHashSet<>();

    /** The resolver of a gun that declares no usable magazine: it hides nothing and costs one boolean. */
    public static final MagazineBones NONE = new MagazineBones(null, List.of(), null, Map.of(), Map.of());

    /** The parsed feature, or {@code null} for {@link #NONE}. */
    private final MagazineOverrideFeature feature;

    /** The declared bones that exist in the model and do not contain another declared bone, in declaration order. */
    private final List<String> variants;

    /** The bone shown when no override matches, or {@code null} when no usable bone exists. */
    private final String defaultBone;

    /** The visible bone of every override, in declaration order; a value may be {@code null}. */
    private final Map<MagazineOverrideEntry, String> visibleByOverride;

    /** The model's bones by name, used for the ancestor checks. */
    private final Map<String, ModelBone> bonesByName;

    /** The resolved answer per visible bone, so a redraw of the same magazine allocates nothing. */
    private final Map<String, HiddenBones> byVisibleBone = new ConcurrentHashMap<>();

    private MagazineBones(MagazineOverrideFeature feature, List<String> variants, String defaultBone,
                          Map<MagazineOverrideEntry, String> visibleByOverride, Map<String, ModelBone> bonesByName) {
        this.feature = feature;
        this.variants = variants == null ? List.of() : List.copyOf(variants);
        this.defaultBone = defaultBone;
        this.visibleByOverride = visibleByOverride == null ? Map.of() : visibleByOverride;
        this.bonesByName = bonesByName == null ? Map.of() : bonesByName;
    }

    /**
     * Returns the compiled magazine-bone resolver of one weapon and model, compiling it on first use.
     *
     * <p>The feature is a {@link Supplier} rather than a value so the definition is read only when this pair has not been
     * seen before: a draw call pays one map lookup, and a reload that re-reads the packs starts from an empty cache
     * ({@link #invalidate()}).</p>
     *
     * @param itemKey a stable key for the item the feature belongs to, for the cache and the diagnostics
     * @param model   the model being drawn, may be {@code null}
     * @param feature supplies the parsed feature, called at most once per item and model; may return {@code null}
     * @return the resolver, never {@code null}
     */
    public static synchronized MagazineBones of(String itemKey, WeaponModel model,
                                               Supplier<MagazineOverrideFeature> feature) {
        if (itemKey == null || model == null || feature == null) {
            return NONE;
        }
        String key = itemKey + "|" + model.id().asString();
        MagazineBones cached = CACHE.get(key);
        if (cached != null) {
            return cached;
        }
        MagazineOverrideFeature parsed;
        try {
            parsed = feature.get();
        } catch (RuntimeException exception) {
            // A broken definition must never take a frame down: the gun simply keeps its ordinary visibility.
            reportOnce(key, "The 'magazine_override' feature of '" + itemKey + "' could not be read ("
                    + exception.getMessage() + "); every magazine bone keeps its normal visibility");
            CACHE.put(key, NONE);
            return NONE;
        }
        MagazineBones compiled = compile(key, parsed, model);
        CACHE.put(key, compiled);
        return compiled;
    }

    /** @return whether this resolver can hide any bone at all. */
    public boolean isEmpty() {
        return feature == null || variants.isEmpty();
    }

    /**
     * Compiles one feature against one model.
     *
     * @param key     the cache key, for the one-shot diagnostics
     * @param feature the parsed feature, may be {@code null}
     * @param model   the model the bones belong to
     * @return the compiled resolver, never {@code null}
     */
    private static MagazineBones compile(String key, MagazineOverrideFeature feature, WeaponModel model) {
        if (feature == null || feature.isEmpty()) {
            return NONE;
        }
        Map<String, ModelBone> bonesByName = model.bonesByName();
        List<String> unknown = new ArrayList<>();
        List<String> declared = new ArrayList<>();
        for (String bone : feature.declaredBones()) {
            if (bonesByName.containsKey(bone)) {
                declared.add(bone);
            } else {
                unknown.add(bone);
            }
        }
        if (!unknown.isEmpty()) {
            reportOnce(key, "The 'magazine_override' feature of the gun drawn as '" + key + "' names " + unknown.size()
                    + " magazine bone(s) the model does not contain: " + unknown + "; they are ignored, so the model"
                    + " keeps drawing them as authored");
        }
        // A declared bone that contains another declared bone is a group (magazine_with_ammo also holds the ammunition),
        // not a magazine variant: hiding it would take the magazines below it - and the ammo beside them - with it.
        List<String> variants = new ArrayList<>(declared.size());
        List<String> containers = new ArrayList<>();
        for (String bone : declared) {
            if (containsDeclaredBone(bone, declared, bonesByName)) {
                containers.add(bone);
            } else {
                variants.add(bone);
            }
        }
        if (!containers.isEmpty()) {
            reportOnce(key, "The 'magazine_override' feature of the gun drawn as '" + key + "' lists " + containers
                    + " together with bones below them. A bone that contains another declared magazine bone is a group"
                    + " and is never hidden, so the ammunition beside the magazines stays visible");
        }
        if (variants.size() < 2) {
            reportOnce(key, "The 'magazine_override' feature of the gun drawn as '" + key + "' has fewer than two usable"
                    + " magazine bones in its model (" + variants + "), so there is nothing to swap and no magazine bone"
                    + " is hidden");
            return new MagazineBones(feature, List.of(), null, Map.of(), bonesByName);
        }
        String defaultBone = resolveDefault(key, feature, variants, bonesByName);
        Map<MagazineOverrideEntry, String> visibleByOverride = new IdentityHashMap<>();
        List<String> missingShowBones = new ArrayList<>();
        for (MagazineOverrideEntry override : feature.overrides()) {
            String showBone = override.showBone();
            if (showBone == null) {
                visibleByOverride.put(override, defaultBone);
            } else if (bonesByName.containsKey(showBone)) {
                visibleByOverride.put(override, showBone);
            } else {
                missingShowBones.add(showBone);
                visibleByOverride.put(override, defaultBone);
            }
        }
        if (!missingShowBones.isEmpty()) {
            reportOnce(key, "The 'magazine_override' feature of the gun drawn as '" + key + "' shows " + missingShowBones
                    + ", which the model does not contain; the default magazine bone '" + defaultBone
                    + "' is shown instead");
        }
        return new MagazineBones(feature, variants, defaultBone, visibleByOverride, bonesByName);
    }

    /**
     * The one question a renderer asks, once per draw.
     *
     * @param attachmentIds    the canonical ids of the fitted attachments, may be {@code null}
     * @param attachmentGroups the tag groups those attachments declare, may be {@code null}
     * @return the bones to skip, never {@code null}; {@link HiddenBones#NONE} for a gun without the feature
     */
    public HiddenBones resolve(Set<String> attachmentIds, Set<String> attachmentGroups) {
        String visible = visibleBone(attachmentIds, attachmentGroups);
        if (visible == null) {
            return HiddenBones.NONE;
        }
        HiddenBones cached = byVisibleBone.get(visible);
        if (cached != null) {
            return cached;
        }
        HiddenBones hidden = hiddenExcept(visible);
        if (byVisibleBone.size() >= MAX_RESOLVED) {
            byVisibleBone.clear();
        }
        byVisibleBone.put(visible, hidden);
        return hidden;
    }

    /**
     * @param attachmentIds    the canonical ids of the fitted attachments, may be {@code null}
     * @param attachmentGroups the tag groups those attachments declare, may be {@code null}
     * @return the one magazine bone that is drawn, or {@code null} when no usable bone exists
     */
    public String visibleBone(Set<String> attachmentIds, Set<String> attachmentGroups) {
        if (feature == null || variants.isEmpty()) {
            return null;
        }
        MagazineOverrideEntry override = feature.match(attachmentIds, attachmentGroups);
        if (override == null || !visibleByOverride.containsKey(override)) {
            return defaultBone;
        }
        return visibleByOverride.get(override);
    }

    /**
     * @param visible the bone that is drawn
     * @return every other variant, expanded to the bones the renderer must skip
     */
    private HiddenBones hiddenExcept(String visible) {
        Set<String> hidden = new LinkedHashSet<>();
        for (String bone : variants) {
            if (bone.equals(visible) || isAncestor(bone, visible) || isAncestor(visible, bone)) {
                // Never hide a bone that contains - or sits inside - the magazine being shown.
                continue;
            }
            hidden.add(bone);
        }
        return hidden.isEmpty() ? HiddenBones.NONE : new HiddenBones(hidden);
    }

    /**
     * @param candidate a bone name
     * @param bone      a bone name
     * @return whether {@code candidate} is an ancestor of {@code bone} in the model's hierarchy
     */
    private boolean isAncestor(String candidate, String bone) {
        ModelBone current = bonesByName.get(bone);
        String parent = current == null ? null : current.parent();
        while (parent != null) {
            if (parent.equals(candidate)) {
                return true;
            }
            ModelBone parentBone = bonesByName.get(parent);
            parent = parentBone == null ? null : parentBone.parent();
        }
        return false;
    }

    /**
     * @param candidate a declared bone
     * @param declared  every declared bone
     * @param bonesByName the model's bones
     * @return whether another declared bone sits below {@code candidate}
     */
    private static boolean containsDeclaredBone(String candidate, List<String> declared,
                                                Map<String, ModelBone> bonesByName) {
        for (String other : declared) {
            if (other.equals(candidate)) {
                continue;
            }
            ModelBone bone = bonesByName.get(other);
            String parent = bone == null ? null : bone.parent();
            while (parent != null) {
                if (parent.equals(candidate)) {
                    return true;
                }
                ModelBone parentBone = bonesByName.get(parent);
                parent = parentBone == null ? null : parentBone.parent();
            }
        }
        return false;
    }

    /**
     * @param key       the cache key, for the one-shot diagnostics
     * @param feature   the parsed feature
     * @param variants  the usable magazine variants
     * @param bonesByName the model's bones
     * @return the bone shown when no override matches, never {@code null} once two variants exist
     */
    private static String resolveDefault(String key, MagazineOverrideFeature feature, List<String> variants,
                                         Map<String, ModelBone> bonesByName) {
        String declaredDefault = feature.defaultBone();
        if (declaredDefault != null && variants.contains(declaredDefault)) {
            return declaredDefault;
        }
        if (declaredDefault != null && bonesByName.containsKey(declaredDefault)) {
            reportOnce(key, "The 'magazine_override' feature of the gun drawn as '" + key + "' uses '"
                    + declaredDefault + "' as its default, which is a group containing other magazine bones; the first"
                    + " declared magazine '" + variants.get(0) + "' is shown instead");
        } else if (declaredDefault != null) {
            reportOnce(key, "The 'magazine_override' feature of the gun drawn as '" + key + "' falls back to '"
                    + declaredDefault + "', which the model does not contain; the first declared magazine '"
                    + variants.get(0) + "' is shown instead");
        }
        return variants.get(0);
    }

    /**
     * Forgets every compiled resolver and every warning, so edited JSON applies after a resource reload. Called from the
     * client's single render-cache invalidation entry point.
     */
    public static synchronized void invalidate() {
        CACHE.clear();
        REPORTED.clear();
    }

    /** @return the number of compiled resolvers, for diagnostics and tests. */
    public static synchronized int cachedCount() {
        return CACHE.size();
    }

    /** @return the number of visible-bone answers this resolver remembers, for tests. */
    int resolvedCount() {
        return byVisibleBone.size();
    }

    private static void reportOnce(String key, String message) {
        if (REPORTED.add(key + "|" + message)) {
            Constants.LOG.warn("[ARG] {}", message);
        }
    }
}
