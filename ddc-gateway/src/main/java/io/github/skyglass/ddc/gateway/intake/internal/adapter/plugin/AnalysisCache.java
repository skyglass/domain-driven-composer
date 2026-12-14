package io.github.skyglass.ddc.gateway.intake.internal.adapter.plugin;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

import io.github.skyglass.ddc.database.spi.StatementAnalysis;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;

/**
 * The analyses of statement texts, kept by their exact text so that a text is parsed once (ADR-209): bounded, the least
 * recently used text dropped first, and a text longer than the limit parsed every time and never kept. An analysis
 * depends on the text alone, so the cache needs no invalidation, and each instance keeps its own (ADR-52).
 */
final class AnalysisCache {
    static final String CACHE = "ddc.intake.analysis.cache";
    static final String TIME = "ddc.intake.analysis.time";

    private final Map<String, StatementAnalysis> analyses;
    private final int maxStatementLength;
    private final Counter hits;
    private final Counter misses;
    private final Timer analysisTime;

    /**
     * @param size               the most texts kept
     * @param maxStatementLength the longest text kept
     * @param registry           the registry of the cache's hits and misses and of the analysis time
     */
    AnalysisCache(final int size, final int maxStatementLength, final MeterRegistry registry) {
        this.analyses = Collections.synchronizedMap(new LinkedHashMap<>(16, 0.75f, true) {
            private static final long serialVersionUID = 1L;

            @Override
            protected boolean removeEldestEntry(final Map.Entry<String, StatementAnalysis> eldest) {
                return size() > size;
            }
        });
        this.maxStatementLength = maxStatementLength;
        this.hits = Counter.builder(CACHE).tag("result", "hit").register(registry);
        this.misses = Counter.builder(CACHE).tag("result", "miss").register(registry);
        this.analysisTime = Timer.builder(TIME).register(registry);
    }

    /**
     * @param sql     a statement's text
     * @param analyze parses the text
     * @return the text's analysis, parsed only when no analysis of it is kept
     */
    // [impl -> dsn~bounded-statement-analysis~1]
    StatementAnalysis analysis(final String sql, final Supplier<StatementAnalysis> analyze) {
        return this.analysisTime.record(() -> {
            final boolean kept = sql.length() <= this.maxStatementLength;
            final StatementAnalysis cached = kept ? this.analyses.get(sql) : null;
            if (cached != null) {
                this.hits.increment();
                return cached;
            }
            this.misses.increment();
            final StatementAnalysis analysis = analyze.get();
            if (kept) {
                this.analyses.put(sql, analysis);
            }
            return analysis;
        });
    }

    /** @return how many texts are kept */
    int size() {
        return this.analyses.size();
    }
}
