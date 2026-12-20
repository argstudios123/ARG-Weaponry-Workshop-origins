package com.arg_studios.arg_weaponry.attachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinition;
import com.arg_studios.arg_weaponry.attachment.definition.AttachmentDefinitionParser;
import com.arg_studios.arg_weaponry.core.PackDiagnostic;
import com.arg_studios.arg_weaponry.core.PackDiagnostic.Severity;
import com.arg_studios.arg_weaponry.core.ValidationReport;
import com.arg_studios.arg_weaponry.json.JsoncReader;
import com.arg_studios.arg_weaponry.weapon.ResourceId;

import org.junit.jupiter.api.Test;

/**
 * The {@code needs_connectors} flag: the property that decides whether an attachment is mounted on a bone at all.
 *
 * <p>It is the source of truth for the virtual slots (a connector-less attachment gives its category a slot), so the
 * parse has to be exact: absent means {@code true} - which is every definition written before the flag existed - and a
 * value that cannot be read falls back to {@code true} instead of silently turning an optic into an unmountable part. The
 * singular spelling is read as an alias with one warning per file.</p>
 */
class AttachmentDefinitionParserNeedsConnectorsTest {

    private static final ResourceId FILE = new ResourceId("arg_pack", "attachments/magazines/extended_mag_1");

    private static final String BASE = "\"attachment_name\": \"extended_mag_1\","
            + " \"attachment_id\": \"arg_pack:extended_mag_1\", \"attachment_category\": \"magazines\","
            + " \"attachment_tag_groups\": [\"rifle_mags\"]";

    @Test
    void anAttachmentThatSaysNothingKeepsNeedingAConnector() {
        ValidationReport report = new ValidationReport();

        AttachmentDefinition definition = parse(document(BASE), report);

        assertNotNull(definition);
        assertTrue(definition.needsConnectors(), "every definition written before the flag existed keeps its behaviour");
        assertEquals(0, report.count(Severity.WARNING), "and nothing is reported for a property it never wrote");
    }

    @Test
    void falseDeclaresAnAttachmentThatIsNeverMounted() {
        ValidationReport report = new ValidationReport();

        AttachmentDefinition definition = parse(document(BASE + ", \"needs_connectors\": false"), report);

        assertNotNull(definition);
        assertFalse(definition.needsConnectors());
        assertEquals(0, report.count(Severity.WARNING), "the shipped magazine declares it, so it is not a finding");
    }

    @Test
    void trueIsExactlyTheDefault() {
        ValidationReport report = new ValidationReport();

        AttachmentDefinition definition = parse(document(BASE + ", \"needs_connectors\": true"), report);

        assertNotNull(definition);
        assertTrue(definition.needsConnectors());
        assertEquals(0, report.count(Severity.WARNING));
    }

    @Test
    void aValueThatIsNotABooleanWarnsAgainstItsPointerAndFallsBackToTrue() {
        ValidationReport report = new ValidationReport();

        AttachmentDefinition definition = parse(document(BASE + ", \"needs_connectors\": \"false\""), report);

        assertNotNull(definition, "an unusable flag must not reject the attachment");
        assertTrue(definition.needsConnectors(), "and must not turn a mounted part into an unmountable one");
        assertEquals(1, report.count(Severity.WARNING));
        PackDiagnostic finding = findingAt(report, "$.needs_connectors");
        assertEquals("$.needs_connectors", finding.location(), "the creator is told which property is wrong");
        assertTrue(finding.message().contains("true or false"), finding.message());
    }

    @Test
    void theSingularAliasIsStillReadAndReportedOnce() {
        ValidationReport report = new ValidationReport();

        AttachmentDefinition definition = parse(document(BASE + ", \"needs_connector\": false"), report);

        assertNotNull(definition);
        assertFalse(definition.needsConnectors(), "the earlier spelling keeps working");
        assertEquals(1, report.count(Severity.WARNING), "and is reported exactly once");
        assertTrue(findingAt(report, "$.needs_connector").message().contains("renamed"),
                findingAt(report, "$.needs_connector").message());
    }

    @Test
    void thePluralKeyWinsWhenBothAreDeclared() {
        ValidationReport report = new ValidationReport();

        AttachmentDefinition definition = parse(document(BASE
                + ", \"needs_connectors\": false, \"needs_connector\": true"), report);

        assertNotNull(definition);
        assertFalse(definition.needsConnectors(), "'needs_connectors' is authoritative");
        assertEquals(1, report.count(Severity.WARNING), "one warning per file, however the alias was used");
        assertEquals("$.needs_connector", findingAt(report, "$.needs_connector").location());
    }

    @Test
    void neitherSpellingIsReportedAsAnUnknownProperty() {
        ValidationReport report = new ValidationReport();

        parse(document(BASE + ", \"needs_connector\": true"), report);
        boolean unknownProperty = report.diagnostics().stream()
                .anyMatch(finding -> finding.message().contains("does not know the property"));
        assertFalse(unknownProperty, "the parser knows both spellings: " + report.diagnostics());
    }

    /**
     * @param report   the report to search
     * @param location the JSON pointer the finding must carry
     * @return the finding at that pointer
     */
    private static PackDiagnostic findingAt(ValidationReport report, String location) {
        return report.diagnostics().stream().filter(finding -> location.equals(finding.location())).findFirst()
                .orElseThrow(() -> new AssertionError("no finding at '" + location + "': " + report.diagnostics()));
    }

    /**
     * @param json   the document
     * @param report the report to collect findings in
     * @return the parsed definition
     */
    private static AttachmentDefinition parse(String json, ValidationReport report) {
        try {
            return new AttachmentDefinitionParser("arg_pack", "attachments/magazines/extended_mag_1.json", FILE, report)
                    .parse(JsoncReader.parse(json).getAsJsonObject());
        } catch (JsoncReader.JsoncException e) {
            throw new AssertionError("the test document is not valid JSON: " + e.getMessage(), e);
        }
    }

    /**
     * @param body the document body
     * @return the document
     */
    private static String document(String body) {
        return "{" + body + "}";
    }
}
