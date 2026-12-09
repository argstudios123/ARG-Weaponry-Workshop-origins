package com.arg_studios.arg_weaponry.features.model_part_visibility;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.weapon.model.ModelBone;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The render-time half of {@code model_part_visibility}: answers whether one bone of one model is drawn right now.
 *
 * <h2>Compiled once, not evaluated per bone per frame</h2>
 * <p>A feature is authored as an ordered list of rules, but the renderer needs a single bit per bone. This class therefore
 * <em>compiles</em> a feature against the model it belongs to and stores, for each render state, the set of bone names
 * whose geometry must be skipped. Compilation is where the rules are matched against real bones, where the descendant
 * closure is expanded (hiding a bone hides its cubes and every child bone) and where an unknown {@code part_name} is
 * reported. After that, one set lookup per bone is the whole cost - no JSON, no rule evaluation and no hierarchy walk
 * happens while drawing.</p>
 *
 * <p>Compiled resolvers are remembered per item and model by {@link #of(String, WeaponModel, Supplier)}, so a reload that
 * re-reads the content packs drops them together with every other render cache
 * ({@link #invalidate()}).</p>
 *
 * <h2>What "hidden" means</h2>
 * <p>Hidden is a property of this feature only: a bone that is normally drawn stays drawn unless a matching rule says
 * {@code "visible": false}. A rule that says {@code true} therefore only matters when it overrides an earlier matching
 * rule for the same bone - and when it does, the last matching rule wins, exactly as documented.</p>
 */
public final class ModelPartVisibilityResolver {

    /** Resolvers already compiled, keyed by item and model, so a draw never re-reads a definition. */
    private static final Map<String, ModelPartVisibilityResolver> CACHE = new HashMap<>();

    /** Findings already logged, keyed by the same item-and-model key, so a warning cannot repeat per frame. */
    private static final Set<String> REPORTED = new HashSet<>();

    /** The resolver of an item that declares no usable rule: it hides nothing and costs two empty set lookups. */
    private static final ModelPartVisibilityResolver NONE =
            new ModelPartVisibilityResolver(Set.of(), Set.of());

    private final Set<String> hiddenStandalone;
    private final Set<String> hiddenOnWeapon;

    private ModelPartVisibilityResolver(Set<String> hiddenStandalone, Set<String> hiddenOnWeapon) {
        this.hiddenStandalone = hiddenStandalone;
        this.hiddenOnWeapon = hiddenOnWeapon;
    }

    /**
     * @return the resolver that hides nothing; the answer for every item that does not declare the feature
     */
    public static ModelPartVisibilityResolver none() {
        return NONE;
    }

    /** @return whether this resolver can hide any bone at all. */
    public boolean isEmpty() {
        return hiddenStandalone.isEmpty() && hiddenOnWeapon.isEmpty();
    }

    /**
     * The one question a renderer asks, once per bone.
     *
     * @param boneName the bone the walk stands on, may be {@code null}
     * @param state    the state that bone is about to be drawn in; a {@code null} state reads as standalone
     * @return whether that bone's geometry - its cubes, its meshes, its overlay and its children - must be drawn
     */
    public boolean isBoneVisible(String boneName, RenderState state) {
        if (boneName == null) {
            return true;
        }
        return RenderState.attached(state) ? !hiddenOnWeapon.contains(boneName)
                : !hiddenStandalone.contains(boneName);
    }

    /**
     * Returns the compiled resolver of one item and model, compiling it on first use.
     *
     * <p>The feature source is a {@link Supplier} rather than a value so the definition is read only when this pair has
     * not been seen before: a draw call pays one map lookup, and a reload that re-reads the packs starts from an empty
     * cache.</p>
     *
     * @param itemKey  a stable key for the item the rules belong to, for the cache and the diagnostics
     * @param model    the model being drawn, may be {@code null}
     * @param feature  supplies the parsed feature, called at most once per item and model; may return {@code null}
     * @return the resolver, never {@code null}
     */
    public static ModelPartVisibilityResolver of(String itemKey, WeaponModel model,
                                                 Supplier<ModelPartVisibilityFeature> feature) {
        return of(itemKey, model, feature, null);
    }

    /**
     * Returns the resolver of one attachment drawn <strong>on its own</strong>: its declared rules in the standalone
     * state, plus the bones its overlays use only as reference plates.
     *
     * <p>A {@code scope_view} or {@code reticle} overlay positions and sizes its quad from a cube of the model, and the
     * aperture group describes the bore the depth punch opens. On the gun that geometry is never submitted: the attached
     * walk hides it through {@code OverlayReferenceBones}, because a plate drawn across the lens would be an opaque box
     * where the world is meant to show through. Standalone rendering draws no overlay and punches no bore at all, so those
     * plates have nothing to position and nothing to describe - they are hidden here for exactly the same reason, which is
     * what stops a scope lying on the ground from showing a black disc across its front.</p>
     *
     * <p>The rules still win where they speak: a creator who explicitly writes {@code "visible": true} for such a bone in
     * the standalone state gets it drawn, because the feature's own decision is applied after the plates.</p>
     *
     * @param itemKey       a stable key for the item, for the cache and the diagnostics
     * @param model         the model being drawn, may be {@code null}
     * @param feature       supplies the parsed feature, called at most once per item and model; may return {@code null}
     * @param referenceBones supplies the bones the item's overlays use as reference plates; may be {@code null}
     * @return the resolver of a standalone draw, never {@code null}
     */
    public static ModelPartVisibilityResolver ofStandaloneAttachment(
            String itemKey, WeaponModel model, Supplier<ModelPartVisibilityFeature> feature,
            Supplier<Set<String>> referenceBones) {
        return of(itemKey, model, feature, referenceBones);
    }

    private static synchronized ModelPartVisibilityResolver of(String itemKey, WeaponModel model,
                                                                Supplier<ModelPartVisibilityFeature> feature,
                                                                Supplier<Set<String>> referenceBones) {
        if (itemKey == null || model == null || feature == null) {
            return NONE;
        }
        String key = itemKey + "|" + model.id().asString() + (referenceBones == null ? "" : "|standalone");
        ModelPartVisibilityResolver cached = CACHE.get(key);
        if (cached != null) {
            return cached;
        }
        ModelPartVisibilityFeature parsed;
        Set<String> plates = Set.of();
        try {
            parsed = feature.get();
            if (referenceBones != null) {
                Set<String> declaredPlates = referenceBones.get();
                plates = declaredPlates == null ? Set.of() : declaredPlates;
            }
        } catch (RuntimeException exception) {
            // A broken definition must never take a frame down: the item simply renders as it always did.
            reportOnce(key, "The 'model_part_visibility' feature of '" + itemKey + "' could not be read ("
                    + exception.getMessage() + "); every bone keeps its normal visibility");
            CACHE.put(key, NONE);
            return NONE;
        }
        Set<String> unknownParts = new LinkedHashSet<>();
        ModelPartVisibilityResolver resolver = compile(parsed, model, plates, unknownParts::add);
        if (!unknownParts.isEmpty()) {
            reportOnce(key, "The 'model_part_visibility' feature of '" + itemKey + "' names "
                    + unknownParts.size() + " part(s) that the model '" + model.id() + "' does not contain: "
                    + unknownParts + "; those rules are ignored");
        }
        CACHE.put(key, resolver);
        return resolver;
    }

    /**
     * Compiles one feature against one model.
     *
     * <p>Every rule is matched against a real bone; a rule naming a bone the model does not contain is collected into
     * {@code unknownParts} and skipped. The remaining rules are evaluated once per render state, and the resulting
     * hidden bones are expanded to their whole descendant closure.</p>
     *
     * @param feature      the parsed feature, may be {@code null}
     * @param model        the model the rules apply to, may be {@code null}
     * @param unknownParts receives every {@code part_name} the model does not contain, may be {@code null}
     * @return the resolver, never {@code null}
     */
    public static ModelPartVisibilityResolver compile(ModelPartVisibilityFeature feature, WeaponModel model,
                                                      Consumer<String> unknownParts) {
        return compile(feature, model, Set.of(), unknownParts);
    }

    /**
     * Compiles one feature against one model, with bones that are hidden while the item is standalone for reasons of the
     * definition rather than of the feature - the reference plates an overlay uses.
     *
     * @param feature          the parsed feature, may be {@code null}
     * @param model            the model the rules apply to, may be {@code null}
     * @param referencePlates  bones hidden in the standalone state unless a rule says otherwise, may be {@code null}
     * @param unknownParts     receives every {@code part_name} the model does not contain, may be {@code null}
     * @return the resolver, never {@code null}
     */
    public static ModelPartVisibilityResolver compile(ModelPartVisibilityFeature feature, WeaponModel model,
                                                      Set<String> referencePlates,
                                                      Consumer<String> unknownParts) {
        if (model == null) {
            return NONE;
        }
        Set<String> plates = referencePlates == null ? Set.of() : referencePlates;
        Map<String, ModelBone> bonesByName = model.bonesByName();
        if (feature == null || feature.isEmpty()) {
            Set<String> standalone = hidden(null, model, bonesByName, RenderState.STANDALONE, new LinkedHashSet<>(),
                    plates);
            return standalone.isEmpty() ? NONE : new ModelPartVisibilityResolver(standalone, Set.of());
        }
        Set<String> unknown = new LinkedHashSet<>();
        Set<String> standalone = hidden(feature, model, bonesByName, RenderState.STANDALONE, unknown, plates);
        Set<String> onWeapon = hidden(feature, model, bonesByName, RenderState.ON_WEAPON, unknown, Set.of());
        if (unknownParts != null) {
            unknown.forEach(unknownParts);
        }
        if (standalone.isEmpty() && onWeapon.isEmpty()) {
            return NONE;
        }
        return new ModelPartVisibilityResolver(standalone, onWeapon);
    }

    /**
     * Evaluates every rule for one render state and expands the result to the bones' whole subtrees.
     *
     * @param feature     the parsed feature, may be {@code null}
     * @param model       the model the rules apply to
     * @param bonesByName the model's bones, keyed by name
     * @param state       the state being resolved
     * @param unknown     receives every {@code part_name} the model does not contain
     * @param plates      bones hidden in that state unless a rule overrides them
     * @return the bones whose geometry must be skipped in that state
     */
    private static Set<String> hidden(ModelPartVisibilityFeature feature, WeaponModel model,
                                      Map<String, ModelBone> bonesByName, RenderState state, Set<String> unknown,
                                      Set<String> plates) {
        Map<String, Boolean> declared = new HashMap<>();
        // The reference plates are the starting point, so a rule that names the same bone still has the last word.
        for (String plate : plates) {
            if (bonesByName.containsKey(plate)) {
                declared.put(plate, false);
            }
        }
        if (feature != null) {
            for (ModelPartVisibilityFeature.ModelPartRule rule : feature.rules()) {
                ModelBone bone = bonesByName.get(rule.partName());
                if (bone == null) {
                    unknown.add(rule.partName());
                    continue;
                }
                if (!rule.matches(state)) {
                    continue;
                }
                // Later rules win: the last matching rule for one bone is what the creator meant.
                declared.put(bone.name(), rule.visible());
            }
        }
        if (declared.isEmpty()) {
            return Set.of();
        }
        // 'bonesInOrder' lists parents before children, so one pass is enough: a hidden parent hides its whole subtree.
        Set<String> hidden = new HashSet<>();
        for (ModelBone bone : model.bonesInOrder()) {
            boolean hiddenHere = Boolean.FALSE.equals(declared.get(bone.name()));
            boolean hiddenByParent = bone.parent() != null && hidden.contains(bone.parent());
            if (hiddenHere || hiddenByParent) {
                hidden.add(bone.name());
            }
        }
        return hidden.isEmpty() ? Set.of() : Set.copyOf(hidden);
    }

    /**
     * Forgets every compiled resolver, so edited JSON applies after a resource reload. Called from the client's single
     * render-cache invalidation entry point, together with the models these resolvers were compiled against.
     */
    public static synchronized void invalidate() {
        CACHE.clear();
        REPORTED.clear();
    }

    /** @return the number of compiled resolvers, for diagnostics and tests. */
    public static synchronized int cachedCount() {
        return CACHE.size();
    }

    private static void reportOnce(String key, String message) {
        if (REPORTED.add(key)) {
            Constants.LOG.warn("[ARG] {}", message);
        }
    }
}
