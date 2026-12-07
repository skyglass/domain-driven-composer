package io.github.skyglass.ddc.gateway.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.skyglass.ddc.testsupport.RepositoryFiles;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * The C1 and C2 views show every actor, external system, and Maven module, so the diagrams stay structural evidence
 * (ADR-36).
 */
class C4ArchitectureDocumentationTest {

    private static final List<String> CONTEXT_ELEMENTS = List.of("Developer", "Client application", "Analyst",
            "Administrator", "Channel consumer", "Reference database", "Subscriber databases",
            "Configuration database", "OpenID provider");

    // [utest -> dsn~c4-diagrams-as-evidence~1]
    @Test
    void theContextViewShowsEveryActorAndExternalSystem() throws IOException {
        final String context = Files.readString(RepositoryFiles.resolve("doc/design/c4/context.md"));
        assertThat(context).contains("C4Context").contains(CONTEXT_ELEMENTS);
    }

    // [utest -> dsn~c4-diagrams-as-evidence~1]
    @Test
    void theContainerViewShowsEveryModule() throws IOException {
        final String containers = Files.readString(RepositoryFiles.resolve("doc/design/c4/containers.md"));
        final List<String> modules = Pattern.compile("<module>(ddc-[a-z-]+)</module>")
                .matcher(Files.readString(RepositoryFiles.resolve("pom.xml"))).results()
                .map(match -> match.group(1)).toList();
        assertThat(modules).isNotEmpty();
        assertThat(containers).contains("C4Container").contains(modules);
    }
}
