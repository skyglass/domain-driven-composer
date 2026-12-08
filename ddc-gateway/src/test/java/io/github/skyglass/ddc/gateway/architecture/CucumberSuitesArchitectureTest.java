package io.github.skyglass.ddc.gateway.architecture;

import static io.cucumber.junit.platform.engine.Constants.GLUE_PROPERTY_NAME;
import static io.cucumber.junit.platform.engine.Constants.OBJECT_FACTORY_PROPERTY_NAME;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.skyglass.ddc.testsupport.RepositoryFiles;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.platform.suite.api.ConfigurationParameter;
import org.junit.platform.suite.api.IncludeTags;
import org.junit.platform.suite.api.SelectDirectories;

/**
 * The Cucumber suites run the scenarios as ADR-7 decides: {@code DomainClassCucumberTest} every {@code @domain}
 * scenario of the gateway's contexts on domain objects without Spring, {@code GatewayCucumberIT} every other one
 * against the application, in a Failsafe execution of its own; together they select every context but the composer's.
 * The composer's context {@code composition} has the same two suites in {@code ddc-composer}:
 * {@code ComposerDomainClassCucumberTest} and {@code ComposerCucumberIT}.
 */
class CucumberSuitesArchitectureTest {
    private static final Path DOMAIN = Path.of("doc", "design", "domain");
    private static final Class<?> DOMAIN_SUITE = suite("DomainClassCucumberTest");
    private static final Class<?> APPLICATION_SUITE = suite("GatewayCucumberIT");

    // [utest -> dsn~cucumber-acceptance-tests~1]
    @Test
    void bothSuitesSelectEveryContextOfTheGateway() throws IOException {
        final List<String> contexts = gatewayContexts();
        assertThat(contexts).isNotEmpty();
        assertThat(selected(DOMAIN_SUITE)).containsExactlyInAnyOrderElementsOf(contexts);
        assertThat(selected(APPLICATION_SUITE)).containsExactlyInAnyOrderElementsOf(contexts);
    }

    // [utest -> dsn~cucumber-acceptance-tests~1]
    @Test
    void domainRulesRunWithoutSpringAndUseCasesAgainstTheApplication() {
        assertThat(DOMAIN_SUITE.getAnnotation(IncludeTags.class).value()).containsExactly("domain");
        assertThat(parameters(DOMAIN_SUITE)).containsEntry(OBJECT_FACTORY_PROPERTY_NAME,
                "io.cucumber.core.backend.DefaultObjectFactory");
        assertThat(APPLICATION_SUITE.getAnnotation(IncludeTags.class).value())
                .containsExactly("!domain | integration");
        assertThat(parameters(APPLICATION_SUITE)).containsEntry(GLUE_PROPERTY_NAME,
                "io.github.skyglass.ddc.gateway.bdd").doesNotContainKey(OBJECT_FACTORY_PROPERTY_NAME);
    }

    // [utest -> dsn~cucumber-acceptance-tests~1]
    @Test
    void theApplicationSuiteRunsOnlyInItsOwnExecution() throws IOException {
        final String pom = Files.readString(RepositoryFiles.resolve("ddc-gateway/pom.xml"));
        assertThat(pom).contains("<excludes><exclude>**/*CucumberIT.java</exclude></excludes>")
                .contains("<id>run-cucumber-suites</id>").contains("<include>**/*CucumberIT.java</include>");
    }

    // [utest -> dsn~cucumber-acceptance-tests~1]
    @Test
    void theComposerSuitesRunTheCompositionContextTheSameWay() throws IOException {
        final String folder = "ddc-composer/src/test/java/io/github/skyglass/ddc/composer/bdd/";
        final String domainSuite = Files.readString(RepositoryFiles.resolve(folder + "ComposerDomainClassCucumberTest.java"));
        final String applicationSuite = Files.readString(RepositoryFiles.resolve(folder + "ComposerCucumberIT.java"));
        final String composition = "@SelectDirectories(\"../doc/design/domain/composition\")";

        assertThat(domainSuite).contains(composition, "@IncludeTags(\"domain\")",
                "value = \"io.cucumber.core.backend.DefaultObjectFactory\")");
        assertThat(applicationSuite).contains(composition, "@IncludeTags(\"!domain | integration\")",
                "value = \"io.github.skyglass.ddc.composer.bdd\")").doesNotContain("OBJECT_FACTORY_PROPERTY_NAME");
    }

    private static Class<?> suite(final String name) {
        try {
            return Class.forName("io.github.skyglass.ddc.gateway.bdd." + name);
        } catch (final ClassNotFoundException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static List<String> gatewayContexts() throws IOException {
        try (Stream<Path> folders = Files.list(RepositoryFiles.resolve(DOMAIN.toString()))) {
            return folders.filter(folder -> Files.isRegularFile(folder.resolve("feature.md")))
                    .map(folder -> folder.getFileName().toString()).filter(name -> !"composition".equals(name))
                    .sorted().toList();
        }
    }

    private static List<String> selected(final Class<?> suite) {
        return Arrays.stream(suite.getAnnotation(SelectDirectories.class).value())
                .map(directory -> Path.of(directory).getFileName().toString()).sorted().toList();
    }

    private static Map<String, String> parameters(final Class<?> suite) {
        return Arrays.stream(suite.getAnnotationsByType(ConfigurationParameter.class))
                .collect(Collectors.toMap(ConfigurationParameter::key, ConfigurationParameter::value));
    }
}
