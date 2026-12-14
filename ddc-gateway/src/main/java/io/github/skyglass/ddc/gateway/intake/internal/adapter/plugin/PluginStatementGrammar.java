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

/**
 * The grammar of the database plugin named by {@code ddc.gateway.database}, found with {@link ServiceLoader}
 * (ADR-56, ADR-178).
 */
@SecondaryAdapter
@Component
class PluginStatementGrammar implements StatementGrammar {
    private final StatementAnalyzer analyzer;

    @Autowired
    PluginStatementGrammar(@Value("${ddc.gateway.database}") final String database) {
        this(database, ServiceLoader.load(StatementAnalyzer.class));
    }

    PluginStatementGrammar(final String database, final Iterable<StatementAnalyzer> analyzers) {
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
        return this.analyzer.analyze(sql);
    }
}
