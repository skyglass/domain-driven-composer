package io.github.skyglass.ddc.gateway.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.gherkin.GherkinParser;
import io.cucumber.messages.types.Envelope;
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
 * Keeps the specifications filed by feature, requirement, and use case, indexed by the system requirements, and
 * written in valid Gherkin (ADR-9).
 */
class SpecificationLayoutTest {

    private static final Pattern INDEX_ROW = Pattern.compile("\\[`(req~[a-z0-9.-]+~\\d+)`]\\(([^)]+/requirement\\.md)\\)");
    private static final Pattern COVERS_REQUIREMENT = Pattern.compile("# Covers: (req~[a-z0-9.-]+~\\d+)");

    // [utest -> dsn~specifications-filed-by-feature-requirement-use-case~1]
    @Test
    void everyFeatureFileIsValidGherkin() {
        final List<String> errors = new ArrayList<>();
        final GherkinParser parser = GherkinParser.builder().includeSource(false).includePickles(false).build();
        for (final Path feature : files("doc", ".feature")) {
            try {
                parser.parse(feature).map(Envelope::getParseError).flatMap(java.util.Optional::stream)
                        .forEach(error -> errors.add(relative(feature) + ": " + error.getMessage()));
            } catch (final IOException exception) {
                throw new UncheckedIOException(exception);
            }
        }
        assertThat(files("doc", ".feature")).isNotEmpty();
        assertThat(errors).as("Gherkin parse errors").isEmpty();
    }

    // [utest -> dsn~specifications-filed-by-feature-requirement-use-case~1]
    @Test
    void everyIndexedRequirementHasItsDocumentAndId() throws IOException {
        final Path index = RepositoryFiles.resolve("doc/system_requirements.md");
        final Matcher row = INDEX_ROW.matcher(Files.readString(index));
        final List<String> errors = new ArrayList<>();
        int rows = 0;
        while (row.find()) {
            rows++;
            final Path requirement = index.getParent().resolve(row.group(2)).normalize();
            if (!Files.isRegularFile(requirement)) {
                errors.add(row.group(1) + ": missing " + relative(requirement));
            } else if (!Files.readString(requirement).contains("`" + row.group(1) + "`")) {
                errors.add(row.group(1) + ": not declared in " + relative(requirement));
            }
        }
        assertThat(rows).as("indexed requirements").isPositive();
        assertThat(errors).isEmpty();
    }

    // [utest -> dsn~specifications-filed-by-feature-requirement-use-case~1]
    @Test
    void everyScenarioFileSitsUnderTheRequirementItCovers() throws IOException {
        final List<String> errors = new ArrayList<>();
        for (final Path feature : files("doc", "scenarios.feature")) {
            final Path requirementFolder = owningRequirementFolder(feature);
            final Path requirement = requirementFolder.resolve("requirement.md");
            if (!Files.isRegularFile(requirement)) {
                errors.add(relative(feature) + ": no requirement.md in " + relative(requirementFolder));
                continue;
            }
            final String requirementText = Files.readString(requirement);
            final Matcher covers = COVERS_REQUIREMENT.matcher(Files.readString(feature));
            while (covers.find()) {
                if (!requirementText.contains("`" + covers.group(1) + "`")) {
                    errors.add(relative(feature) + ": covers " + covers.group(1) + ", filed under "
                            + relative(requirement));
                }
            }
        }
        assertThat(errors).isEmpty();
    }

    // [utest -> dsn~specifications-filed-by-feature-requirement-use-case~1]
    @Test
    void productWideAndSecurityRequirementsSitInTheirGroups() throws IOException {
        final String index = Files.readString(RepositoryFiles.resolve("doc/system_requirements.md"));
        final int security = index.indexOf("## Security Requirements");
        final String securityList = security < 0 ? "" : index.substring(security);
        final List<String> errors = new ArrayList<>();
        for (final Path requirement : files("doc/design/domain/requirements", "requirement.md")) {
            final String text = Files.readString(requirement);
            final Matcher id = Pattern.compile("(?m)^`(req~[a-z0-9.-]+~\\d+)`$").matcher(text);
            final String name = id.find() ? id.group(1) : relative(requirement);
            final String group = requirement.getParent().getParent().getFileName().toString();
            if ("global".equals(group) && !text.contains("- `feat~domain-driven-composer~1`")) {
                errors.add(name + ": a product-wide requirement covers feat~domain-driven-composer~1");
            } else if ("security".equals(group) && !securityList.contains("`" + name + "`")) {
                errors.add(name + ": a security requirement is listed under Security Requirements");
            } else if (!List.of("global", "security").contains(group)) {
                errors.add(relative(requirement) + ": only the groups global and security sit outside a context");
            }
        }
        assertThat(errors).isEmpty();
    }

    /** Domain contexts file scenarios by requirement and use case; the demo by requirement only. */
    private static Path owningRequirementFolder(final Path feature) {
        final Path folder = feature.getParent();
        return Files.isRegularFile(folder.resolve("requirement.md")) ? folder : folder.getParent();
    }

    private static List<Path> files(final String directory, final String suffix) {
        try (Stream<Path> paths = Files.walk(RepositoryFiles.resolve(directory))) {
            return paths.filter(path -> path.getFileName().toString().endsWith(suffix)).sorted().toList();
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static String relative(final Path path) {
        return RepositoryFiles.root().relativize(path).toString();
    }
}
