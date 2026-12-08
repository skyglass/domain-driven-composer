package io.github.skyglass.ddc.gateway.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.skyglass.ddc.testsupport.RepositoryFiles;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Every category of the OWASP Top 10 (2021) and of the OWASP API Security Top 10 (2023) is mapped to its assessment
 * area, with its threats (defined in any assessment document), or its open threats and their backlog issues, or the reason it does not apply (ADR-167).
 */
class OwaspMappingArchitectureTest {
    static final List<String> CATEGORIES = Stream.concat(
            IntStream.rangeClosed(1, 10).mapToObj(number -> "A%02d:2021".formatted(number)),
            IntStream.rangeClosed(1, 10).mapToObj(number -> "API%d:2023".formatted(number))).toList();
    private static final Pattern ROW = Pattern.compile(
            "(?m)^\\| ((?:A\\d{2}:2021|API\\d{1,2}:2023)[^|]*) \\| \\[[^]]+]\\(security/([a-z_]+)\\.md\\) \\| ([^|]*) \\| (.*) \\|$");
    private static final Pattern THREAT = Pattern.compile("`(thrt~[a-z0-9-]+~\\d+)`");
    private static final Pattern BACKLOG = Pattern.compile("`([a-z0-9]+(?:-[a-z0-9]+)+)`");

    // [utest -> dsn~owasp-categories-mapped-to-the-assessment~1]
    @Test
    void everyCategoryIsMappedWithThreatsOrAReason() {
        final Path security = RepositoryFiles.resolve("doc/design/security");
        final StringBuilder assessment = new StringBuilder();
        try (Stream<Path> documents = Files.list(security)) {
            documents.filter(document -> document.toString().endsWith(".md")).sorted()
                    .forEach(document -> assessment.append(read(document)).append('\n'));
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
        assertThat(problems(read(RepositoryFiles.resolve("doc/design/security_considerations.md")), assessment.toString(),
                area -> Files.isRegularFile(security.resolve(area + ".md")), OwaspMappingArchitectureTest::backlogExists))
                .isEmpty();
    }

    // [utest -> dsn~owasp-categories-mapped-to-the-assessment~1]
    @Test
    void reportsAMissingCategoryAnUnknownThreatAndAnUnknownIssue() {
        final String document = """
                | A01:2021 Broken Access Control | [area](security/area.md) | `thrt~unknown~1` | — |
                | A02:2021 Cryptographic Failures | [area](security/area.md) | — | Open: later (`no-such-issue`) |
                | A03:2021 Injection | [area](security/area.md) | — | — |
                """;
        assertThat(problems(document, "`thrt~known~1`", area -> true, slug -> false))
                .contains("A01:2021 names thrt~unknown~1, which no assessment document defines",
                        "A02:2021 names the backlog issue no-such-issue, which does not exist",
                        "A03:2021 names neither threats nor open threats nor a reason", "A04:2021 is not mapped");
    }

    static List<String> problems(final String document, final String assessment,
            final Predicate<String> areaExists, final Predicate<String> backlogExists) {
        final List<String> problems = new ArrayList<>();
        final List<String> mapped = new ArrayList<>();
        final Matcher row = ROW.matcher(document);
        while (row.find()) {
            final String category = row.group(1).split(" ")[0];
            mapped.add(category);
            final String name = row.group(2);
            if (!areaExists.test(name)) {
                problems.add(category + " names the area " + name + ", which does not exist");
                continue;
            }
            final Matcher threats = THREAT.matcher(row.group(3));
            boolean answered = false;
            while (threats.find()) {
                answered = true;
                if (!assessment.contains("\n`" + threats.group(1) + "`\n")) {
                    problems.add(category + " names " + threats.group(1) + ", which no assessment document defines");
                }
            }
            final String open = row.group(4).strip();
            if (open.startsWith("Open:")) {
                answered = true;
                final Matcher issues = BACKLOG.matcher(open);
                while (issues.find()) {
                    if (!backlogExists.test(issues.group(1))) {
                        problems.add(category + " names the backlog issue " + issues.group(1)
                                + ", which does not exist");
                    }
                }
            } else if (open.startsWith("Not applicable:")) {
                answered = true;
            }
            if (!answered) {
                problems.add(category + " names neither threats nor open threats nor a reason");
            }
        }
        for (final String category : CATEGORIES) {
            if (!mapped.contains(category)) {
                problems.add(category + " is not mapped");
            }
        }
        return problems;
    }

    private static boolean backlogExists(final String slug) {
        try (Stream<Path> issues = Files.list(RepositoryFiles.resolve("doc/backlog"))) {
            return issues.anyMatch(issue -> issue.getFileName().toString().endsWith("-" + slug + ".md"));
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static String read(final Path file) {
        try {
            return Files.readString(file);
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}
