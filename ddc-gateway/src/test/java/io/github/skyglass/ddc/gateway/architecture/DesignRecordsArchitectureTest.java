package io.github.skyglass.ddc.gateway.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * Every general decision is a record a reader and the trace can rely on (ADR-166), traced upward:
 * each ADR and constraint has a stable OpenFastTrace ID and a status, and once it is {@code draft}`draft` it names the evidence it
 * needs.
 */
class DesignRecordsArchitectureTest {
    private static final Path DESIGN = Path.of("..", "doc", "design");
    private static final Pattern HEADING = Pattern.compile("(?m)^#{3,4} (.+)$");
    private static final Pattern ID = Pattern.compile("\\A\\s*`(dsn|constr)~[a-z0-9-]+~\\d+`");
    private static final Pattern STATUS = Pattern.compile("(?m)^Status: (proposed|draft|approved|superseded by .+)$");
    private static final Pattern NEEDS = Pattern.compile("(?m)^Needs: \\S");
    private static final Pattern TEST_NEEDS = Pattern.compile("(?m)^Needs: .*\\b(utest|itest)\\b");

    // [utest -> dsn~every-decision-and-threat-traces-upward~1]
    @Test
    void everyDecisionAndConstraintHasAnIdAStatusAndItsNeedsOnceDraft() throws IOException {
        final List<String> problems = new ArrayList<>();
        problems.addAll(problems(Files.readString(DESIGN.resolve("architecture_decisions.md")), "#### ADR-"));
        problems.addAll(problems(Files.readString(DESIGN.resolve("constraints.md")), "### "));
        assertThat(problems).as("dsn~every-decision-and-threat-traces-upward~1").isEmpty();
    }

    // [utest -> dsn~every-decision-and-threat-traces-upward~1]
    @Test
    void reportsAMissingIdAMissingStatusAndADraftWithoutNeeds() {
        final String records = """
                #### ADR-1: Without an ID

                Status: proposed

                #### ADR-2: Without a status
                `dsn~without-status~1`

                #### ADR-3: A draft without needs
                `dsn~draft-without-needs~1`

                Status: draft

                #### ADR-4: Complete
                `dsn~complete~1`

                Status: draft

                Needs: utest

                #### ADR-5: A draft without a test type
                `dsn~draft-without-test~1`

                Status: draft

                Needs: impl
                """;
        assertThat(problems(records, "#### ADR-")).containsExactly("ADR-1: Without an ID has no stable ID",
                "ADR-2: Without a status has no status", "ADR-3: A draft without needs is draft without Needs",
                "ADR-5: A draft without a test type is draft without utest or itest");
    }

    // [utest -> dsn~every-decision-and-threat-traces-upward~1]
    @Test
    void everyDecisionAndThreatCoversSomething() throws IOException {
        final List<String> problems = new ArrayList<>(uncovered(Files.readString(DESIGN.resolve("architecture_decisions.md")),
                "dsn"));
        try (Stream<Path> documents = Files.list(DESIGN.resolve("security"))) {
            for (final Path document : documents.filter(file -> file.toString().endsWith(".md")).sorted().toList()) {
                problems.addAll(uncovered(Files.readString(document), "thrt"));
                problems.addAll(uncovered(Files.readString(document), "dsn"));
            }
        }
        problems.addAll(covering(Files.readString(DESIGN.resolve("constraints.md"))));
        final StringBuilder all = new StringBuilder(Files.readString(DESIGN.resolve("architecture_decisions.md")));
        try (Stream<Path> documents = Files.list(DESIGN.resolve("security"))) {
            for (final Path document : documents.filter(file -> file.toString().endsWith(".md")).sorted().toList()) {
                all.append('\n').append(Files.readString(document));
            }
        }
        problems.addAll(coveredWithoutNeed(all.toString()));
        assertThat(problems).as("dsn~every-decision-and-threat-traces-upward~1").isEmpty();
    }

    // [utest -> dsn~every-decision-and-threat-traces-upward~1]
    @Test
    void reportsADecisionOrThreatWithoutCoversAndACoveringConstraint() {
        final String items = """
                `dsn~from-nowhere~1`

                Status: proposed

                `dsn~traced~1`

                Covers:
                - `constr~root~1`

                `thrt~from-nowhere~1`

                Needs: dsn
                """;
        assertThat(uncovered(items, "dsn")).containsExactly("dsn~from-nowhere~1 covers nothing");
        assertThat(uncovered(items, "thrt")).containsExactly("thrt~from-nowhere~1 covers nothing");
        assertThat(coveredWithoutNeed("""
                `dsn~broad~1`

                Needs: utest

                `dsn~narrow~1`

                Covers:
                - `dsn~broad~1`

                `thrt~attack~1`

                Covers:
                - `dsn~narrow~1`
                """)).containsExactly("dsn~broad~1 is covered by a dsn but lacks dsn in its Needs",
                "dsn~narrow~1 is covered by a thrt but lacks thrt in its Needs");
        assertThat(covering("`constr~root~1`\n\nCovers:\n- `dsn~x~1`\n".translateEscapes()))
                .containsExactly("constr~root~1 covers something, but a constraint is a root item");
    }

    /** @return a problem for every item of the kind that the document defines without a {@code Covers:} list */
    static List<String> uncovered(final String document, final String kind) {
        final List<String> problems = new ArrayList<>();
        for (final String[] item : items(document, kind)) {
            if (!item[1].contains("\nCovers:\n- ")) {
                problems.add(item[0] + " covers nothing");
            }
        }
        return problems;
    }

    /** @return a problem for every decision that a decision or threat covers but whose Needs lack the covering type */
    static List<String> coveredWithoutNeed(final String documents) {
        final java.util.Map<String, String> needs = new java.util.LinkedHashMap<>();
        final java.util.Map<String, java.util.Set<String>> coveringKinds = new java.util.LinkedHashMap<>();
        for (final String kind : List.of("dsn", "thrt")) {
            for (final String[] item : items(documents, kind)) {
                final Matcher need = Pattern.compile("(?m)^Needs: (.*)$").matcher(item[1]);
                if ("dsn".equals(kind)) {
                    needs.put(item[0], need.find() ? need.group(1) : "");
                }
                final Matcher covered = Pattern.compile("(?m)^- `(dsn~[a-z0-9.-]+~\\d+)`").matcher(item[1]);
                while (covered.find()) {
                    coveringKinds.computeIfAbsent(covered.group(1), _ -> new java.util.TreeSet<>()).add(kind);
                }
            }
        }
        final List<String> problems = new ArrayList<>();
        coveringKinds.forEach((decision, kinds) -> {
            for (final String kind : kinds) {
                if (!List.of(needs.getOrDefault(decision, "").split(",\\s*")).contains(kind)) {
                    problems.add(decision + " is covered by a " + kind + " but lacks " + kind + " in its Needs");
                }
            }
        });
        return problems;
    }

    /** @return a problem for every constraint that covers something */
    static List<String> covering(final String document) {
        final List<String> problems = new ArrayList<>();
        for (final String[] item : items(document, "constr")) {
            if (item[1].contains("\nCovers:")) {
                problems.add(item[0] + " covers something, but a constraint is a root item");
            }
        }
        return problems;
    }

    /** @return each item of the kind the document defines, its ID on a line of its own, with its text up to the next */
    private static List<String[]> items(final String document, final String kind) {
        final Matcher ids = Pattern.compile("(?m)^`(" + kind + "~[a-z0-9.-]+~\\d+)`$").matcher(document);
        final List<int[]> starts = new ArrayList<>();
        final List<String> names = new ArrayList<>();
        while (ids.find()) {
            starts.add(new int[] { ids.start(), ids.end() });
            names.add(ids.group(1));
        }
        final Matcher any = Pattern.compile("(?m)^(`(dsn|thrt|constr|req)~[a-z0-9.-]+~\\d+`$|#{2,4} )").matcher(document);
        final List<String[]> items = new ArrayList<>();
        for (int index = 0; index < starts.size(); ++index) {
            final int from = starts.get(index)[1];
            final int end = any.find(from) ? any.start() : document.length();
            items.add(new String[] { names.get(index), document.substring(from, end) });
        }
        return items;
    }

    /** @return a problem for every record, a heading starting with the prefix, that lacks an ID, a status, or Needs */
    static List<String> problems(final String document, final String prefix) {
        final List<String> problems = new ArrayList<>();
        final Matcher headings = HEADING.matcher(document);
        final List<int[]> spans = new ArrayList<>();
        while (headings.find()) {
            spans.add(new int[] { headings.start(), headings.end() });
        }
        for (int index = 0; index < spans.size(); ++index) {
            final String heading = document.substring(spans.get(index)[0], spans.get(index)[1]);
            if (!heading.startsWith(prefix)) {
                continue;
            }
            final int end = index + 1 < spans.size() ? spans.get(index + 1)[0] : document.length();
            final String body = document.substring(spans.get(index)[1], end);
            final String name = heading.replaceFirst("^#+ ", "");
            final Matcher status = STATUS.matcher(body);
            if (!ID.matcher(body).lookingAt()) {
                problems.add(name + " has no stable ID");
            } else if (!status.find()) {
                problems.add(name + " has no status");
            } else if ("draft".equals(status.group(1)) && !NEEDS.matcher(body).find()) {
                problems.add(name + " is draft without Needs");
            } else if (prefix.startsWith("#### ADR-") && ("draft".equals(status.group(1))
                    || "approved".equals(status.group(1))) && !TEST_NEEDS.matcher(body).find()) {
                problems.add(name + " is " + status.group(1) + " without utest or itest");
            }
        }
        return problems;
    }
}
