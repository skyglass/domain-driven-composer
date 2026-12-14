package io.github.skyglass.ddc.gateway.intake.internal.adapter.plugin;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import io.github.skyglass.ddc.database.spi.StatementAnalysis;
import io.github.skyglass.ddc.database.spi.StatementKind;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

class AnalysisCacheTest {
    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final AtomicInteger parses = new AtomicInteger();
    private final Supplier<StatementAnalysis> parse = () -> {
        this.parses.incrementAndGet();
        return new StatementAnalysis(StatementKind.WRITE, Set.of());
    };

    // [utest -> dsn~bounded-statement-analysis~1]
    @Test
    void parsesATextOnceAndCountsHitsMissesAndTime() {
        final AnalysisCache cache = new AnalysisCache(10, 100, this.registry);
        final StatementAnalysis first = cache.analysis("DELETE FROM t", this.parse);
        assertThat(cache.analysis("DELETE FROM t", this.parse)).isSameAs(first);
        assertThat(this.parses).hasValue(1);
        assertThat(this.registry.counter(AnalysisCache.CACHE, "result", "hit").count()).isEqualTo(1);
        assertThat(this.registry.counter(AnalysisCache.CACHE, "result", "miss").count()).isEqualTo(1);
        assertThat(this.registry.timer(AnalysisCache.TIME).count()).isEqualTo(2);
    }

    // [utest -> dsn~bounded-statement-analysis~1]
    @Test
    void keepsAtMostItsSizeAndDropsTheLeastRecentlyUsedText() {
        final AnalysisCache cache = new AnalysisCache(2, 100, this.registry);
        cache.analysis("a", this.parse);
        cache.analysis("b", this.parse);
        cache.analysis("a", this.parse);
        cache.analysis("c", this.parse);
        assertThat(cache.size()).isEqualTo(2);
        cache.analysis("a", this.parse);
        assertThat(this.parses).hasValue(3);
        cache.analysis("b", this.parse);
        assertThat(this.parses).hasValue(4);
    }

    // [utest -> dsn~bounded-statement-analysis~1]
    @Test
    void neverKeepsATextLongerThanTheLimit() {
        final AnalysisCache cache = new AnalysisCache(10, 5, this.registry);
        cache.analysis("DELETE FROM t", this.parse);
        cache.analysis("DELETE FROM t", this.parse);
        assertThat(this.parses).hasValue(2);
        assertThat(cache.size()).isZero();
    }

    @Test
    void servesManyConcurrentRequestsWithoutLosingTheBound() {
        final AnalysisCache cache = new AnalysisCache(50, 100, this.registry);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            IntStream.range(0, 400).forEach(request -> executor.submit(() -> cache.analysis("SELECT " + request % 80,
                    this.parse)));
        }
        assertThat(cache.size()).isLessThanOrEqualTo(50);
        assertThat(this.registry.counter(AnalysisCache.CACHE, "result", "hit").count()
                + this.registry.counter(AnalysisCache.CACHE, "result", "miss").count()).isEqualTo(400);
    }
}
