package io.github.skyglass.ddc.database.spi;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;

import org.junit.jupiter.api.Test;

/** What a provider or an analyzer that adds nothing of its own offers. */
class SpiDefaultsTest {
    @Test
    void aProviderWithoutExtrasOffersNoServerAnalyzerDialectOrCatalog() {
        final DatabaseProvider provider = new DatabaseProvider() {
            @Override
            public String name() {
                return "plain";
            }

            @Override
            public Set<ProviderCapability> capabilities() {
                return Set.of();
            }

            @Override
            public ProviderSession open(final ProviderEndpoint endpoint, final LoginCredentials login) {
                throw new UnsupportedOperationException();
            }
        };
        assertThat(provider.sharesConnectionsBetweenTransactions()).isFalse();
        assertThat(provider.wireProtocolServer()).isEmpty();
        assertThat(provider.statementAnalyzer()).isEmpty();
        assertThat(provider.sqlDialect()).isEmpty();
        assertThat(provider.structureCatalog()).isEmpty();
    }

    @Test
    void anAnalyzerWithoutANestingLimitAnalyzesEveryStatement() {
        final StatementAnalysis analysis = new StatementAnalysis(StatementKind.WRITE, Set.of());
        final StatementAnalyzer analyzer = new StatementAnalyzer() {
            @Override
            public String name() {
                return "plain";
            }

            @Override
            public StatementAnalysis analyze(final String sql) {
                return analysis;
            }
        };
        assertThat(analyzer.analyze("UPDATE transfers.transfer SET amount = 1", 1)).isSameAs(analysis);
        assertThat(analysis.references()).isEqualTo(StructureReferences.none());
    }
}
