package com.arg_studios.arg_weaponry.weapon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRepository;
import com.arg_studios.arg_weaponry.core.PackDiagnostic.Severity;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.features.model_part_visibility.HiddenBones;
import com.arg_studios.arg_weaponry.features.model_part_visibility.ModelPartVisibilityFeature;
import com.arg_studios.arg_weaponry.features.model_part_visibility.ModelPartVisibilityParser;
import com.arg_studios.arg_weaponry.features.model_part_visibility.ModelPartVisibilityResolver;
import com.arg_studios.arg_weaponry.features.model_part_visibility.RenderState;
import com.arg_studios.arg_weaponry.features.model_part_visibility.RenderStates;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.pack.ContentPackSource;
import com.arg_studios.arg_weaponry.pack.PackMetadata;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.BedrockGeometryParser;
import com.arg_studios.arg_weaponry.weapon.model.BoneMesh;
import com.arg_studios.arg_weaponry.weapon.model.ModelBone;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

/**
 * The shipped DMR's iron sights, end to end: the real weapon document, the real geometry and the real resolver.
 *
 * <p>The shipped content declares one rule - {@code sights} is hidden while an attachment that declares
 * {@code arg_scope_default} is fitted - and this is the automated half of the in-game acceptance run for it: with the
 * shipped optic on the gun the iron sights are skipped (they would clip through it), and with nothing fitted they are
 * drawn again. The same test proves that the whole subtree goes with the bone and that nothing else about the gun
 * changes.</p>
 *
 * <p>Both documents are read through {@link JsoncReader}, the reader the content pipeline uses, so the comments the
 * shipped files carry are part of what is being parsed.</p>
 */
class ShippedDmrSightsVisibilityTest {

    private static final String PACK_DIRECTORY = "assets/arg_weaponry/weapon_packs/arg_default_pack";
    private static final String PACK_NAMESPACE = "arg_pack";
    private static final String WEAPON_DOCUMENT =
            "assets/arg_pack/weapons_registry/weapons/dmrs/m100_dmr.json";
    private static final String MODEL_DOCUMENT =
            "assets/arg_pack/models/weapons/dmrs/m100_dmr/m100_dmr.json";

    /** The group the shipped optic declares, and the one the shipped rule asks about. */
    private static final String SCOPE_GROUP = "arg_scope_default";

    /** The group the shipped reflex sight declares; the rule lists it as the second array entry. */
    private static final String SIGHT_GROUP = "arg_sights_default";

    /** The id the shipped optic is registered under. */
    private static final String SCOPE_ID = "arg_pack:dmr_default_scope_tooltip.json";

    @Test
    void theSightsAreHiddenOnlyWhileAnAttachmentDeclaringTheScopeGroupIsFitted() throws Exception {
        ValidationReport report = new ValidationReport();
        ModelPartVisibilityFeature feature = ModelPartVisibilityParser.gunFromDocument(
                document(packRoot().resolve(WEAPON_DOCUMENT)), "arg_default_pack", "m100_dmr.json", report);

        assertNotNull(feature, "the shipped DMR declares 'model_part_visibility'");
        assertFalse(feature.isEmpty());
        assertEquals(1, feature.rules().size(), "one rule: the iron sights");
        assertEquals("sights", feature.rules().get(0).partName());
        assertFalse(feature.rules().get(0).visible());
        assertEquals(Set.of(SCOPE_GROUP, SIGHT_GROUP), feature.rules().get(0).when().supportedGroups(),
                "the rule declares both groups as an array, so either optic that declares one of them hides the sights");
        assertEquals(0, report.count(Severity.WARNING), () -> report.diagnostics().toString());

        WeaponModel model = model();
        assertNotNull(model.bone("sights"), "the shipped model really carries the bone the rule names");
        assertNotNull(model.bone("frontsight"), "and the front sight is one of its children");

        Set<String> unknownParts = new LinkedHashSet<>();
        ModelPartVisibilityResolver resolver = ModelPartVisibilityResolver.compile(feature, model, unknownParts::add);
        assertTrue(unknownParts.isEmpty(), () -> "the shipped rule names a real bone: " + unknownParts);

        HiddenBones fitted = resolver.resolve(RenderState.onGun(Set.of(SCOPE_ID), Set.of(SCOPE_GROUP), 30));
        assertTrue(fitted.contains("sights"), "with the optic on, the iron sights are not drawn");
        assertTrue(fitted.contains("frontsight"), "a hidden bone takes its whole subtree with it");
        assertFalse(fitted.contains("mybeuatiful_m100_sassy"), "nothing else of the gun changes");

        HiddenBones nothingFitted = resolver.resolve(RenderState.onGun(Set.of(), Set.of(), 30));
        assertTrue(nothingFitted.isEmpty(), "with nothing fitted the gun is drawn exactly as it always was");

        // Fitting another optic that does not declare the group is not enough: the condition is about the group, not
        // about the slot being occupied. The shipped reflex sight declares the rule's second array entry, so it hides
        // the iron sights too - and a device that declares neither group leaves them drawn.
        HiddenBones otherOptic = resolver.resolve(RenderState.onGun(Set.of("arg_pack:reflex_sight"),
                Set.of(SIGHT_GROUP), 30));
        assertTrue(otherOptic.contains("sights"), "the reflex sight declares the second array entry, so the sights go");
        HiddenBones unrelated = resolver.resolve(RenderState.onGun(Set.of("arg_pack:arg_suppressor"),
                Set.of("arg_muzzle_default"), 30));
        assertTrue(unrelated.isEmpty(), "a device that declares neither listed group leaves the iron sights drawn");
    }

    @Test
    void theShippedDocumentParsesWithoutAnyFinding() throws Exception {
        // A guard on the content itself: if a future edit turns the rule into something the parser refuses, this fails
        // here instead of in game with an unexplained missing sight.
        ValidationReport report = new ValidationReport();
        ModelPartVisibilityFeature feature = ModelPartVisibilityParser.gunFromDocument(
                document(packRoot().resolve(WEAPON_DOCUMENT)), "arg_default_pack", "m100_dmr.json", report);

        assertNotNull(feature);
        assertTrue(report.diagnostics().isEmpty(),
                () -> "the shipped rule must be usable as written: " + report.diagnostics());
    }

    @Test
    void everyDescendantOfTheSightsIsHiddenWithAScopeAndVisibleWithoutOne(@TempDir Path root) throws Exception {
        // The whole rule, on the real content: the shipped weapon document, the shipped geometry and the shipped
        // attachment definitions, resolved through the same RenderStates the renderer uses.
        ContentPack pack = copyInto(root);
        AttachmentRepository.load(List.of(pack), new ValidationReport());
        WeaponModel model = model();
        assertNotNull(model.bone("sights"));

        ValidationReport report = new ValidationReport();
        ModelPartVisibilityFeature feature = ModelPartVisibilityParser.gunFromDocument(
                document(packRoot().resolve(WEAPON_DOCUMENT)), "arg_default_pack", "m100_dmr.json", report);
        assertNotNull(feature);
        assertEquals(0, report.count(Severity.WARNING), () -> report.diagnostics().toString());
        ModelPartVisibilityResolver resolver = ModelPartVisibilityResolver.compile(feature, model, part -> {
        });

        AttachmentInstall scope = new AttachmentInstall(new ResourceId("arg_pack", "dmr_default_scope_tooltip.json"),
                List.of("scope"));
        Set<String> subtree = subtreeOf(model, "sights");
        assertEquals(Set.of("sights", "frontsight", "flip_", "glowing_part", "bone",
                "fredointhecutthatsascaryrearsight", "octagon78", "flip"), subtree,
                "the real geometry's sights subtree, three levels deep, including a cube child");

        // 1. The scope is fitted: every bone of the subtree, hence every cube and every poly mesh it carries, is hidden.
        HiddenBones fitted = resolver.resolve(RenderStates.ofGun(
                AttachmentTree.of(List.of(scope)), RenderState.UNKNOWN_AMMO_COUNT));
        assertSubtreeHidden(model, fitted, subtree, "fitted scope");

        // 2. Nothing is fitted: nothing is hidden, so every cube and mesh draws as before.
        HiddenBones bare = resolver.resolve(RenderStates.ofGun(
                AttachmentTree.EMPTY, RenderState.UNKNOWN_AMMO_COUNT));
        assertTrue(bare.isEmpty(), "with nothing fitted the gun draws exactly as it always did");

        // 3. The customization screen previews the scope (the ghost): it is drawn on the gun, so the sights must hide too.
        HiddenBones previewed = resolver.resolve(RenderStates.ofGun(AttachmentTree.EMPTY, scope,
                RenderState.UNKNOWN_AMMO_COUNT));
        assertSubtreeHidden(model, previewed, subtree, "previewed scope");
    }

    @Test
    void theArrayRuleHidesTheSightsForEitherOpticAndShowsThemWithNothingFitted(@TempDir Path root) throws Exception {
        // The shipped rule as it is authored now: 'supports_attachment_tag_groups' is an ARRAY, so any optic declaring
        // either group hides the iron sights. Everything below is the real content: the weapon document, the model and
        // the attachment definitions.
        AttachmentRepository.load(List.of(copyInto(root)), new ValidationReport());
        WeaponModel model = model();
        ModelPartVisibilityFeature feature = ModelPartVisibilityParser.gunFromDocument(
                document(packRoot().resolve(WEAPON_DOCUMENT)), "arg_default_pack", "m100_dmr.json",
                new ValidationReport());
        assertNotNull(feature);
        assertEquals(Set.of(SCOPE_GROUP, SIGHT_GROUP), feature.rules().get(0).when().supportedGroups(),
                "the array is read as several groups, not as one literal string");
        ModelPartVisibilityResolver resolver = ModelPartVisibilityResolver.compile(feature, model, part -> {
        });

        AttachmentInstall scope = new AttachmentInstall(new ResourceId("arg_pack", "dmr_default_scope_tooltip.json"),
                List.of("scope"));
        AttachmentInstall sight = new AttachmentInstall(new ResourceId("arg_pack", "reflex_sight"),
                List.of("scope"));

        assertTrue(resolver.resolve(RenderStates.ofGun(AttachmentTree.of(List.of(scope)),
                        RenderState.UNKNOWN_AMMO_COUNT)).contains("sights"),
                "a fitted scope (first array entry) hides the iron sights");
        assertTrue(resolver.resolve(RenderStates.ofGun(AttachmentTree.of(List.of(sight)),
                        RenderState.UNKNOWN_AMMO_COUNT)).contains("sights"),
                "a fitted reflex sight (second array entry) hides them too: an array means ANY of its entries");
        assertTrue(resolver.resolve(RenderStates.ofGun(AttachmentTree.EMPTY, RenderState.UNKNOWN_AMMO_COUNT))
                        .isEmpty(),
                "with nothing fitted the iron sights are drawn");
    }

    /**
     * @param model   the real model
     * @param hidden  the resolved hidden set
     * @param subtree every bone of the {@code sights} subtree
     * @param reason  the configuration being asserted, for the message
     */
    private static void assertSubtreeHidden(WeaponModel model, HiddenBones hidden, Set<String> subtree,
                                            String reason) {
        for (String bone : subtree) {
            assertTrue(hidden.contains(bone), "with a " + reason + " the bone '" + bone + "' is hidden");
            ModelBone found = model.bone(bone);
            assertNotNull(found);
            for (BoneMesh mesh : found.meshes()) {
                assertTrue(hidden.contains(bone), "the " + mesh.source() + " mesh of '" + bone + "' is hidden with it");
            }
        }
    }

    /**
     * @param model  the real model
     * @param root   the bone whose descendants are wanted
     * @return that bone and every descendant at any depth
     */
    private static Set<String> subtreeOf(WeaponModel model, String root) {
        Set<String> subtree = new LinkedHashSet<>();
        subtree.add(root);
        boolean grew = true;
        while (grew) {
            grew = false;
            for (ModelBone bone : model.bonesInOrder()) {
                if (bone.parent() != null && subtree.contains(bone.parent()) && subtree.add(bone.name())) {
                    grew = true;
                }
            }
        }
        return subtree;
    }

    private static WeaponModel model() throws Exception {
        Path file = packRoot().resolve(MODEL_DOCUMENT);
        ValidationReport report = new ValidationReport();
        WeaponModel model = BedrockGeometryParser.parse("arg_default_pack",
                new ResourceId(PACK_NAMESPACE, "models/weapons/dmrs/m100_dmr/m100_dmr"), "m100_dmr.json",
                document(file), report);
        assertNotNull(model, () -> "the shipped geometry must parse: " + report.diagnostics());
        return model;
    }

    private static JsonObject document(Path file) throws Exception {
        JsonElement root = JsoncReader.parse(Files.readString(file, StandardCharsets.UTF_8));
        assertTrue(root.isJsonObject(), file + " must contain a JSON object");
        return root.getAsJsonObject();
    }

    /**
     * @param root a temporary directory
     * @return the shipped pack, copied so the attachment loader can read it
     * @throws Exception when the copy fails
     */
    private static ContentPack copyInto(Path root) throws Exception {
        Path source = packRoot();
        Path target = root.resolve("arg_default_pack");
        try (Stream<Path> walk = Files.walk(source)) {
            for (Path path : walk.toList()) {
                Path destination = target.resolve(source.relativize(path).toString());
                if (Files.isDirectory(path)) {
                    Files.createDirectories(destination);
                } else {
                    Files.createDirectories(destination.getParent());
                    try (InputStream in = Files.newInputStream(path)) {
                        Files.copy(in, destination, StandardCopyOption.REPLACE_EXISTING);
                    }
                }
            }
        }
        return new ContentPack("arg_default_pack", ContentPackSource.BUNDLED,
                new PackMetadata(null, null, null, "arg_default_pack", null, null), target, List.of("arg_pack"));
    }

    private static Path packRoot() throws Exception {
        URL url = ShippedDmrSightsVisibilityTest.class.getClassLoader().getResource(PACK_DIRECTORY);
        if (url != null && "file".equals(url.getProtocol())) {
            return Path.of(url.toURI());
        }
        // Fallback for a test runner whose working directory is the module directory.
        Path fallback = Path.of("src/main/resources").resolve(PACK_DIRECTORY);
        assertTrue(Files.isDirectory(fallback), "the bundled content pack must be reachable from the test");
        return fallback;
    }
}
