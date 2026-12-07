package io.github.skyglass.ddc.gateway.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The build check of ADR-54's Sonar measures, {@code scripts/quality-ratchet.py}, seen passing and failing. */
class QualityRatchetScriptTest {
    private static final Path SCRIPT = Path.of("..", "scripts", "quality-ratchet.py");
    private static final List<Path> PYTHON = List.of(Path.of("/usr/bin/python3"), Path.of("/usr/local/bin/python3"));
    private static final String BASELINE = "{\"duplicated_lines_density\": 1.0, \"sqale_debt_ratio\": 0.4, "
            + "\"sqale_rating\": 1.0}";

    // [utest -> dsn~modularity-measured~1]
    @Test
    void aWorseMeasureFailsAndKeepsTheBaseline(@TempDir final Path folder) throws Exception {
        final Path baseline = folder.resolve("sonar-baseline.json");
        Files.writeString(baseline, BASELINE);
        final Result result = run(baseline, measures(1, 0.5, 1.0));
        assertThat(result.exitCode()).as(result.output()).isEqualTo(1);
        assertThat(result.output()).contains("sqale_debt_ratio: 0.400 -> 0.500");
        assertThat(Files.readString(baseline)).contains("0.4");
    }

    // [utest -> dsn~modularity-measured~1]
    @Test
    void anUnchangedMeasurePassesAndABetterOneWritesTheBaseline(@TempDir final Path folder) throws Exception {
        final Path baseline = folder.resolve("sonar-baseline.json");
        Files.writeString(baseline, BASELINE);
        final Result unchanged = run(baseline, measures(1, 0.4, 1.0));
        final Result better = run(baseline, measures(1, 0.3, 1.0));
        assertThat(unchanged.exitCode()).as(unchanged.output()).isZero();
        assertThat(better.exitCode()).as(better.output()).isEqualTo(1);
        assertThat(Files.readString(baseline)).contains("\"sqale_debt_ratio\": 0.3");
    }

    private static String measures(final double rating, final double debtRatio, final double duplication) {
        return "{\"component\": {\"measures\": [{\"metric\": \"sqale_rating\", \"value\": \"" + rating + "\"}, "
                + "{\"metric\": \"sqale_debt_ratio\", \"value\": \"" + debtRatio + "\"}, "
                + "{\"metric\": \"duplicated_lines_density\", \"value\": \"" + duplication + "\"}, "
                + "{\"metric\": \"ncloc\", \"value\": \"1000\"}]}}";
    }

    private static Result run(final Path baseline, final String measures) throws IOException, InterruptedException {
        final Path python = PYTHON.stream().filter(Files::isExecutable).findFirst()
                .orElseThrow(() -> new AssertionError("python3 is installed in one of " + PYTHON));
        final Process process = new ProcessBuilder(python.toString(), "-I", SCRIPT.toString(), baseline.toString())
                .redirectErrorStream(true).start();
        try (var input = process.getOutputStream()) {
            input.write(measures.getBytes(StandardCharsets.UTF_8));
        }
        final String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        return new Result(process.waitFor(), output);
    }

    private record Result(int exitCode, String output) {
    }
}
