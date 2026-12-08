package io.github.skyglass.ddc.gateway.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.skyglass.ddc.testsupport.RepositoryFiles;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * The security assessment is nine documents of one shape (ADR-163): an answer, the main threats with {@code Needs: dsn}
 * and no {@code Covers}, the required controls, a table of each threat's decisions, and the residual risk and open
 * threats; threats are defined nowhere else. The trace checks that a decision covers every threat.
 */
class SecurityAssessmentArchitectureTest {
    static final List<String> DOCUMENTS = List.of("affects_authentication_authorization",
            "introduces_or_modifies_sensitive_data_handling_security_relevant_processing_or_data_access_behavior",
            "impacts_external_interfaces_apis", "involves_new_dependencies_or_services",
            "affects_infrastructure_or_configuration", "data_at_rest_pii_and_local_persistence",
            "accountability_compliance_and_auditability", "availability_and_failure_handling",
            "tier_segregation_and_trusted_operator_boundary");
    private static final List<String> SECTIONS = List.of("## Main Threats", "## Required Controls", "## Mitigations",
            "## Residual Risk and Open Threats");
    private static final Pattern ANSWER = Pattern.compile("\\A# [^\\n]+\\n\\n(Yes|No)\\. \\S");
    private static final Pattern THREAT_ID = Pattern.compile("(?m)^`(thrt~[a-z0-9-]+~\\d+)`$");
    private static final String SECURITY_FOLDER = "doc/design/security";

    // [utest -> dsn~security-assessment-documents~1]
    @Test
    void everyAssessmentDocumentHasItsShape() throws IOException {
        final List<String> problems = new ArrayList<>();
        final String index = Files.readString(RepositoryFiles.resolve("doc/design/security_considerations.md"));
        for (final String name : DOCUMENTS) {
            if (!index.contains("(security/" + name + ".md)")) {
                problems.add(name + " is not linked from security_considerations.md");
            }
            final Path document = RepositoryFiles.resolve(SECURITY_FOLDER + "/" + name + ".md");
            if (Files.exists(document)) {
                problems.addAll(problems(name, Files.readString(document)));
            } else {
                problems.add(name + " is missing");
            }
        }
        assertThat(problems).as("dsn~security-assessment-documents~1").isEmpty();
    }

    // [utest -> dsn~security-assessment-documents~1]
    @Test
    void threatsAreDefinedOnlyInTheAssessmentDocuments() throws IOException {
        final Path security = RepositoryFiles.resolve(SECURITY_FOLDER);
        try (Stream<Path> files = Files.walk(RepositoryFiles.resolve("doc"))) {
            final List<Path> elsewhere = files.filter(file -> file.toString().endsWith(".md"))
                    .filter(file -> !file.getParent().equals(security)).filter(SecurityAssessmentArchitectureTest::definesThreat)
                    .toList();
            assertThat(elsewhere).as("threats defined outside %s", SECURITY_FOLDER).isEmpty();
        }
    }

    // [utest -> dsn~security-assessment-documents~1]
    @Test
    void reportsEveryDeviationFromTheShape() {
        final String document = """
                # An Area

                Maybe.

                ## Main Threats

                ### A Threat
                `thrt~a-threat~1`

                One sentence.

                Status: proposed

                Covers:
                - `req~something~1`

                ## Mitigations

                No table.
                """;
        assertThat(problems("area", document)).containsExactly("area does not start with Yes. or No. and a reason",
                "area lacks ## Required Controls", "area lacks ## Residual Risk and Open Threats",
                "area: thrt~a-threat~1 lacks Needs: dsn", "area: thrt~a-threat~1 has Covers",
                "area: thrt~a-threat~1 is not in the mitigations table");
    }

    /** @return the deviations of one assessment document from its shape */
    static List<String> problems(final String name, final String document) {
        final List<String> problems = new ArrayList<>();
        if (!ANSWER.matcher(document).lookingAt()) {
            problems.add(name + " does not start with Yes. or No. and a reason");
        }
        for (final String section : SECTIONS) {
            if (!document.contains("\n" + section + "\n")) {
                problems.add(name + " lacks " + section);
            }
        }
        final String threats = section(document, "## Main Threats");
        final String mitigations = section(document, "## Mitigations");
        final Matcher ids = THREAT_ID.matcher(threats);
        while (ids.find()) {
            final String id = ids.group(1);
            final int next = threats.indexOf("\n### ", ids.end());
            final String body = threats.substring(ids.end(), next < 0 ? threats.length() : next);
            if (!body.contains("\nNeeds: dsn")) {
                problems.add(name + ": " + id + " lacks Needs: dsn");
            }
            if (body.contains("\nCovers:")) {
                problems.add(name + ": " + id + " has Covers");
            }
            if (!mitigations.contains("| `" + id + "` |")) {
                problems.add(name + ": " + id + " is not in the mitigations table");
            }
        }
        return problems;
    }

    private static String section(final String document, final String heading) {
        final int start = document.indexOf("\n" + heading + "\n");
        if (start < 0) {
            return "";
        }
        final int end = document.indexOf("\n## ", start + heading.length() + 1);
        return document.substring(start, end < 0 ? document.length() : end);
    }

    private static boolean definesThreat(final Path file) {
        try {
            return THREAT_ID.matcher(Files.readString(file)).find();
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}
