package io.github.skyglass.ddc.gateway.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.skyglass.ddc.testsupport.RepositoryFiles;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Every trace item traces upward and carries its evidence (ADR-166): one test per rule, over the items of the
 * requirements, the constraints, the ADRs, and the security assessment, and over the trace tags in the code.
 */
class TraceRulesArchitectureTest {
    private static final Pattern ID_LINE = Pattern.compile("(?m)^`((feat|req|constr|thrt|dsn)~[a-z0-9.-]+~\\d+)`$");
    private static final Pattern BLOCK_END = Pattern.compile("(?m)^(`(feat|req|constr|thrt|dsn)~[a-z0-9.-]+~\\d+`$|#{1,4} )");
    private static final Pattern STATUS = Pattern.compile("(?m)^Status: (\\S+)");
    private static final Pattern NEEDS = Pattern.compile("(?m)^Needs: (.*)$");
    private static final Pattern COVERS = Pattern.compile("(?m)^Covers:\\n((?:- `[^`]+`\\n?)+)");
    private static final Pattern COVERED = Pattern.compile("- `([^`]+)`");
    private static final Pattern TAG_AT_REQUIREMENT = Pattern.compile("\\[(impl|utest|itest|at) -> req~");
    private static final String RULE = "dsn~every-decision-and-threat-traces-upward~1";

    /** One trace item: its ID, kind, status, needed types, and the items it covers. */
    record Item(String id, String kind, String status, List<String> needs, List<String> covers) {
    }

    // [utest -> dsn~every-decision-and-threat-traces-upward~1]
    @Test
    void everyDecisionCoversWhatItServes() {
        assertThat(model().values()).extracting(Item::kind).contains("feat", "req", "constr", "thrt", "dsn");
        assertThat(uncoveredDecisions(model())).as(RULE).isEmpty();
    }

    // [utest -> dsn~every-decision-and-threat-traces-upward~1]
    @Test
    void everyThreatCoversWhatItEndangersAndNeedsADecision() {
        assertThat(threatProblems(model())).as(RULE).isEmpty();
    }

    // [utest -> dsn~every-decision-and-threat-traces-upward~1]
    @Test
    void everyConstraintIsARootThatNeedsADecision() {
        assertThat(constraintProblems(model())).as(RULE).isEmpty();
    }

    // [utest -> dsn~every-decision-and-threat-traces-upward~1]
    @Test
    void everyCoveredItemListsTheCoveringType() {
        assertThat(missingNeeds(model())).as(RULE).isEmpty();
    }

    // [utest -> dsn~every-decision-and-threat-traces-upward~1]
    @Test
    void aDraftOrApprovedDecisionNeedsATestTypeAndAProposedOneNoEvidence() {
        assertThat(evidenceProblems(model())).as(RULE).isEmpty();
    }

    // [utest -> dsn~every-decision-and-threat-traces-upward~1]
    @Test
    void noChainOfDecisionsFormsACycle() {
        assertThat(cycles(model())).as(RULE).isEmpty();
    }

    // [utest -> dsn~every-decision-and-threat-traces-upward~1]
    @Test
    void noCodeOrTestTagPointsAtARequirement() throws IOException {
        final List<String> tagged = new ArrayList<>();
        try (Stream<Path> files = Files.walk(RepositoryFiles.root())) {
            files.filter(Files::isRegularFile).filter(TraceRulesArchitectureTest::isSource).forEach(file -> {
                if (TAG_AT_REQUIREMENT.matcher(read(file)).find()) {
                    tagged.add(RepositoryFiles.root().relativize(file).toString());
                }
            });
        }
        assertThat(tagged).as(RULE).isEmpty();
    }

    // [utest -> dsn~every-decision-and-threat-traces-upward~1]
    @Test
    void reportsEveryBrokenRule() {
        final Map<String, Item> items = parse("""
                `constr~root~1`

                Covers:
                - `dsn~a~1`

                Needs: utest

                `dsn~a~1`

                Status: proposed

                Needs: utest

                Covers:
                - `dsn~b~1`

                `dsn~b~1`

                Status: draft

                Needs: impl

                Covers:
                - `dsn~a~1`

                `dsn~nowhere~1`

                Status: proposed

                `thrt~loose~1`

                Status: proposed
                """);
        assertThat(uncoveredDecisions(items)).containsExactly("dsn~nowhere~1 covers nothing");
        assertThat(threatProblems(items)).containsExactly("thrt~loose~1 covers nothing",
                "thrt~loose~1 does not need a decision");
        assertThat(constraintProblems(items)).containsExactly("constr~root~1 covers something",
                "constr~root~1 does not need a decision");
        assertThat(missingNeeds(items)).containsExactly("dsn~a~1 is covered by a constr but lacks constr in its Needs",
                "dsn~a~1 is covered by a dsn but lacks dsn in its Needs",
                "dsn~b~1 is covered by a dsn but lacks dsn in its Needs");
        assertThat(evidenceProblems(items)).containsExactly("dsn~a~1 is proposed but needs evidence utest",
                "dsn~b~1 is draft without utest or itest");
        assertThat(cycles(items)).containsExactly("dsn~a~1 is in a cycle of decisions covering decisions",
                "dsn~b~1 is in a cycle of decisions covering decisions");
    }

    static List<String> uncoveredDecisions(final Map<String, Item> items) {
        return items.values().stream().filter(item -> "dsn".equals(item.kind()) && item.covers().isEmpty())
                .map(item -> item.id() + " covers nothing").toList();
    }

    static List<String> threatProblems(final Map<String, Item> items) {
        final List<String> problems = new ArrayList<>();
        for (final Item item : items.values()) {
            if ("thrt".equals(item.kind())) {
                if (item.covers().isEmpty()) {
                    problems.add(item.id() + " covers nothing");
                }
                if (!item.needs().contains("dsn")) {
                    problems.add(item.id() + " does not need a decision");
                }
            }
        }
        return problems;
    }

    static List<String> constraintProblems(final Map<String, Item> items) {
        final List<String> problems = new ArrayList<>();
        for (final Item item : items.values()) {
            if ("constr".equals(item.kind())) {
                if (!item.covers().isEmpty()) {
                    problems.add(item.id() + " covers something");
                }
                if (!item.needs().contains("dsn")) {
                    problems.add(item.id() + " does not need a decision");
                }
            }
        }
        return problems;
    }

    static List<String> missingNeeds(final Map<String, Item> items) {
        final Set<String> problems = new java.util.TreeSet<>();
        for (final Item covering : items.values()) {
            for (final String target : covering.covers()) {
                final Item covered = items.get(target);
                if (covered != null && !covered.needs().contains(covering.kind())) {
                    problems.add(target + " is covered by a " + covering.kind() + " but lacks " + covering.kind()
                            + " in its Needs");
                }
            }
        }
        return List.copyOf(problems);
    }

    static List<String> evidenceProblems(final Map<String, Item> items) {
        final List<String> problems = new ArrayList<>();
        for (final Item item : items.values()) {
            if (!"dsn".equals(item.kind())) {
                continue;
            }
            final List<String> evidence = item.needs().stream()
                    .filter(need -> List.of("impl", "utest", "itest").contains(need)).toList();
            if ("proposed".equals(item.status()) && !evidence.isEmpty()) {
                problems.add(item.id() + " is proposed but needs evidence " + String.join(", ", evidence));
            } else if (List.of("draft", "approved").contains(item.status())
                    && !evidence.contains("utest") && !evidence.contains("itest")) {
                problems.add(item.id() + " is " + item.status() + " without utest or itest");
            }
        }
        return problems;
    }

    static List<String> cycles(final Map<String, Item> items) {
        final Set<String> inCycle = new java.util.TreeSet<>();
        for (final Item start : items.values()) {
            if ("dsn".equals(start.kind()) && reaches(items, start.id(), start.id(), new HashSet<>())) {
                inCycle.add(start.id());
            }
        }
        return inCycle.stream().map(id -> id + " is in a cycle of decisions covering decisions").toList();
    }

    private static boolean reaches(final Map<String, Item> items, final String from, final String target,
            final Set<String> visited) {
        final Item item = items.get(from);
        if (item == null || !visited.add(from)) {
            return false;
        }
        for (final String next : item.covers()) {
            if (next.equals(target) || next.startsWith("dsn~") && reaches(items, next, target, visited)) {
                return true;
            }
        }
        return false;
    }

    /** @return the trace items of the documents that define requirements, constraints, ADRs, and threats */
    static Map<String, Item> model() {
        final Map<String, Item> items = new LinkedHashMap<>();
        for (final Path document : documents()) {
            items.putAll(parse(read(document)));
        }
        return items;
    }

    static Map<String, Item> parse(final String document) {
        final Map<String, Item> items = new LinkedHashMap<>();
        final Matcher id = ID_LINE.matcher(document);
        final Matcher end = BLOCK_END.matcher(document);
        while (id.find()) {
            final int stop = end.find(id.end()) ? end.start() : document.length();
            final String block = document.substring(id.end(), stop);
            final Matcher status = STATUS.matcher(block);
            final Matcher needs = NEEDS.matcher(block);
            final List<String> covers = new ArrayList<>();
            final Matcher list = COVERS.matcher(block);
            if (list.find()) {
                final Matcher covered = COVERED.matcher(list.group(1));
                while (covered.find()) {
                    covers.add(covered.group(1));
                }
            }
            items.put(id.group(1), new Item(id.group(1), id.group(2), status.find() ? status.group(1) : "",
                    needs.find() ? List.of(needs.group(1).strip().split(",\\s*")) : List.of(), covers));
        }
        return items;
    }

    private static List<Path> documents() {
        final List<Path> documents = new ArrayList<>(List.of(RepositoryFiles.resolve("doc/system_requirements.md"),
                RepositoryFiles.resolve("doc/design/architecture_decisions.md"),
                RepositoryFiles.resolve("doc/design/constraints.md")));
        try (Stream<Path> files = Files.walk(RepositoryFiles.resolve("doc/design"))) {
            files.filter(file -> {
                final String name = file.getFileName().toString();
                return "requirement.md".equals(name) || "feature.md".equals(name)
                        || file.getParent().endsWith(Path.of("design", "security")) && name.endsWith(".md");
            }).sorted().forEach(documents::add);
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
        return documents;
    }

    private static boolean isSource(final Path file) {
        final String path = file.toString();
        return (path.endsWith(".java") || path.endsWith(".feature") || path.endsWith(".py") || path.endsWith(".go")
                || path.endsWith(".sh")) && !path.contains("/target/") && !path.contains("/.git/")
                && !path.contains("/node_modules/") && !path.endsWith("TraceRulesArchitectureTest.java");
    }

    private static String read(final Path file) {
        try {
            return Files.readString(file);
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}
