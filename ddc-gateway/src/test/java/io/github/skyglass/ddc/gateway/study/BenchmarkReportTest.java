package io.github.skyglass.ddc.gateway.study;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class BenchmarkReportTest {
    // [utest -> dsn~benchmark-a-client-against-its-direct-baseline~1]
    @Test
    void findsWhatIsBeyondTheThresholdAgainstTheDirectBaseline() {
        final Map<String, Map<String, List<Double>>> results = new LinkedHashMap<>();
        results.put("java-direct", new java.util.HashMap<>(Map.of("read.p50", List.of(1.0, 1.2, 0.8),
                "transactions-per-second", List.of(1000.0, 1000.0, 1000.0), "large-result.ms",
                List.of(100.0, 100.0, 100.0), "gateway.cpu-cores", List.of(0.0, 0.0, 0.0))));
        results.put("java-gateway-postgresql", Map.of("read.p50", List.of(2.9, 3.0, 3.1), "transactions-per-second",
                List.of(700.0, 710.0, 720.0), "large-result.ms", List.of(140.0, 140.0, 140.0),
                "gateway.cpu-cores", List.of(0.5, 0.5, 0.5)));
        results.put("java-ddc-jdbc", Map.of("read.p50", List.of(3.5, 3.5, 3.5), "transactions-per-second",
                List.of(600.0, 600.0, 600.0), "batch-rows-per-second", List.of(600.0, 600.0, 600.0),
                "large-result.ms", List.of(150.0, 150.0, 150.0)));
        results.get("java-direct").put("batch-rows-per-second", List.of(1000.0, 1000.0, 1000.0));
        assertThat(BenchmarkReport.findings(results)).containsExactlyInAnyOrder(
                "`java-ddc-jdbc` read.p50: 3.50 ms against 1.00 ms of `java-direct` (+2.50 ms)",
                "`java-ddc-jdbc` batch-rows-per-second: 600 against 1000 of `java-direct` (60%)",
                "`java-ddc-jdbc` large-result.ms: 150 ms against 100 ms of `java-direct` (67% of its speed)");
    }

    @Test
    void reportsTheMedianAndRangeOfEveryPathAndSaysWhenNothingIsFound() {
        final Map<String, Map<String, List<Double>>> results = new LinkedHashMap<>();
        results.put("java-direct", Map.of("read.p50", List.of(1.0, 3.0)));
        results.put("pgx-direct", Map.of("read.p50", List.of(250.0, 150.0, 200.0)));
        final String report = BenchmarkReport.markdown(results, "default", new RewindBankBenchmarkData(10, 100, "x"),
                BenchmarkWorkload.Counts.of(100), 3, Duration.ofSeconds(75), List.of("Java 25"));
        assertThat(report).contains("10 accounts, 100 transfers", "1 min 15 s", "* Java 25",
                "| read.p50 | 2.00 (1.00–3.00) | 200 (150–250) |", "None: every path");
        assertThat(BenchmarkWorkload.percentile(new double[] { 5, 1, 4, 2, 3 }, 50)).isEqualTo(3);
        assertThat(BenchmarkWorkload.percentile(new double[] { 5, 1, 4, 2, 3 }, 99)).isEqualTo(5);
    }
}
