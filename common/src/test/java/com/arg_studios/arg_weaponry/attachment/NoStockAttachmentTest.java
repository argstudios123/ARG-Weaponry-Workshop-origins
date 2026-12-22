package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.authority.AttachmentAuthority;
import com.arg_studios.arg_weaponry.attachment.client.gui.AttachmentScreenModel;
import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentHost;
import com.arg_studios.arg_weaponry.attachment.compatibility.AttachmentVerdict;
import com.arg_studios.arg_weaponry.attachment.compatibility.VirtualSlots;
import com.arg_studios.arg_weaponry.attachment.connector.AttachmentConnectors;
import com.arg_studios.arg_weaponry.attachment.connector.ConnectorCatalog;
import com.arg_studios.arg_weaponry.attachment.connector.ConnectorResolver;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.definition.feature.WeaponModifierFeature;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentInstall;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentLimits;
import com.arg_studios.arg_weaponry.attachment.hierarchy.AttachmentTree;
import com.arg_studios.arg_weaponry.attachment.modifier.ModifierKey;
import com.arg_studios.arg_weaponry.attachment.modifier.WeaponModifiers;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRegistry;
import com.arg_studios.arg_weaponry.attachment.registry.AttachmentRepository;
import com.arg_studios.arg_weaponry.attachment.weapon.WeaponAttachmentCompatibility;
import com.arg_studios.arg_weaponry.core.PackDiagnostic.Severity;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.features.model_part_visibility.ModelPartVisibilityFeature;
import com.arg_studios.arg_weaponry.features.model_part_visibility.ModelPartVisibilityParser;
import com.arg_studios.arg_weaponry.features.model_part_visibility.ModelPartVisibilityResolver;
import com.arg_studios.arg_weaponry.features.model_part_visibility.RenderState;
import com.arg_studios.arg_weaponry.features.model_part_visibility.RenderStates;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.pack.ContentPack;
import com.arg_studios.arg_weaponry.weapon.ResourceId;
import com.arg_studios.arg_weaponry.weapon.model.WeaponModel;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * The shipped {@code no_stock} attachment: a stock that declares {@code needs_connectors: false}, so it has no geometry
 * of its own and only its tag group ({@code arg_stocks_default}) and its {@code weapon_modifiers} speak.
 *
 * <p>The akr74ru is the gun it belongs to: its model carries a real {@code am_stocks} connector for a physical stock and
 * its rules key off the same {@code arg_stocks_default} group. These assertions follow that gun through the whole
 * pipeline - load, slot list, authority, the folded modifiers and the visibility of its three stock bones - using the
 * real pack files, so a broken link in any of them fails here instead of in game.</p>
 */
class NoStockAttachmentTest {

    private static final String AKR_DOCUMENT = "weapons_registry/weapons/assault_rifles/akr74ru.json";
    private static final ResourceId NO_STOCK = new ResourceId("arg_pack", "no_stock");
    private static final ResourceId LIGHT_STOCK = new ResourceId("arg_pack", "light_stock");
    private static final int AMMO = 30;

    @Test
    void itLoadsAsItsJsonSaysWithoutAnError(@TempDir Path root) throws Exception {
        ValidationReport report = loadPack(root);
        AttachmentDefinition definition = AttachmentRepository.registry().find(NO_STOCK).orElse(null);

        assertNotNull(definition, "the definition is registered under its authored attachment_id");
        assertEquals(0, report.count(Severity.ERROR), "no load error: " + report.diagnostics());
        assertEquals("no_stock", definition.name());
        assertEquals("stocks", definition.category().id());
        assertEquals(List.of("arg_stocks_default"), definition.groups());
        assertFalse(definition.needsConnectors(), "it declares needs_connectors: false");
        assertTrue(AttachmentConnectors.slots(AttachmentRepository.registry(), definition).isEmpty(),
                "it exposes no connector of its own, and its missing model is never read for one");

        WeaponModifierFeature modifiers = modifierFeature(definition);
        assertNotNull(modifiers, "its weapon_modifiers feature is parsed");
        assertEquals(2.9, modifiers.value(ModifierKey.RECOIL), 0.0);
        assertEquals(0.9, modifiers.value(ModifierKey.HORIZONTAL_RECOIL), 0.0);
        assertEquals(1.2, modifiers.value(ModifierKey.SPREAD), 0.0);
        assertEquals(0.95, modifiers.value(ModifierKey.AIM_SPEED), 0.0, "'aim_speed' is the accepted alias");
    }

    @Test
    void itIsOfferedInTheStocksSlotOfTheAkr74ruAndAcceptedThere(@TempDir Path root) throws Exception {
        loadPack(root);
        AttachmentRegistry registry = AttachmentRepository.registry();
        AttachmentHost host = akr74ruHost(root, registry);

        assertEquals(List.of("scope", "grip", "muzzle", "stocks"), host.slots(),
                "the akr74ru's model carries a real stocks connector, so no virtual slot is added for it");
        assertEquals(List.of("magazines"), host.virtualSlots(), "the magazines still get their virtual slot");

        AttachmentScreenModel screen = AttachmentScreenModel.build(registry, AttachmentTree.EMPTY,
                path -> path.isEmpty() ? host : AttachmentHost.none(), AttachmentLimits.defaults());
        List<String> stocksCandidates = screen.candidatesFor("stocks").stream()
                .map(entry -> entry.definition().idString()).toList();
        assertTrue(stocksCandidates.contains(NO_STOCK.asString()),
                "no_stock is listed in the Stocks slot: " + stocksCandidates);
        assertTrue(stocksCandidates.contains(LIGHT_STOCK.asString()), "next to the stock with geometry");
        assertFalse(screen.candidatesFor("scope").stream()
                .anyMatch(entry -> entry.definition().idString().equals(NO_STOCK.asString())),
                "and it stays out of the other connectors");

        AttachmentDefinition definition = registry.find(NO_STOCK).orElseThrow();
        assertEquals(AttachmentVerdict.ACCEPTED, AttachmentAuthority.check(AttachmentTree.EMPTY, definition,
                host.policy(), host.allSlots(), AttachmentConnectors.slots(registry, definition), "stocks",
                AttachmentLimits.defaults(), host.virtualSlots()));
    }

    @Test
    void itsModifiersAreAppliedWhileItIsInstalled(@TempDir Path root) throws Exception {
        loadPack(root);
        AttachmentRegistry registry = AttachmentRepository.registry();
        AttachmentTree tree = AttachmentTree.EMPTY.with(AttachmentInstall.of(NO_STOCK, "stocks"));

        WeaponModifiers folded = WeaponModifiers.of(tree, registry);

        assertEquals(2.9, folded.recoil(), 0.0);
        assertEquals(0.9, folded.horizontalRecoil(), 0.0);
        assertEquals(1.2, folded.spread(), 0.0);
        assertEquals(0.95, folded.aimSpeed(), 0.0);
        assertEquals(1.0, folded.damage(), 0.0, "the keys it does not declare stay neutral");
    }

    @Test
    void theAkr74ruCountsItAsAnInstalledStockForItsVisibilityRules(@TempDir Path root) throws Exception {
        loadPack(root);
        JsonObject document = akr74ruDocument(root);
        ValidationReport report = new ValidationReport();
        ModelPartVisibilityFeature feature = ModelPartVisibilityParser.gunFromDocument(document, "arg_default_pack",
                AKR_DOCUMENT, report);
        assertNotNull(feature, "the gun's visibility rules parse");
        assertTrue(report.diagnostics().isEmpty(), report.diagnostics().toString());
        List<String> unknown = new ArrayList<>();
        ModelPartVisibilityResolver resolver = ModelPartVisibilityResolver.compile(feature, akr74ruModel(root),
                unknown::add);
        assertTrue(unknown.isEmpty(), "every rule names a bone of the model: " + unknown);

        // No stock fitted: the gun shows its default stock and hides the adapter (the 'does_not_supports' rule speaks).
        assertStockBones(resolver, AttachmentTree.EMPTY, true, false, true);
        // A stock with geometry: the default stock goes away, the adapter and the stock bone show.
        assertStockBones(resolver, AttachmentTree.EMPTY.with(AttachmentInstall.of(LIGHT_STOCK, "stocks")),
                false, true, true);
        // no_stock: its arg_stocks_default group counts exactly like the real stock's, because the rules key off the
        // group and never off the attachment id.
        assertStockBones(resolver, AttachmentTree.EMPTY.with(AttachmentInstall.of(NO_STOCK, "stocks")),
                false, true, true);
    }

    /**
     * @param resolver        the akr74ru's compiled visibility
     * @param tree            the fitted attachments
     * @param defaultStockVisible whether the default stock bone must be visible
     * @param adapterVisible      whether the adapter bone must be visible
     * @param noStockBoneVisible  whether the no_stock bone must be visible
     */
    private static void assertStockBones(ModelPartVisibilityResolver resolver, AttachmentTree tree,
                                         boolean defaultStockVisible, boolean adapterVisible,
                                         boolean noStockBoneVisible) {
        RenderState state = RenderStates.ofGun(tree, AMMO);
        assertEquals(defaultStockVisible, resolver.isBoneVisible("default_stock", state),
                "default_stock with groups " + state.attachmentGroups());
        assertEquals(adapterVisible, resolver.isBoneVisible("ar_stock_adapter", state),
                "ar_stock_adapter with groups " + state.attachmentGroups());
        assertEquals(noStockBoneVisible, resolver.isBoneVisible("no_stock", state),
                "no_stock bone with groups " + state.attachmentGroups());
    }

    // ---------------------------------------------------------------- helpers

    private static ValidationReport loadPack(Path root) throws Exception {
        ContentPack pack = ShippedPackFixture.copyInto(root);
        ValidationReport report = new ValidationReport();
        AttachmentRepository.load(List.of(pack), report);
        return report;
    }

    private static JsonObject akr74ruDocument(Path root) throws Exception {
        return JsoncReader.parse(Files.readString(root.resolve(ShippedPackFixture.PACK_ID)
                .resolve("assets/arg_pack/" + AKR_DOCUMENT))).getAsJsonObject();
    }

    private static WeaponModel akr74ruModel(Path root) {
        ContentPack pack = ShippedPackFixture.pack(root.resolve(ShippedPackFixture.PACK_ID));
        WeaponModel model = ConnectorCatalog.instance().model(pack,
                new ResourceId("arg_pack", "weapons/assault_rifles/akr74ru/akr74ru"));
        assertNotNull(model, "the akr74ru model resolves");
        return model;
    }

    private static AttachmentHost akr74ruHost(Path root, AttachmentRegistry registry) throws Exception {
        WeaponAttachmentCompatibility compatibility = WeaponAttachmentCompatibility.of(akr74ruDocument(root));
        List<String> modelSlots = ConnectorResolver.slotNames(akr74ruModel(root));
        List<String> virtualSlots = VirtualSlots.forHost(registry, compatibility.policy(), modelSlots);
        return new AttachmentHost(compatibility.policy(), modelSlots, virtualSlots);
    }

    private static WeaponModifierFeature modifierFeature(AttachmentDefinition definition) {
        for (var feature : definition.features()) {
            if (feature instanceof WeaponModifierFeature modifiers) {
                return modifiers;
            }
        }
        return null;
    }
}
