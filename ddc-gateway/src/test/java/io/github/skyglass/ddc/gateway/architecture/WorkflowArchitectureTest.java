package io.github.skyglass.ddc.gateway.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.skyglass.ddc.testsupport.RepositoryFiles;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Every completed changeset passed its planning audit (ADR-12) and proves each acceptance criterion by named evidence
 * (ADR-13).
 */
class WorkflowArchitectureTest {

    private static final Set<String> REQUIRED_GATES = Set.of("acceptance-criteria-traced", "trace-targets-exist",
            "dependencies-done", "open-questions-resolved");
    private static final Set<String> FLAG_GATES = Set.of("scope-stays-in-bounds", "failure-paths-tested",
            "events-stay-the-source-of-truth", "built-as-the-gateways-own-client");
    private static final Pattern GATE_ROW = Pattern.compile("^\\| ([a-z-]+) \\| (REQUIRED|FLAG) \\| ([A-Z]+) \\|",
            Pattern.MULTILINE);
    private static final Pattern EVIDENCE_ROW = Pattern.compile("^\\| ([^|]+) \\| ([^|]+) \\| (\\w+) \\|$",
            Pattern.MULTILINE);

    // [utest -> dsn~planning-audit-before-code~1]
    @Test
    void everyCompletedChangesetPassedItsPlanningAudit() {
        final List<String> errors = new ArrayList<>();
        for (final Path changeset : completedChangesets()) {
            final String audit = section(changeset, "Planning Audit");
            if (!audit.contains("Overall: PASS")) {
                errors.add(name(changeset) + ": Overall is not PASS");
            }
            final Matcher gate = GATE_ROW.matcher(audit);
            final Set<String> seen = new java.util.HashSet<>();
            while (gate.find()) {
                seen.add(gate.group(1));
                if ("PENDING".equals(gate.group(3)) || ("REQUIRED".equals(gate.group(2)) && !"PASS".equals(gate.group(3)))) {
                    errors.add(name(changeset) + ": gate " + gate.group(1) + " is " + gate.group(3));
                }
            }
            for (final String required : union(REQUIRED_GATES, FLAG_GATES)) {
                if (!seen.contains(required)) {
                    errors.add(name(changeset) + ": gate " + required + " is missing");
                }
            }
        }
        assertThat(errors).isEmpty();
    }

    // [utest -> dsn~acceptance-evidence~1]
    @Test
    void everyCompletedChangesetProvesEachAcceptanceCriterion() {
        final List<String> errors = new ArrayList<>();
        for (final Path changeset : completedChangesets()) {
            final long criteria = section(changeset, "Acceptance Criteria").lines()
                    .filter(line -> line.startsWith("* ")).count();
            final Matcher row = EVIDENCE_ROW.matcher(section(changeset, "Acceptance Evidence"));
            long verified = 0;
            while (row.find()) {
                if (row.group(1).startsWith("Acceptance criterion") || row.group(1).startsWith("---")) {
                    continue;
                }
                if ("Verified".equals(row.group(3))) {
                    verified++;
                } else {
                    errors.add(name(changeset) + ": evidence is " + row.group(3) + " for " + row.group(1));
                }
            }
            if (verified != criteria) {
                errors.add(name(changeset) + ": " + criteria + " criteria, " + verified + " verified");
            }
        }
        assertThat(errors).isEmpty();
    }

    private static List<Path> completedChangesets() {
        try (Stream<Path> paths = Files.walk(RepositoryFiles.resolve("doc/changesets"))) {
            return paths.filter(path -> path.getFileName().toString().matches("\\d+-.+\\.md")).sorted().toList();
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static String section(final Path changeset, final String heading) {
        try {
            final String text = Files.readString(changeset);
            final int start = text.indexOf("\n## " + heading + "\n");
            if (start < 0) {
                return "";
            }
            final int end = text.indexOf("\n## ", start + heading.length() + 5);
            return end < 0 ? text.substring(start) : text.substring(start, end);
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static Set<String> union(final Set<String> first, final Set<String> second) {
        final Set<String> all = new java.util.HashSet<>(first);
        all.addAll(second);
        return all;
    }

    private static String name(final Path changeset) {
        return changeset.getFileName().toString();
    }
}
