package io.github.skyglass.ddc.gateway.operations.internal.adapter.raft;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.skyglass.ddc.testsupport.TestCertificateAuthority;

/**
 * How many entries and bytes a second the instance group commits on three peers with mutual TLS, in one JVM, for the
 * metadata entries of ADR-204: from the reference to one intake object up to the 64 KiB limit, with 1 to 128 proposals
 * in flight (doc/experiments/instance-group-throughput.md). It runs only on demand, and
 * its results, with the machine's load average at the start and the end, go to
 * {@code target/instance-group-benchmark/results.md}.
 */
@Tag("Benchmark")
class InstanceGroupThroughputBenchmarkTest {
    private static final Path OUTPUT = Path.of("target", "instance-group-benchmark");
    private static final int[] ENTRY_BYTES = { 256, 4 << 10, 16 << 10, 64 << 10 };
    private static final int[] IN_FLIGHT = { 1, 16, 128 };
    private static final Duration WARM_UP = Duration.ofSeconds(3);
    private static final Duration MEASURED = Duration.ofSeconds(10);
    private static final AtomicLong KEYS = new AtomicLong();

    @Test
    void measuresTheGroupsThroughput(@TempDir final Path directory) throws Exception {
        final StringBuilder report = new StringBuilder("""
                # Instance group throughput: three peers, mutual TLS, one JVM

                Proposals from a follower, forwarded to the leader; each completes once a majority stored it.
                """).append(loadAverage("start")).append("""

                | Entry | In flight | entries/s | MiB/s | p50 ms | p99 ms |
                |---|---|---|---|---|---|
                """);
        try (InstanceGroupPeers peers = InstanceGroupPeers.of(directory, 3, TestCertificateAuthority.instances())) {
            peers.startAll();
            final String leader = peers.awaitLeader(Duration.ofSeconds(10)).orElseThrow();
            final String follower = peers.ids().stream().filter(id -> !id.equals(leader)).findFirst().orElseThrow();
            for (final int size : ENTRY_BYTES) {
                for (final int inFlight : IN_FLIGHT) {
                    run(peers, follower, size, inFlight, WARM_UP);
                    final Result result = run(peers, follower, size, inFlight, MEASURED);
                    report.append(String.format(Locale.ROOT, "| %s | %d | %.0f | %.1f | %.2f | %.2f |%n",
                            size >= 1024 ? (size >> 10) + " KiB" : size + " B", inFlight, result.perSecond(),
                            result.perSecond() * size / (1024.0 * 1024.0), result.percentile(50),
                            result.percentile(99)));
                }
            }
        }
        report.append('\n').append(loadAverage("end"));
        Files.createDirectories(OUTPUT);
        Files.writeString(OUTPUT.resolve("results.md"), report);
        assertThat(report).contains("KiB");
    }

    // Benchmarks share the machine with other work; the load average says how busy it was.
    private static String loadAverage(final String when) {
        return String.format(Locale.ROOT, "%nLoad average at the %s: %.2f on %d processors.%n", when,
                ManagementFactory.getOperatingSystemMXBean().getSystemLoadAverage(),
                Runtime.getRuntime().availableProcessors());
    }

    private static Result run(final InstanceGroupPeers peers, final String proposer, final int size,
            final int inFlight, final Duration duration) throws InterruptedException {
        final byte[] metadata = new byte[size];
        Arrays.fill(metadata, (byte) 'm');
        final Semaphore slots = new Semaphore(inFlight);
        final List<Double> millis = new ArrayList<>();
        final long start = System.nanoTime();
        final long end = start + duration.toNanos();
        final List<CompletableFuture<?>> pending = new ArrayList<>();
        while (System.nanoTime() < end) {
            slots.acquire();
            final long sent = System.nanoTime();
            pending.add(peers.propose(proposer, "bench-" + KEYS.incrementAndGet(), metadata).whenComplete((done, failure) -> {
                synchronized (millis) {
                    millis.add((System.nanoTime() - sent) / 1e6);
                }
                slots.release();
            }));
        }
        pending.forEach(CompletableFuture::join);
        final double seconds = (System.nanoTime() - start) / 1e9;
        final double[] sorted = millis.stream().mapToDouble(Double::doubleValue).sorted().toArray();
        return new Result(sorted.length / seconds, sorted);
    }

    private record Result(double perSecond, double[] sorted) {
        double percentile(final int percent) {
            return this.sorted[Math.min(this.sorted.length - 1, (int) Math.ceil(percent / 100.0 * this.sorted.length) - 1)];
        }
    }
}
