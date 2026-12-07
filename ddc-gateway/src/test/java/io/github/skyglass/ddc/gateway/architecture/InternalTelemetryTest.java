package io.github.skyglass.ddc.gateway.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Every place that creates an internal environment turns off the usage reports of its tools (ADR-49). */
class InternalTelemetryTest {
    private static final Path ROOT = Path.of("..");

    // [utest -> dsn~no-telemetry~1]
    @ParameterizedTest
    @ValueSource(strings = { "scripts/local-ci.sh", "scripts/testcontainers-env.sh" })
    void everyScriptThatCreatesAnEnvironmentTurnsOffTestcontainersChecks(final String file) throws IOException {
        assertThat(Files.readString(ROOT.resolve(file))).as(file)
                .contains("export TESTCONTAINERS_CHECKS_DISABLE=true");
    }

    // [utest -> dsn~no-telemetry~1]
    @ParameterizedTest
    @ValueSource(strings = { ".github/workflows/daily-ci.yml" })
    void everyWorkflowTurnsOffTestcontainersChecks(final String file) throws IOException {
        assertThat(Files.readString(ROOT.resolve(file))).as(file).contains("TESTCONTAINERS_CHECKS_DISABLE: \"true\"");
    }
}
