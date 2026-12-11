package io.github.skyglass.ddc.gateway.study;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The benchmark's results as Markdown (ADR-193): per metric and path the median of the repeats with their range, and
 * the findings, where a path through the gateway adds more than 2 ms to its direct baseline's median latency, or
 * reaches less than 70% of its throughput. Transactions per second on one connection are reported, not judged: one after
 * another, they follow from the latency, and the throughput of parallel connections is measured by
 * {@code measure-the-gateways-throughput-against-direct-connections}.
 */
final class BenchmarkReport {
    static final double LATENCY_LIMIT_MS = 2.0;
    static final double THROUGHPUT_LIMIT = 0.7;
    private static final String SERIAL = "transactions-per-second";
    private static final Map<String, String> BASELINES = Map.of("java-gateway-postgresql", "java-direct",
            "java-ddc-jdbc", "java-direct", "psycopg-gateway", "psycopg-direct", "pgx-gateway", "pgx-direct");

    private BenchmarkReport() {
    }

    /**
     * @param results     per path, per metric, one value per repeat
     * @param volume      the data's volume
     * @param data        the data
     * @param counts      the work of one repeat
     * @param repeats     the repeats
     * @param duration    how long the whole run took
     * @param environment the versions, hardware, and settings of the run
     * @return the report
     */
    static String markdown(final Map<String, Map<String, List<Double>>> results, final String volume,
            final RewindBankBenchmarkData data, final BenchmarkWorkload.Counts counts, final int repeats,
            final Duration duration, final List<String> environment) {
        final StringBuilder text = new StringBuilder("## Run\n\n");
        text.append("* Volume `").append(volume).append("`: ").append(data.accounts()).append(" accounts, ")
                .append(data.transfers()).append(" transfers.\n");
        text.append("* One repeat: ").append(counts.reads()).append(" reads, ").append(counts.writes())
                .append(" writes, ").append(counts.transactions()).append(" transactions, ").append(counts.batches())
                .append(" batches of ").append(counts.batchSize()).append(" rows, a large result of ")
                .append(counts.largeRows()).append(" rows in chunks of ").append(BenchmarkWorkload.FETCH_SIZE)
                .append("; a warm-up of a quarter of it first, then ").append(repeats).append(" repeats.\n");
        text.append("* The run took ").append(duration.toMinutes()).append(" min ").append(duration.toSecondsPart())
                .append(" s.\n");
        environment.forEach(line -> text.append("* ").append(line).append('\n'));
        text.append("\n## Results\n\nMedian of the repeats, with their range; latencies in ms.\n\n| Metric |");
        final List<String> paths = new ArrayList<>(results.keySet());
        paths.forEach(path -> text.append(' ').append(path).append(" |"));
        text.append("\n|---|").append("---|".repeat(paths.size())).append('\n');
        for (final String metric : results.values().iterator().next().keySet()) {
            text.append("| ").append(metric).append(" |");
            for (final String path : paths) {
                final List<Double> values = results.get(path).get(metric);
                text.append(' ').append(values == null ? "" : summary(values)).append(" |");
            }
            text.append('\n');
        }
        text.append("\n## Findings\n\n");
        final List<String> findings = findings(results);
        if (findings.isEmpty()) {
            text.append("None: every path through the gateway stays within 2 ms of its baseline's median latency and "
                    + "at 70% or more of its throughput.\n");
        }
        findings.forEach(finding -> text.append("* ").append(finding).append('\n'));
        return text.toString();
    }

    /**
     * @param results per path, per metric, one value per repeat
     * @return every metric of a path through the gateway beyond ADR-193's threshold against its baseline
     */
    static List<String> findings(final Map<String, Map<String, List<Double>>> results) {
        final List<String> findings = new ArrayList<>();
        BASELINES.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(pair -> {
            final Map<String, List<Double>> path = results.get(pair.getKey());
            final Map<String, List<Double>> baseline = results.get(pair.getValue());
            if (path == null || baseline == null) {
                return;
            }
            path.forEach((metric, values) -> {
                final List<Double> base = baseline.get(metric);
                if (base == null || metric.startsWith("gateway.") || SERIAL.equals(metric)) {
                    return;
                }
                final double measured = median(values);
                final double reference = median(base);
                if (metric.endsWith(".p50") && measured - reference > LATENCY_LIMIT_MS) {
                    findings.add(String.format(Locale.ROOT, "`%s` %s: %.2f ms against %.2f ms of `%s` (+%.2f ms)",
                            pair.getKey(), metric, measured, reference, pair.getValue(), measured - reference));
                } else if (metric.endsWith("-per-second") && measured < THROUGHPUT_LIMIT * reference) {
                    findings.add(String.format(Locale.ROOT, "`%s` %s: %.0f against %.0f of `%s` (%.0f%%)",
                            pair.getKey(), metric, measured, reference, pair.getValue(), 100 * measured / reference));
                } else if (metric.endsWith(".ms") && reference < THROUGHPUT_LIMIT * measured) {
                    findings.add(String.format(Locale.ROOT, "`%s` %s: %.0f ms against %.0f ms of `%s` (%.0f%% of its "
                            + "speed)", pair.getKey(), metric, measured, reference, pair.getValue(),
                            100 * reference / measured));
                }
            });
        });
        return findings;
    }

    static double median(final Collection<Double> values) {
        final List<Double> sorted = values.stream().sorted().toList();
        final int middle = sorted.size() / 2;
        return sorted.size() % 2 == 1 ? sorted.get(middle) : (sorted.get(middle - 1) + sorted.get(middle)) / 2;
    }

    private static String summary(final List<Double> values) {
        final double min = values.stream().mapToDouble(Double::doubleValue).min().orElseThrow();
        final double max = values.stream().mapToDouble(Double::doubleValue).max().orElseThrow();
        return format(median(values)) + " (" + format(min) + "–" + format(max) + ")";
    }

    private static String format(final double value) {
        return String.format(Locale.ROOT, value >= 100 ? "%.0f" : "%.2f", value);
    }
}
