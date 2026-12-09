package io.github.skyglass.ddc.composer.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import io.github.skyglass.ddc.composer.domain.AggregateDescriptor;
import io.github.skyglass.ddc.composer.domain.DomainSchema;
import io.github.skyglass.ddc.composer.domain.DomainType;
import io.github.skyglass.ddc.composer.domain.DomainType.Kind;
import io.github.skyglass.ddc.composer.domain.FieldDescriptor;
import io.github.skyglass.ddc.database.spi.AggregateTables;
import io.github.skyglass.ddc.database.spi.Column;
import io.github.skyglass.ddc.database.spi.SqlDialect;
import io.github.skyglass.ddc.database.spi.ValueKind;

class AggregateTableGeneratorUseCaseTest {
    private final Map<String, String> written = new LinkedHashMap<>();
    private final List<AggregateTables> asked = new java.util.ArrayList<>();

    private final SqlDialect dialect = new SqlDialect() {
        @Override
        public String name() {
            return "test";
        }

        @Override
        public String createTables(final AggregateTables tables) {
            AggregateTableGeneratorUseCaseTest.this.asked.add(tables);
            return "-- " + tables.aggregate();
        }
    };

    // [utest -> dsn~database-plugins-behind-spi~1]
    @Test
    void writesOneMigrationPerAggregateNumberedByName() {
        new AggregateTableGeneratorUseCase(this.dialect, this.written::put)
                .generate(new DomainSchema(List.of(aggregate("transfer"), aggregate("account")), List.of()));

        assertThat(this.written).containsExactly(Map.entry("V1_1__ddc_account.sql", "-- account"),
                Map.entry("V1_2__ddc_transfer.sql", "-- transfer"));
    }

    @Test
    void handsTheDialectEveryColumnInNoDatabasesTerms() {
        new AggregateTableGeneratorUseCase(this.dialect, this.written::put)
                .generate(new DomainSchema(List.of(aggregate("account")), List.of()));

        assertThat(this.asked).singleElement().isEqualTo(new AggregateTables("account",
                new Column("accountId", ValueKind.TEXT, 0, 0), List.of(new Column("balance", ValueKind.DECIMAL, 12, 2))));
    }

    private static AggregateDescriptor aggregate(final String name) {
        return new AggregateDescriptor(name, new FieldDescriptor(name + "Id", new DomainType(Kind.TEXT, 0, 0), true),
                List.of(new FieldDescriptor("balance", new DomainType(Kind.DECIMAL, 12, 2), false)));
    }
}
