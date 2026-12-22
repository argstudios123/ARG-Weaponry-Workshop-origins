package com.arg_studios.arg_weaponry.features.model_part_visibility;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRepository;
import com.arg_studios.arg_weaponry.features.conditions.WhenConditions;
import com.arg_studios.arg_weaponry.weapon.model.ModelBone;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * The render-time half of {@code model_part_visibility}: answers which bones of one model are drawn right now.
 *
 * <h2>Compiled once, resolved once per draw</h2>
 * <p>A feature is authored as an ordered list of rules, but the renderer needs a single answer per bone. This class
 * therefore <em>compiles</em> a feature against the model it belongs to - matching every {@code part_name} against a real
 * bone and reporting the ones the model does not contain - and then <em>resolves</em> the compiled rules for the state one
 * draw is in. Compilation is per item and model; resolution is per draw, and the renderer asks it once and reuses the
 * returned {@link HiddenBones} for every bone of the walk.</p>
 *
 * <h2>Two rates, two costs</h2>
 * <p>The attachment conditions ({@code is_attached_to_the_weapon}, the tag groups, the attachment ids) are a function of
 * the fitted configuration, so their answer is cached per attachment set: swapping an optic once compiles one more tiny
 * layer, and the bone loop of that configuration pays one array read. The {@code ammo_count} conditions change with every
 * shot, so they are compiled comparisons evaluated per draw - one integer comparison each, never a string split or a JSON
 * read.</p>
 *
 * <p>Compiled resolvers are remembered per item and model by {@link #of(String, WeaponModel, Supplier)}, so a reload that
 * re-reads the content packs drops them together with every other render cache ({@link #invalidate()}).</p>
 *
 * <h2>Random rules</h2>
 * <p>A rule whose condition declares the {@code random} keyword is a candidate rather than a declaration. A rule
 * without the keyword that speaks for a bone keeps its priority (the last such rule wins, exactly as before); only when
 * none does is one of the eligible random rules of that bone picked, uniformly at random. The pick is held in
 * {@link #resolve(RenderState)}'s roll: it is made once for a state - the fitted configuration plus the live values the
 * random rules actually read - and kept until that state changes, so drawing the same frame again never re-rolls and the
 * visibility cannot flicker. A changed attachment set, a changed ammunition count the condition reads, a starting or
 * ending action, or a different weapon all produce a new state (or a new resolver) and therefore a fresh roll.</p>
 *
 * <h2>What "hidden" means</h2>
 * <p>Hidden is a property of this feature only: a bone that is normally drawn stays drawn unless a rule declares it
 * hidden. A rule speaks only while its {@code when} condition holds: it then declares the authored {@code visible}
 * value - {@code visible: true} shows the bone, {@code visible: false} hides it - and the last rule that speaks for
 * one bone wins. A rule whose condition is {@code FALSE} or {@code UNKNOWN} for the draw does not speak at all, so the
 * bone keeps its ordinary visibility and a false condition never flips or hides geometry. Hiding a bone hides its
 * cubes and every descendant, because {@link HiddenBones} is expanded along the hierarchy.</p>
 */
public final class ModelPartVisibilityResolver {

    /** How many attachment sets one resolver remembers before it starts over, so a pathological swap loop cannot grow. */
    private static final int MAX_CACHED_ATTACHMENT_SETS = 32;

    /** Resolvers already compiled, keyed by item and model, so a draw never re-reads a definition. */
    private static final Map<String, ModelPartVisibilityResolver> CACHE = new HashMap<>();

    /** Findings already logged, keyed by the same item-and-model key, so a warning cannot repeat per frame. */
    private static final Set<String> REPORTED = new HashSet<>();

    /** References already explained, keyed by item, so the one informational line is not repeated per frame. */
    private static final Set<String> EXPLAINED = new HashSet<>();

    /** The resolver of an item that declares no usable rule: it hides nothing and costs one empty answer. */
    private static final ModelPartVisibilityResolver NONE =
            new ModelPartVisibilityResolver(List.of(), Set.of(), List.of());

    /** Every usable rule, in declaration order, already matched against a real bone. */
    private final List<CompiledRule> rules;

    /** The bones that are reference plates, hidden while the item is drawn on its own unless a rule says otherwise. */
    private final Set<String> referencePlates;

    /** The bones of the model, parents before children, used to expand a hidden bone to its whole subtree. */
    private final List<ModelBone> bonesInOrder;

    /** Whether any rule reads a value that changes between frames, i.e. whether a resolved set depends on the frame. */
    private final boolean hasDynamicRules;

    /** Whether any rule declares {@code random}, i.e. whether its bone needs a roll that is held per state. */
    private final boolean hasRandomRules;

    /** The live values the random rules read; only these re-roll them, never an unrelated frame change. */
    private final Set<PartCondition.LiveInput> randomInputs;

    /** The attachment-dependent half of the rules, cached per attachment set. */
    private final Map<AttachmentKey, AttachmentLayer> layers = new ConcurrentHashMap<>();

    /** The roll of the current state: which eligible random rule each bone picked. */
    private volatile RandomRoll roll;

    private ModelPartVisibilityResolver(List<CompiledRule> rules, Set<String> referencePlates,
                                        List<ModelBone> bonesInOrder) {
        this.rules = rules;
        this.referencePlates = referencePlates;
        this.bonesInOrder = bonesInOrder;
        boolean dynamic = false;
        boolean random = false;
        Set<PartCondition.LiveInput> inputs = null;
        for (CompiledRule rule : rules) {
            dynamic |= rule.rule().isDynamic();
            if (!rule.rule().usesRandom()) {
                continue;
            }
            random = true;
            for (PartCondition.LiveInput input : rule.rule().liveInputs()) {
                if (inputs == null) {
                    inputs = new LinkedHashSet<>();
                }
                inputs.add(input);
            }
        }
        this.hasDynamicRules = dynamic;
        this.hasRandomRules = random;
        this.randomInputs = inputs == null ? Set.of() : Set.copyOf(inputs);
    }

    /**
     * @return the resolver that hides nothing; the answer for every item that does not declare the feature
     */
    public static ModelPartVisibilityResolver none() {
        return NONE;
    }

    /** @return whether this resolver can hide any bone at all. */
    public boolean isEmpty() {
        return rules.isEmpty() && referencePlates.isEmpty();
    }

    /**
     * The one question a renderer asks, once per draw and then once per bone through {@link HiddenBones#contains}.
     *
     * @param state the state the item is drawn in; a {@code null} state reads as standalone
     * @return the bones whose geometry - their cubes, meshes, overlays and children - must be skipped, never {@code null}
     */
    public HiddenBones resolve(RenderState state) {
        if (rules.isEmpty() && referencePlates.isEmpty()) {
            return HiddenBones.NONE;
        }
        RenderState effective = state == null ? RenderState.STANDALONE : state;
        AttachmentKey attachment = attachmentKey(effective);
        AttachmentLayer layer = layer(attachment, effective);
        if (!hasDynamicRules && !hasRandomRules) {
            // Nothing about this feature depends on the frame or on a roll: the attachment layer is the whole answer.
            return layer.hidden();
        }
        // A live value (ammunition count, fire mode, held/reload/aiming state) changes between frames, so the final
        // decision is taken here: cached attachment answers for the static rules plus the compiled condition of each
        // dynamic rule, evaluated in declaration order. Later rules win: the last rule that speaks for one bone is
        // what the creator meant.
        //
        // A rule that declares 'random' is a candidate rather than a declaration: a rule without the keyword that
        // speaks for the same bone keeps its priority, and only when none does is one of the eligible random rules of
        // that bone picked. The pick is held for as long as the state it was made for is unchanged, so a frame never
        // re-rolls and the visibility never flickers.
        Map<String, Boolean> declared = seed(effective);
        Map<String, Boolean> deterministic = null;
        Map<String, List<Boolean>> randomPools = null;
        for (int index = 0; index < rules.size(); index++) {
            CompiledRule rule = rules.get(index);
            Boolean visible = layer.staticVisible()[index];
            if (visible == null && rule.rule().isDynamic()) {
                visible = rule.rule().declaredVisible(effective);
            }
            if (visible == null) {
                continue;
            }
            if (rule.rule().usesRandom()) {
                if (randomPools == null) {
                    randomPools = new LinkedHashMap<>(2);
                }
                randomPools.computeIfAbsent(rule.boneName(), name -> new ArrayList<>(2)).add(visible);
            } else {
                if (deterministic == null) {
                    deterministic = new LinkedHashMap<>(2);
                }
                deterministic.put(rule.boneName(), visible);
            }
        }
        if (deterministic != null) {
            declared.putAll(deterministic);
        }
        if (hasRandomRules) {
            // The roll follows the state even when no random rule is eligible in this draw, so leaving a state and
            // coming back to it is a new state and rolls again.
            Map<String, Integer> picks = picksFor(randomStateOf(attachment, effective),
                    randomPools == null ? Map.of() : randomPools);
            if (randomPools != null) {
                for (Map.Entry<String, List<Boolean>> entry : randomPools.entrySet()) {
                    String bone = entry.getKey();
                    if (deterministic != null && deterministic.containsKey(bone)) {
                        continue;
                    }
                    List<Boolean> pool = entry.getValue();
                    int pick = Math.floorMod(picks.getOrDefault(bone, 0), pool.size());
                    declared.put(bone, pool.get(pick));
                }
            }
        }
        return hiddenSet(declared);
    }

    /**
     * Convenience for callers that ask about one bone: the same caches back every call.
     *
     * @param boneName the bone the walk stands on, may be {@code null}
     * @param state    the state the bone is about to be drawn in; a {@code null} state reads as standalone
     * @return whether that bone's geometry must be drawn
     */
    public boolean isBoneVisible(String boneName, RenderState state) {
        return boneName == null || !resolve(state).contains(boneName);
    }

    /**
     * The attachment-dependent half of every rule for one fitted configuration.
     *
     * <p>Built on first use of a configuration and remembered, because swapping an optic is rare next to drawing one. The
     * result is one boolean per rule plus, when no rule asks about ammunition, the final hidden set - so a draw of a known
     * configuration pays one map lookup and one array read per rule, and never touches a set or a string.</p>
     *
     * @param state the state being resolved
     * @return that configuration's layer, never {@code null}
     */
    private AttachmentLayer layer(AttachmentKey key, RenderState state) {
        AttachmentLayer cached = layers.get(key);
        if (cached != null) {
            return cached;
        }
        Boolean[] staticVisible = new Boolean[rules.size()];
        Map<String, Boolean> declared = seed(state);
        for (int index = 0; index < rules.size(); index++) {
            CompiledRule rule = rules.get(index);
            if (rule.rule().isDynamic()) {
                continue;
            }
            Boolean visible = rule.rule().declaredVisible(state);
            staticVisible[index] = visible;
            if (visible != null) {
                declared.put(rule.boneName(), visible);
            }
        }
        AttachmentLayer layer = new AttachmentLayer(staticVisible,
                hasDynamicRules || hasRandomRules ? HiddenBones.NONE : hiddenSet(declared));
        if (layers.size() >= MAX_CACHED_ATTACHMENT_SETS) {
            layers.clear();
        }
        layers.put(key, layer);
        return layer;
    }

    /**
     * The random choice of one state: the index each bone picked inside its pool of eligible random rules.
     *
     * @param state the attachment configuration and the live values the random rules read
     * @param picks one index per bone, in the bone's pool order
     */
    private record RandomRoll(RandomState state, Map<String, Integer> picks) {
    }

    /**
     * The state a random roll is keyed to: the fitted configuration plus only those live values the random rules
     * actually read, so an unrelated change (a value no condition asks about) never re-rolls the visibility.
     *
     * @param attachment  the fitted configuration
     * @param ammoCount   the live ammunition count, or a constant when no random rule reads it
     * @param fireMode    the live fire mode, or {@code null} when no random rule reads it
     * @param inHands     the live held state, or {@code null} when no random rule reads it
     * @param reloading   the live reload state, or {@code null} when no random rule reads it
     * @param emptyReload the live empty-reload state, or {@code null} when no random rule reads it
     * @param aiming      the live aiming state, or {@code null} when no random rule reads it
     */
    private record RandomState(AttachmentKey attachment, int ammoCount, String fireMode, Boolean inHands,
                               Boolean reloading, Boolean emptyReload, Boolean aiming) {
    }

    /**
     * @param attachment the fitted configuration of this draw
     * @param state      the draw's state
     * @return the key the roll for this state is held against
     */
    private RandomState randomStateOf(AttachmentKey attachment, RenderState state) {
        return new RandomState(attachment,
                randomInputs.contains(PartCondition.LiveInput.AMMO_COUNT) ? state.ammoCount() : 0,
                randomInputs.contains(PartCondition.LiveInput.FIRE_MODE) ? state.fireModeOrNull() : null,
                randomInputs.contains(PartCondition.LiveInput.IN_HANDS) ? state.inHands() : null,
                randomInputs.contains(PartCondition.LiveInput.RELOADING) ? state.reloading() : null,
                randomInputs.contains(PartCondition.LiveInput.EMPTY_RELOAD) ? state.emptyReload() : null,
                randomInputs.contains(PartCondition.LiveInput.AIMING) ? state.aiming() : null);
    }

    /**
     * The roll of one state, made on first use and kept until the state changes.
     *
     * <p>This is what keeps the visibility from flickering: every draw of the same state - the same fitted
     * attachments and the same live values the random rules read - answers with the same pick, so the bone does not
     * blink frame to frame. As soon as any of those changes (an attachment is fitted or removed, the ammunition count
     * the condition reads changes, an action starts or ends) the state is a new one and the pool is rolled again;
     * swapping to another weapon compiles a different resolver, which starts with no roll at all.</p>
     *
     * @param state the state key of this draw
     * @param pools the eligible random rules of each bone, in declaration order
     * @return the picked index per bone; never {@code null}
     */
    private Map<String, Integer> picksFor(RandomState state, Map<String, List<Boolean>> pools) {
        RandomRoll current = roll;
        if (current != null && current.state().equals(state)) {
            return current.picks();
        }
        synchronized (this) {
            current = roll;
            if (current == null || !current.state().equals(state)) {
                Map<String, Integer> picks = new LinkedHashMap<>(pools.size());
                for (Map.Entry<String, List<Boolean>> entry : pools.entrySet()) {
                    picks.put(entry.getKey(), WhenConditions.randomIndex(entry.getValue().size()));
                }
                current = new RandomRoll(state, Map.copyOf(picks));
                roll = current;
            }
            return current.picks();
        }
    }

    /**
     * @param state the state being resolved
     * @return the fitted configuration the attachment conditions of this draw answer for
     */
    private static AttachmentKey attachmentKey(RenderState state) {
        return new AttachmentKey(state.isAttachedToWeapon(), state.attachmentIds(),
                state.attachmentGroups(), state.attachmentCategories(), state.attachmentSlots(),
                state.attachmentPaths());
    }

    /**
     * @param state the state being resolved
     * @return the bones hidden before any rule speaks: the reference plates, but only while the item is standalone
     */
    private Map<String, Boolean> seed(RenderState state) {
        Map<String, Boolean> declared = new LinkedHashMap<>();
        if (!state.isAttachedToWeapon()) {
            for (String plate : referencePlates) {
                declared.put(plate, false);
            }
        }
        return declared;
    }

    /**
     * Expands one declared visibility per bone to the set whose geometry must be skipped.
     *
     * @param declared the visibility each named bone takes, by bone name
     * @return the hidden bones, with every descendant of a hidden bone included
     */
    private HiddenBones hiddenSet(Map<String, Boolean> declared) {
        if (declared.isEmpty()) {
            return HiddenBones.NONE;
        }
        // 'bonesInOrder' lists parents before children, so one pass is enough: a hidden parent hides its whole subtree.
        Set<String> hidden = new LinkedHashSet<>();
        for (ModelBone bone : bonesInOrder) {
            boolean hiddenHere = Boolean.FALSE.equals(declared.get(bone.name()));
            boolean hiddenByParent = bone.parent() != null && hidden.contains(bone.parent());
            if (hiddenHere || hiddenByParent) {
                hidden.add(bone.name());
            }
        }
        return hidden.isEmpty() ? HiddenBones.NONE : new HiddenBones(hidden);
    }

    /** One rule, already matched against a real bone: the bone it targets and what it decides. */
    private record CompiledRule(String boneName, ModelPartVisibilityFeature.ModelPartRule rule) {
    }

    /**
     * The fitted configuration the attachment conditions were answered for.
     *
     * @param attachedToWeapon      whether the draw is of something fitted to a gun
     * @param attachmentIds         the ids of the fitted attachments
     * @param attachmentGroups      the tag groups those attachments declare
     * @param attachmentCategories  the categories those attachments declare
     * @param attachmentSlots       every slot segment of their slot paths
     * @param attachmentPaths       their full slot paths
     */
    private record AttachmentKey(boolean attachedToWeapon, Set<String> attachmentIds, Set<String> attachmentGroups,
                                 Set<String> attachmentCategories, Set<String> attachmentSlots,
                                 Set<String> attachmentPaths) {
    }

    /**
     * The cached answer for one fitted configuration.
     *
     * @param staticVisible one entry per rule, in declaration order: the visibility the rule declares from the fitted
     *                      configuration alone, or {@code null} when it does not speak or reads a live value
     * @param hidden        the whole answer when no rule reads a live value, otherwise {@link HiddenBones#NONE} because
     *                      the live rules still have to be evaluated per draw
     */
    private record AttachmentLayer(Boolean[] staticVisible, HiddenBones hidden) {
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
        explainReferences(itemKey, parsed);
        CACHE.put(key, resolver);
        return resolver;
    }

    /**
     * Explains once per item that a condition names an attachment id or a tag group no loaded attachment declares.
     *
     * <p>Such a condition is allowed - it simply never matches, which is what lets a pack reference an optic another pack
     * provides - but a misspelt id would otherwise be silent forever. This runs when the item's rules are compiled, never
     * per frame, and says nothing at all while the attachment registry is empty, because then nothing is known yet and
     * every reference would look unknown.</p>
     *
     * @param itemKey a stable key for the item, for the one-shot guard and the message
     * @param feature the parsed feature, may be {@code null}
     */
    private static void explainReferences(String itemKey, ModelPartVisibilityFeature feature) {
        if (feature == null || feature.isEmpty()) {
            return;
        }
        Set<String> ids = new LinkedHashSet<>();
        Set<String> groups = new LinkedHashSet<>();
        for (ModelPartVisibilityFeature.ModelPartRule rule : feature.rules()) {
            ids.addAll(rule.declaredAttachmentIds());
            groups.addAll(rule.declaredGroups());
        }
        if (ids.isEmpty() && groups.isEmpty()) {
            return;
        }
        AttachmentRegistry registry = AttachmentRepository.registry();
        if (registry.isEmpty()) {
            // Nothing is loaded yet, so nothing can be explained: every reference would look unknown. The one shot for
            // this item is not spent, so the explanation can still happen once the packs are there.
            return;
        }
        if (!EXPLAINED.add(itemKey)) {
            return;
        }
        List<String> unknownIds = new ArrayList<>();
        for (String id : ids) {
            if (registry.find(id).isEmpty()) {
                unknownIds.add(id);
            }
        }
        Set<String> knownGroups = registry.groups();
        List<String> unknownGroups = new ArrayList<>();
        for (String group : groups) {
            if (!knownGroups.contains(group)) {
                unknownGroups.add(group);
            }
        }
        if (unknownIds.isEmpty() && unknownGroups.isEmpty()) {
            return;
        }
        Constants.LOG.info("[ARG] The 'model_part_visibility' feature of '{}' names {} that no loaded attachment "
                        + "declares; such a condition never matches, which is allowed but usually a typo",
                itemKey, describe(unknownIds, unknownGroups));
    }

    /**
     * @param unknownIds    the attachment ids no loaded attachment declares
     * @param unknownGroups the tag groups no loaded attachment declares
     * @return one readable phrase naming both, omitting the empty one
     */
    private static String describe(List<String> unknownIds, List<String> unknownGroups) {
        if (unknownGroups.isEmpty()) {
            return "attachment id(s) " + unknownIds;
        }
        if (unknownIds.isEmpty()) {
            return "tag group(s) " + unknownGroups;
        }
        return "attachment id(s) " + unknownIds + " and tag group(s) " + unknownGroups;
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
        Map<String, ModelBone> bonesByName = model.bonesByName();
        Set<String> plates = new LinkedHashSet<>();
        if (referencePlates != null) {
            // A plate the model does not contain cannot be hidden, exactly like a rule naming such a bone.
            for (String plate : referencePlates) {
                if (bonesByName.containsKey(plate)) {
                    plates.add(plate);
                }
            }
        }
        if (feature == null || feature.isEmpty()) {
            return plates.isEmpty() ? NONE
                    : new ModelPartVisibilityResolver(List.of(), Set.copyOf(plates), model.bonesInOrder());
        }
        List<CompiledRule> rules = new ArrayList<>(feature.rules().size());
        for (ModelPartVisibilityFeature.ModelPartRule rule : feature.rules()) {
            List<ModelBone> matched = matchingBones(rule.partName(), bonesByName, model.bonesInOrder());
            if (matched.isEmpty()) {
                if (unknownParts != null) {
                    unknownParts.accept(rule.partName());
                }
                continue;
            }
            for (ModelBone bone : matched) {
                rules.add(new CompiledRule(bone.name(), rule));
            }
        }
        if (rules.isEmpty() && plates.isEmpty()) {
            return NONE;
        }
        return new ModelPartVisibilityResolver(List.copyOf(rules),
                plates.isEmpty() ? Set.of() : Set.copyOf(plates), model.bonesInOrder());
    }

    /**
     * Matches a rule's part name against the real bones of one model.
     *
     * <p>An exact name matches that bone. A name containing {@code *} is a simple wildcard: every {@code *} matches any
     * sequence of characters, so {@code sight_*} matches {@code sight_front} and {@code sight_rear} and {@code *}
     * matches every bone. The returned bones follow the model's parent-before-child order, which keeps compilation
     * deterministic.</p>
     *
     * @param partName     the authored name
     * @param bonesByName  the model's bones indexed by name
     * @param bonesInOrder the model's bones in hierarchy order
     * @return the matching bones; empty when the name matches no bone
     */
    private static List<ModelBone> matchingBones(String partName, Map<String, ModelBone> bonesByName,
                                                 List<ModelBone> bonesInOrder) {
        if (partName == null || partName.isEmpty()) {
            return List.of();
        }
        ModelBone exact = bonesByName.get(partName);
        if (exact != null) {
            return List.of(exact);
        }
        if (partName.indexOf('*') < 0) {
            return List.of();
        }
        Pattern pattern = wildcardPattern(partName);
        List<ModelBone> matched = new ArrayList<>();
        for (ModelBone bone : bonesInOrder) {
            if (pattern.matcher(bone.name()).matches()) {
                matched.add(bone);
            }
        }
        return matched;
    }

    private static Pattern wildcardPattern(String wildcard) {
        String[] parts = wildcard.split("\\*", -1);
        StringBuilder regex = new StringBuilder();
        for (int index = 0; index < parts.length; index++) {
            if (index > 0) {
                regex.append(".*");
            }
            if (!parts[index].isEmpty()) {
                regex.append(Pattern.quote(parts[index]));
            }
        }
        return Pattern.compile(regex.toString());
    }

    /**
     * Forgets every compiled resolver, so edited JSON applies after a resource reload. Called from the client's single
     * render-cache invalidation entry point, together with the models these resolvers were compiled against.
     */
    public static synchronized void invalidate() {
        CACHE.clear();
        REPORTED.clear();
        EXPLAINED.clear();
    }

    /** @return the number of compiled resolvers, for diagnostics and tests. */
    public static synchronized int cachedCount() {
        return CACHE.size();
    }

    /** @return the number of fitted configurations one resolver has answered, for diagnostics and tests. */
    int cachedAttachmentSetCount() {
        return layers.size();
    }

    private static void reportOnce(String key, String message) {
        if (REPORTED.add(key)) {
            Constants.LOG.warn("[ARG] {}", message);
        }
    }
}
