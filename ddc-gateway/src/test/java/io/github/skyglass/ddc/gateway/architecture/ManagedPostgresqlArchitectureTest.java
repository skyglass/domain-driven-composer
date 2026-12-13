package io.github.skyglass.ddc.gateway.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.skyglass.ddc.testsupport.RepositoryFiles;

/**
 * The gateway works with a managed PostgreSQL (`constr~managed-postgresql-supported~1`, ADR-59): the PostgreSQL plugin's
 * production code issues no {@code ALTER SYSTEM}, which a managed service refuses; the DBA sets the server's settings
 * through the provider (the user guide's page "Set up the database").
 */
class ManagedPostgresqlArchitectureTest {

    // [utest -> dsn~dba-provides-identities~1]
    @Test
    void thePostgresqlPluginIssuesNoAlterSystem() {
        final Path plugin = RepositoryFiles.resolve("ddc-database-postgresql/src/main/java");
        assertThat(plugin).isDirectory();
        assertThat(SqlLiterals.findings(List.of(plugin), SqlLiterals.ALTER_SYSTEM, Set.of())).isEmpty();
    }

    // [utest -> dsn~dba-provides-identities~1]
    @Test
    void detectsAnAlterSystem(@TempDir final Path sources) throws IOException {
        Files.writeString(sources.resolve("Settings.java"),
                "class Settings { String sql = \"ALTER SYSTEM SET wal_level = logical\"; }");
        assertThat(SqlLiterals.findings(List.of(sources), SqlLiterals.ALTER_SYSTEM, Set.of()))
                .containsExactly("Settings.java");
    }
}
