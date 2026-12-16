package net.skycomposer.sgc.gateway.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import net.skycomposer.sgc.testsupport.RepositoryFiles;

/**
 * The DBA provides every database identity (ADR-59): no production code creates, changes, or drops a role, grants,
 * revokes, changes the server's configuration, or creates a schema: a schema needs no declaration (ADR-173).
 * {@code sgc-test-support} and the examples are no production code.
 */
class DbaProvidesIdentitiesArchitectureTest {
    private static final Pattern ADMINISTRATION = Pattern.compile(SqlLiterals.ROLES_AND_GRANTS.pattern() + "|"
            + SqlLiterals.ALTER_SYSTEM.pattern().replace("(?i)", "") + "|"
            + SqlLiterals.CREATE_SCHEMA.pattern().replace("(?i)", ""));

    static List<Path> productionSources() {
        return SqlLiterals.sourceRoots(RepositoryFiles.root(), "main").stream()
                .filter(root -> !root.startsWith(RepositoryFiles.resolve("sgc-test-support"))).toList();
    }

    // [utest -> dsn~dba-provides-identities~1]
    @Test
    void productionCodeAdministersNoDatabase() {
        assertThat(productionSources()).isNotEmpty();
        assertThat(SqlLiterals.findings(productionSources(), ADMINISTRATION, Set.of()))
                .as("ADR-59: the DBA provides roles, grants, and schemas; the gateway administers no database")
                .isEmpty();
    }

    // [utest -> dsn~dba-provides-identities~1]
    @Test
    void createsNoSchema() {
        assertThat(SqlLiterals.findings(productionSources(), SqlLiterals.CREATE_SCHEMA, Set.of())).isEmpty();
    }

    // [utest -> dsn~dba-provides-identities~1]
    @Test
    void detectsARoleAGrantAndASchemaInProductionCode(@TempDir final Path sources) throws IOException {
        Files.writeString(sources.resolve("Roles.java"), "class Roles { String sql = \"create role teller login\"; }");
        Files.writeString(sources.resolve("Grants.java"), """
                class Grants { String sql = \"""
                    GRANT SELECT, INSERT ON accounts.account TO teller
                    \"""; }
                """);
        Files.writeString(sources.resolve("Schemas.java"), "class Schemas { String sql = \"CREATE SCHEMA x\"; }");
        Files.writeString(sources.resolve("Mitigation.java"),
                "class Mitigation { String text = \"Ask the DBA to grant the role what it needs.\"; }");
        assertThat(SqlLiterals.findings(List.of(sources), ADMINISTRATION, Set.of()))
                .containsExactly("Grants.java", "Roles.java", "Schemas.java");
    }
}
