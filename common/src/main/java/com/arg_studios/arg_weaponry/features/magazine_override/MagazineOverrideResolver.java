package com.arg_studios.arg_weaponry.features.magazine_override;

import com.arg_studios.arg_weaponry.Constants;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;
import com.arg_studios.arg_weaponry.attachment.persistence.AttachmentStorage;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.features.model_part_visibility.RenderState;
import com.arg_studios.arg_weaponry.features.model_part_visibility.RenderStates;
import com.arg_studios.arg_weaponry.weapon.AmmoCapacity;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinition;
import com.arg_studios.arg_weaponry.weapon.WeaponDefinitionParser;
import com.google.gson.JsonObject;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * The one place that answers "what does the fitted magazine make of this gun".
 *
 * <p>A gun's definition describes the gun as it ships: its default magazine bone, its default capacity and its default
 * animation lists. A {@code magazine_override} feature lets one fitted attachment replace those, so every system that
 * reads them - the server's reload and firing rules, the client's HUD, the renderer's bone walk and the animation
 * selectors - has to ask the same question and get the same answer. That question lives here.</p>
 *
 * <h2>The effective view</h2>
 * <p>{@link #resolve} returns an {@link Effective}: the capacity, the one visible magazine bone, the reload sequence
 * and the five animation lists to use <em>for that stack</em>, with every part the matching override does not declare
 * filled in from the gun's own definition. A gun that does not declare the feature, or that has no matching attachment,
 * gets its own values back unchanged - no copying, no guessing and no behaviour change.</p>
 *
 * <h2>Priority</h2>
 * <p>The matching override is the <strong>first entry of {@code magazine_overrides} whose selector matches</strong>, in
 * file order, whether it matched by attachment id or by tag group. There is no second rule: a pack that wants a
 * specific attachment to outrank a broader group declares the specific entry first.</p>
 *
 * <h2>Reload eligibility</h2>
 * <p>The effective {@code reload_sequences} are the matching override's list, or the gun's own list when it declares none.
 * Steps that carry {@code using_attachment} are then filtered: {@code true} keeps a step only while an override is
 * active, {@code false} only while none is, and an absent flag always keeps it. The step's {@code when} expression is
 * still evaluated afterwards, so both have to hold. The deprecated {@code using_extended_mag_attachment} spelling is
 * accepted by the parser and means exactly the same thing. Guns without the feature ignore the flag entirely. See
 * {@link #eligibleSteps}.</p>
 *
 * <h2>Parsed once per content generation</h2>
 * <p>The feature is read from the definition's retained source document on first use and remembered for that document,
 * exactly like the renderer treats {@code model_part_visibility}. Load-time diagnostics come from
 * {@code WeaponDefinitionParser}, which parses the same entry with the load report; this reader is silent and never
 * throws, so an edit made while the game runs cannot take a frame or a tick down.</p>
 */
public final class MagazineOverrideResolver {

    /** Parsed features, keyed by the definition's source document, so a draw never re-reads a definition. */
    private static final Map<JsonObject, Optional<MagazineOverrideFeature>> CACHE =
            Collections.synchronizedMap(new WeakHashMap<>());

    private MagazineOverrideResolver() {
    }

    /**
     * What the gun looks like with the fitted magazine in place.
     *
     * @param ammoCapacity       the capacity to use; the definition's own when no override declares one
     * @param visibleBone        the one magazine bone to draw, or {@code null} when the gun declares no feature
     * @param magazineBones      every declared magazine bone, in declaration order; empty when no feature
     * @param reloadSequences    the reload sequence to use, never {@code null}
     * @param drawAnimations     the {@code draw_anims} to use, never {@code null}
     * @param inspectAnimations  the {@code inspect_anims} to use, never {@code null}
     * @param holsterAnimations  the {@code holster_anims} to use, never {@code null}
     * @param idleAnimations     the {@code idle_anims} to use, never {@code null}
     * @param fireAnimations     the {@code fire_anims} to use, never {@code null}
     * @param activeOverride     the override that produced this view, or {@code null} when none matched
     */
    public record Effective(AmmoCapacity ammoCapacity, String visibleBone, List<String> magazineBones,
                            List<WeaponDefinition.ReloadStep> reloadSequences,
                            List<WeaponDefinition.DrawSelection> drawAnimations,
                            List<WeaponDefinition.AnimationSelection> inspectAnimations,
                            List<WeaponDefinition.AnimationSelection> holsterAnimations,
                            List<WeaponDefinition.AnimationSelection> idleAnimations,
                            List<WeaponDefinition.AnimationSelection> fireAnimations,
                            MagazineOverrideEntry activeOverride) {

        public Effective {
            magazineBones = magazineBones == null ? List.of() : List.copyOf(magazineBones);
            reloadSequences = reloadSequences == null ? List.of() : List.copyOf(reloadSequences);
            drawAnimations = drawAnimations == null ? List.of() : List.copyOf(drawAnimations);
            inspectAnimations = inspectAnimations == null ? List.of() : List.copyOf(inspectAnimations);
            holsterAnimations = holsterAnimations == null ? List.of() : List.copyOf(holsterAnimations);
            idleAnimations = idleAnimations == null ? List.of() : List.copyOf(idleAnimations);
            fireAnimations = fireAnimations == null ? List.of() : List.copyOf(fireAnimations);
        }

        /** @return whether an override matched the fitted magazine. */
        public boolean hasActiveOverride() {
            return activeOverride != null;
        }

        /** @return whether the gun declares a magazine bone list at all. */
        public boolean declaresMagazines() {
            return !magazineBones.isEmpty();
        }

        /**
         * @return every declared magazine bone except the visible one, in declaration order; the renderer hides these
         *         and their subtrees. Empty when the gun declares no bones or no visible bone could be resolved.
         */
        public List<String> hiddenBones() {
            if (magazineBones.isEmpty() || visibleBone == null) {
                return List.of();
            }
            List<String> hidden = new ArrayList<>(magazineBones.size());
            for (String bone : magazineBones) {
                if (!bone.equals(visibleBone)) {
                    hidden.add(bone);
                }
            }
            return List.copyOf(hidden);
        }

        /**
         * @param boneName a bone of the gun's model, may be {@code null}
         * @return whether that bone is the magazine bone this view draws
         */
        public boolean isMagazineBoneVisible(String boneName) {
            return boneName != null && boneName.equals(visibleBone);
        }

        /**
         * This view as a {@link WeaponDefinition}: the same gun with the effective reload sequence and the five effective
         * animation lists.
         *
         * <p>Useful because every selector in the mod already reads a definition. Handing them this copy means the idle,
         * firing, draw, holster, inspection and reload paths need no knowledge of the feature at all, and there is no way
         * for one of them to read a different list than another.</p>
         *
         * @param definition the gun's own definition, may be {@code null}
         * @return the configured definition, or {@code null} when there is no definition; the same instance when nothing
         *         differs from it
         */
        public WeaponDefinition configured(WeaponDefinition definition) {
            if (definition == null) {
                return null;
            }
            return definition.withAnimations(reloadSequences, drawAnimations, inspectAnimations, holsterAnimations,
                    idleAnimations, fireAnimations);
        }
    }

    /**
     * @param definition the gun's definition, may be {@code null}
     * @return the effective view of a gun with nothing fitted
     */
    public static Effective resolve(WeaponDefinition definition) {
        return resolve(definition, Set.of(), Set.of());
    }

    /**
     * @param definition the gun's definition, may be {@code null}
     * @param stack      the stack whose fitted attachments decide the magazine, may be {@code null}
     * @return the effective view of that stack
     */
    public static Effective resolve(WeaponDefinition definition, ItemStack stack) {
        // A gun without the feature costs nothing: no tree read, no tag-group lookup, no allocation.
        if (featureOf(definition) == null) {
            return resolve(definition, Set.of(), Set.of());
        }
        return resolve(definition, AttachmentStorage.tree(stack));
    }

    /**
     * @param definition the gun's definition, may be {@code null}
     * @param tree       the attachments fitted to the stack, may be {@code null}
     * @return the effective view of that configuration; the tree is read the same way the renderer reads it, so the
     *         previewed attachment of the customization screen counts exactly like a fitted one
     */
    public static Effective resolve(WeaponDefinition definition, AttachmentTree tree) {
        if (featureOf(definition) == null) {
            return resolve(definition, Set.of(), Set.of());
        }
        RenderState state = RenderStates.ofGun(tree, RenderState.UNKNOWN_AMMO_COUNT);
        return resolve(definition, state.attachmentIds(), state.attachmentGroups());
    }

    /**
     * @param definition       the gun's definition, may be {@code null}
     * @param attachmentIds    the canonical ids of the fitted attachments, may be {@code null}
     * @param attachmentGroups the tag groups those attachments declare, may be {@code null}
     * @return the effective view of that configuration, never {@code null}
     */
    public static Effective resolve(WeaponDefinition definition, Set<String> attachmentIds,
                                    Set<String> attachmentGroups) {
        return resolve(featureOf(definition), definition, attachmentIds, attachmentGroups);
    }

    /**
     * Builds the effective view from an already parsed feature.
     *
     * <p>Separate from {@link #resolve(WeaponDefinition, Set, Set)} so the fallbacks can be exercised without a document
     * and so a caller that parsed the feature once can reuse it.</p>
     *
     * @param feature          the parsed feature, may be {@code null}
     * @param definition       the gun's definition, may be {@code null}
     * @param attachmentIds    the canonical ids of the fitted attachments, may be {@code null}
     * @param attachmentGroups the tag groups those attachments declare, may be {@code null}
     * @return the effective view, never {@code null}
     */
    public static Effective resolve(MagazineOverrideFeature feature, WeaponDefinition definition,
                                    Set<String> attachmentIds, Set<String> attachmentGroups) {
        AmmoCapacity capacity = definition == null ? null : definition.ammoCapacity();
        List<WeaponDefinition.ReloadStep> reload = definition == null ? List.of() : definition.reloadSequences();
        List<WeaponDefinition.DrawSelection> draw = definition == null ? List.of() : definition.drawAnimations();
        List<WeaponDefinition.AnimationSelection> inspect =
                definition == null ? List.of() : definition.inspectAnimations();
        List<WeaponDefinition.AnimationSelection> holster =
                definition == null ? List.of() : definition.holsterAnimations();
        List<WeaponDefinition.AnimationSelection> idle = definition == null ? List.of() : definition.idleAnimations();
        List<WeaponDefinition.AnimationSelection> fire = definition == null ? List.of() : definition.fireAnimations();

        if (feature == null || feature.isEmpty()) {
            return new Effective(capacity, null, List.of(), reload, draw, inspect, holster, idle, fire, null);
        }

        MagazineOverrideEntry override = feature.match(attachmentIds, attachmentGroups);
        // A matching override that declares no (usable) bone keeps the default magazine visible instead of hiding
        // every magazine; the parser has already warned about that entry.
        String visibleBone = override != null && override.showBone() != null ? override.showBone()
                : feature.defaultBone();
        // using_attachment: a step that declares the flag is only eligible for the magazine state it was authored for.
        // 'when' still decides which eligible step plays, so both must hold.
        boolean overrideActive = override != null;
        List<WeaponDefinition.ReloadStep> steps = eligibleSteps(
                override == null ? reload : override.reloadSequences(reload), overrideActive);
        if (override == null) {
            return new Effective(capacity, visibleBone, feature.magazineBones(), steps, draw, inspect, holster,
                    idle, fire, null);
        }
        return new Effective(override.capacity(capacity), visibleBone, feature.magazineBones(), steps,
                override.drawAnimations(draw), override.inspectAnimations(inspect),
                override.holsterAnimations(holster), override.idleAnimations(idle),
                override.fireAnimations(fire), override);
    }

    /**
     * Drops the reload steps that were authored for the other magazine state.
     *
     * <p>{@code using_attachment} is an eligibility gate, not a condition:</p>
     * <ul>
     *   <li>{@code true} - the step is kept only while an override is active, i.e. while the fitted magazine is one the
     *       gun's {@code magazine_override} feature describes;</li>
     *   <li>{@code false} - the step is kept only while no override is active;</li>
     *   <li>absent - the step is always kept.</li>
     * </ul>
     * <p>The step's {@code when} expression is evaluated afterwards, by {@link
     * com.arg_studios.arg_weaponry.weapon.reload.ReloadSequenceSelector} and the planner, over the steps that survive
     * this gate. So {@code "using_attachment": true} together with {@code "when": "reload_count == 0"} means
     * "the empty reload, but only with the override magazine fitted", and a list that pairs a {@code true} step with a
     * {@code false} step of the same {@code when} behaves like an if/else.</p>
     *
     * <p>The gate is only applied to a gun that declares the feature: on any other weapon the flag is ignored entirely,
     * so no unrelated gun can change behaviour by carrying a stray key.</p>
     *
     * @param steps          the sequence to filter, never {@code null}
     * @param overrideActive whether a {@code magazine_override} entry matched the fitted magazine
     * @return the eligible steps, in file order; the same list when no step declares the flag
     */
    static List<WeaponDefinition.ReloadStep> eligibleSteps(List<WeaponDefinition.ReloadStep> steps,
                                                           boolean overrideActive) {
        boolean declaresFlag = false;
        for (WeaponDefinition.ReloadStep step : steps) {
            if (step != null && step.usingAttachment() != null) {
                declaresFlag = true;
                break;
            }
        }
        if (!declaresFlag) {
            return steps;
        }
        List<WeaponDefinition.ReloadStep> eligible = new ArrayList<>(steps.size());
        for (WeaponDefinition.ReloadStep step : steps) {
            if (step == null) {
                continue;
            }
            Boolean flag = step.usingAttachment();
            if (flag == null || flag == overrideActive) {
                eligible.add(step);
            }
        }
        return List.copyOf(eligible);
    }

    /**
     * The gun's parsed {@code magazine_override} entry.
     *
     * <p>The definition's retained source document is read once; every later call for that document is a map lookup, so
     * a per-frame caller pays no parsing. A definition without a source (a hand-built one in a test) declares no
     * feature.</p>
     *
     * @param definition the gun's definition, may be {@code null}
     * @return the feature, or {@code null} when the gun does not declare one
     */
    public static MagazineOverrideFeature featureOf(WeaponDefinition definition) {
        JsonObject source = definition == null ? null : definition.source();
        if (source == null) {
            return null;
        }
        Optional<MagazineOverrideFeature> cached = CACHE.get(source);
        if (cached != null) {
            return cached.orElse(null);
        }
        MagazineOverrideFeature parsed = parseQuietly(definition, source);
        CACHE.put(source, Optional.ofNullable(parsed));
        return parsed;
    }

    /**
     * Forgets every parsed feature, so edited JSON applies after a resource reload. The cache is keyed by the source
     * document, which a reload replaces anyway; this only releases the old entries immediately.
     */
    public static void invalidate() {
        CACHE.clear();
    }

    /**
     * Reads the feature without reporting anything, for the runtime path.
     *
     * <p>Load-time diagnostics come from the same parser called by {@code WeaponDefinitionParser}; this call is silent
     * and swallows a failure as "no feature", because a broken definition must never take a frame or a tick down.</p>
     *
     * @param definition the definition that owns the document, for the log message and the source labels
     * @param source     the retained source document
     * @return the feature, or {@code null} when it is absent or unreadable
     */
    private static MagazineOverrideFeature parseQuietly(WeaponDefinition definition, JsonObject source) {
        String packId = definition.fileIdentity() == null ? ValidationReport.frameworkScope()
                : definition.fileIdentity().namespace();
        String sourceName = definition.fileIdentity() == null ? "<definition>"
                : definition.fileIdentity().path();
        try {
            return WeaponDefinitionParser.readMagazineOverride(source, packId, sourceName, new ValidationReport());
        } catch (RuntimeException exception) {
            Constants.LOG.warn("[ARG] The 'magazine_override' feature of '{}' could not be read ({}); the gun keeps its"
                    + " default magazine, capacity and animations", sourceName, exception.toString());
            return null;
        }
    }
}
