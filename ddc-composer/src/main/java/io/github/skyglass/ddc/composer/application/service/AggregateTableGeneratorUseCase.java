package io.github.skyglass.ddc.composer.application.service;

import java.util.List;
import java.util.Objects;

import org.jmolecules.architecture.hexagonal.Application;

import io.github.skyglass.ddc.composer.application.port.MigrationWriter;
import io.github.skyglass.ddc.composer.domain.AggregateDescriptor;
import io.github.skyglass.ddc.composer.domain.DomainSchema;
import io.github.skyglass.ddc.composer.domain.FieldDescriptor;
import io.github.skyglass.ddc.database.spi.AggregateTables;
import io.github.skyglass.ddc.database.spi.Column;
import io.github.skyglass.ddc.database.spi.SqlDialect;
import io.github.skyglass.ddc.database.spi.ValueKind;

/**
 * Generates the migration of every aggregate's tables in the dialect of the chosen database plugin
 * ({@code uc~composition.aggregate-table-generator~1}): one file per aggregate, {@code V1_<n>__ddc_<aggregate>.sql},
 * numbered in the order of the aggregates' names, until the domain schema has versions.
 */
@Application
public final class AggregateTableGeneratorUseCase {
    private final SqlDialect dialect;
    private final MigrationWriter writer;

    /**
     * @param dialect the SQL of the chosen database plugin
     * @param writer  where the migrations are written
     */
    public AggregateTableGeneratorUseCase(final SqlDialect dialect, final MigrationWriter writer) {
        this.dialect = Objects.requireNonNull(dialect, "dialect");
        this.writer = Objects.requireNonNull(writer, "writer");
    }

    /** @param schema the compiled domain schema, its aggregates sorted by name */
    // [impl -> dsn~database-plugins-behind-spi~1]
    public void generate(final DomainSchema schema) {
        final List<AggregateDescriptor> aggregates = schema.aggregates();
        for (int index = 0; index < aggregates.size(); ++index) {
            final AggregateDescriptor aggregate = aggregates.get(index);
            this.writer.write("V1_" + (index + 1) + "__ddc_" + aggregate.name() + ".sql",
                    this.dialect.createTables(tables(aggregate)));
        }
    }

    private static AggregateTables tables(final AggregateDescriptor aggregate) {
        return new AggregateTables(aggregate.name(), column(aggregate.identity()),
                aggregate.fields().stream().map(AggregateTableGeneratorUseCase::column).toList());
    }

    private static Column column(final FieldDescriptor field) {
        return new Column(field.name(), ValueKind.valueOf(field.type().kind().name()), field.type().precision(),
                field.type().scale());
    }
}
