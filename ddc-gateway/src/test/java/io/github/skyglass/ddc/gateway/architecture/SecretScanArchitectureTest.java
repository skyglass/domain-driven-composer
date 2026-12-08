package io.github.skyglass.ddc.gateway.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.skyglass.ddc.testsupport.RepositoryFiles;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Every commit is scanned for secrets (ADR-165): the pre-commit hook scans the staged changes, the pre-merge check the
 * branch's own commits, and every ignored finding has its reason.
 */
class SecretScanArchitectureTest {
    // [utest -> dsn~secret-scan-of-every-commit~1]
    @Test
    void thePreCommitHookScansTheStagedChanges() throws IOException {
        assertThat(Files.readString(RepositoryFiles.resolve(".githooks/pre-commit")))
                .contains("gitleaks git --staged").contains("exit 1");
    }

    // [utest -> dsn~secret-scan-of-every-commit~1]
    @Test
    void thePreMergeCheckScansTheBranchsCommits() throws IOException {
        assertThat(Files.readString(RepositoryFiles.resolve("scripts/local-ci.sh")))
                .contains("run_step scan-secrets scan_secrets").contains("--log-opts=\"origin/main..HEAD\"");
    }

    // [utest -> dsn~secret-scan-of-every-commit~1]
    @Test
    void everyIgnoredFindingHasItsReason() throws IOException {
        assertThat(unexplained(Files.readAllLines(RepositoryFiles.resolve(".gitleaksignore")))).isEmpty();
    }

    // [utest -> dsn~secret-scan-of-every-commit~1]
    @Test
    void reportsAnIgnoredFindingWithoutAReason() {
        assertThat(unexplained(List.of("abc:file:rule:1", "", "# why", "def:file:rule:2")))
                .containsExactly("abc:file:rule:1");
    }

    /** @return the fingerprints that no comment above them explains, since the last blank line */
    static List<String> unexplained(final List<String> lines) {
        final List<String> problems = new ArrayList<>();
        boolean explained = false;
        for (final String line : lines) {
            if (line.isBlank()) {
                explained = false;
            } else if (line.startsWith("#")) {
                explained = true;
            } else if (!explained) {
                problems.add(line.strip());
            }
        }
        return problems;
    }
}
