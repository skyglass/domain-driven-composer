package io.github.skyglass.ddc.gateway.intake.internal.adapter.plugin;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.results.RunResult;
import org.openjdk.jmh.runner.Runner;
import org.openjdk.jmh.runner.options.OptionsBuilder;
import org.openjdk.jmh.runner.options.TimeValue;

import io.github.skyglass.ddc.database.spi.StatementAnalysis;

/**
 * The time budget of the statement analysis (ADR-209): p99 under 1 ms for a text the cache keeps, and under 5 ms for a
 * new 10 KB statement, which is longer than the cache keeps and so is parsed every time. It runs only on demand; its
 * results, with the machine's load average at the start and the end, go to
 * {@code target/statement-analysis-benchmark/results.md}.
 */
@Tag("Benchmark")
@State(Scope.Benchmark)
@BenchmarkMode(Mode.SampleTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
public class StatementAnalysisBenchmarkTest {
    private static final Path OUTPUT = Path.of("target", "statement-analysis-benchmark");
    private static final double CACHED_BUDGET_MICROS = 1_000;
    private static final double NEW_BUDGET_MICROS = 5_000;

    private PluginStatementGrammar grammar;
    private String cached;
    private String large;
    private long round;

    @Setup
    public void theGatewaysGrammar() {
        this.grammar = new PluginStatementGrammar("postgresql");
        this.cached = "UPDATE transfers.transfer SET amount = amount * 1.01 WHERE id = 7 AND amount > 10";
        this.grammar.analyze(this.cached);
        this.large = tenKilobyteInsert();
    }

    @Benchmark
    public StatementAnalysis aCachedText() {
        return this.grammar.analyze(this.cached);
    }

    @Benchmark
    public StatementAnalysis aNewTenKilobyteStatement() {
        return this.grammar.analyze(this.large + "--" + this.round++);
    }

    // [utest -> dsn~bounded-statement-analysis~1]
    @Test
    void staysWithinItsTimeBudget() throws Exception {
        final StringBuilder report = new StringBuilder("# Statement analysis: the gateway's grammar with its cache\n")
                .append(loadAverage("start")).append("""

                        | Benchmark | p50 µs | p99 µs | p99.9 µs | Budget µs |
                        |---|---|---|---|---|
                        """);
        double cachedP99 = Double.NaN;
        double newP99 = Double.NaN;
        for (final RunResult result : new Runner(new OptionsBuilder().include(getClass().getName() + "\\.a")
                .forks(1).warmupIterations(3).warmupTime(TimeValue.seconds(2)).measurementIterations(5)
                .measurementTime(TimeValue.seconds(2)).build()).run()) {
            final String name = result.getParams().getBenchmark().substring(getClass().getName().length() + 1);
            final var statistics = result.getPrimaryResult().getStatistics();
            final double budget = name.equals("aCachedText") ? CACHED_BUDGET_MICROS : NEW_BUDGET_MICROS;
            report.append(String.format(Locale.ROOT, "| %s | %.1f | %.1f | %.1f | %.0f |%n", name,
                    statistics.getPercentile(50), statistics.getPercentile(99), statistics.getPercentile(99.9),
                    budget));
            if (name.equals("aCachedText")) {
                cachedP99 = statistics.getPercentile(99);
            } else {
                newP99 = statistics.getPercentile(99);
            }
        }
        report.append(loadAverage("end"));
        Files.createDirectories(OUTPUT);
        Files.writeString(OUTPUT.resolve("results.md"), report);
        assertThat(cachedP99).as(report.toString()).isLessThan(CACHED_BUDGET_MICROS);
        assertThat(newP99).as(report.toString()).isLessThan(NEW_BUDGET_MICROS);
    }

    private static String tenKilobyteInsert() {
        final StringBuilder sql = new StringBuilder("INSERT INTO transfers.transfer (id, amount, note) VALUES ");
        for (int row = 0; sql.length() < 10 * 1024; row++) {
            sql.append(row == 0 ? "" : ", ").append('(').append(row).append(", ").append(row * 3).append(".50, 'note ")
                    .append(row).append("')");
        }
        return sql.toString();
    }

    // Benchmarks share the machine with other work; the load average says how busy it was.
    private static String loadAverage(final String when) {
        return String.format(Locale.ROOT, "%nLoad average at the %s: %.2f on %d processors.%n", when,
                ManagementFactory.getOperatingSystemMXBean().getSystemLoadAverage(),
                Runtime.getRuntime().availableProcessors());
    }
}
