package io.github.skyglass.ddc.composer.internal.adapter.processor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.skyglass.ddc.composer.domain.DomainRuleViolation;
import io.github.skyglass.ddc.database.spi.AggregateTables;
import io.github.skyglass.ddc.database.spi.SqlDialect;

class DatabasePluginsTest {
    @Test
    void findsThePostgresqlPluginOnTheProcessorPath() {
        assertThat(DatabasePlugins.on(getClass().getClassLoader()).chosen("postgresql").name())
                .isEqualTo("postgresql");
    }

    // [utest -> dsn~database-plugins-behind-spi~1]
    @Test
    void refusesAnUnknownPluginAndListsTheAvailableOnes() {
        final DatabasePlugins plugins = new DatabasePlugins(List.of(dialect("postgresql"), dialect("iceberg")));

        assertThatThrownBy(() -> plugins.chosen("oracle")).isInstanceOf(DomainRuleViolation.class)
                .hasMessageStartingWith("E-COMP-7: ").hasMessageContaining("'oracle'")
                .hasMessageContaining("available: iceberg, postgresql").hasMessageContaining("-Addc.database=<name>");
    }

    @Test
    void refusesABuildWithoutAnyPlugin() {
        final DatabasePlugins none = new DatabasePlugins(List.of());

        assertThatThrownBy(() -> none.chosen(null)).isInstanceOf(DomainRuleViolation.class)
                .hasMessageContaining("available: none");
    }

    private static SqlDialect dialect(final String name) {
        return new SqlDialect() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public String createTables(final AggregateTables tables) {
                return "";
            }
        };
    }
}
