package io.github.skyglass.ddc.gateway.intake.internal.adapter.plugin;

import java.util.ServiceLoader;

import org.jmolecules.architecture.hexagonal.SecondaryAdapter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import io.github.skyglass.ddc.database.spi.StatementAnalysis;
import io.github.skyglass.ddc.database.spi.StatementAnalyzer;
import io.github.skyglass.ddc.errors.ErrorMessage;
import io.github.skyglass.ddc.gateway.intake.application.port.StatementGrammar;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

/**
 * The grammar of the database plugin named by {@code ddc.gateway.database}, found with {@link ServiceLoader}
 * (ADR-56, ADR-178).
 */
@SecondaryAdapter
@Component
class PluginStatementGrammar implements StatementGrammar {
    /** The deepest nesting the parser takes on the default stack, measured, with a margin (ADR-207). */
    static final int DEFAULT_MAX_DEPTH = 200;
    static final int DEFAULT_CACHE_SIZE = 10_000;
    static final int DEFAULT_MAX_CACHED_LENGTH = 4096;

    private final StatementAnalyzer analyzer;
    private final int maxDepth;
    private final AnalysisCache cache;

    @Autowired
    PluginStatementGrammar(@Value("${ddc.gateway.database}") final String database,
            @Value("${ddc.gateway.intake.max-expression-depth:" + DEFAULT_MAX_DEPTH + "}") final int maxDepth,
            @Value("${ddc.gateway.intake.analysis-cache-size:" + DEFAULT_CACHE_SIZE + "}") final int cacheSize,
            @Value("${ddc.gateway.intake.analysis-cache-max-statement-length:" + DEFAULT_MAX_CACHED_LENGTH + "}")
            final int maxCachedLength, final MeterRegistry registry) {
        this(database, ServiceLoader.load(StatementAnalyzer.class), maxDepth,
                new AnalysisCache(cacheSize, maxCachedLength, registry));
    }

    PluginStatementGrammar(final String database) {
        this(database, ServiceLoader.load(StatementAnalyzer.class), DEFAULT_MAX_DEPTH,
                new AnalysisCache(DEFAULT_CACHE_SIZE, DEFAULT_MAX_CACHED_LENGTH, new SimpleMeterRegistry()));
    }

    PluginStatementGrammar(final String database, final Iterable<StatementAnalyzer> analyzers, final int maxDepth,
            final AnalysisCache cache) {
        this.maxDepth = maxDepth;
        this.cache = cache;
        StatementAnalyzer found = null;
        for (final StatementAnalyzer candidate : analyzers) {
            if (candidate.name().equals(database)) {
                found = candidate;
            }
        }
        if (found == null) {
            throw new IllegalStateException(ErrorMessage.error("E-DDC-22")
                    .message("No database plugin {{database}} with a statement grammar is on the class path.", database)
                    .mitigation("Set {{property}} to the name of an installed database plugin, such as {{example}}.",
                            "ddc.gateway.database", "postgresql")
                    .toString());
        }
        this.analyzer = found;
    }

    @Override
    public StatementAnalysis analyze(final String sql) {
        return this.cache.analysis(sql, () -> this.analyzer.analyze(sql, this.maxDepth));
    }
}
