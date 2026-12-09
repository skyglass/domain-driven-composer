package io.github.skyglass.ddc.gateway.intake.internal.adapter.postgresql;

import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.jmolecules.architecture.hexagonal.SecondaryAdapter;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import io.github.skyglass.ddc.gateway.intake.application.port.SchemaConfigurations;
import io.github.skyglass.ddc.gateway.intake.domain.SchemaConfiguration;
import io.github.skyglass.ddc.gateway.intake.domain.SchemaMode;

/**
 * The schema configurations in the table {@code ddc_gateway_schema} of the configuration database, with every change
 * in {@code ddc_gateway_schema_audit}; plain tables until phase 3 moves them onto the schema-declaration aggregate
 * (ADR-77, ADR-173).
 */
@SecondaryAdapter
@Component
class JdbcSchemaConfigurations implements SchemaConfigurations {
    private static final String SAVE = """
            WITH before AS (
                SELECT mode, reference FROM ddc.ddc_gateway_schema WHERE schema_name = :schema FOR UPDATE
            ), saved AS (
                INSERT INTO ddc.ddc_gateway_schema (schema_name, mode, reference, declared_by, declared_at)
                VALUES (:schema, :mode, :reference, :changedBy, now())
                ON CONFLICT (schema_name) DO UPDATE SET mode = excluded.mode, reference = excluded.reference,
                    declared_by = excluded.declared_by, declared_at = excluded.declared_at
            )
            INSERT INTO ddc.ddc_gateway_schema_audit
                (schema_name, changed_by, changed_at, mode_before, reference_before, mode_after, reference_after)
            SELECT :schema, :changedBy, now(), (SELECT mode FROM before), (SELECT reference FROM before), :mode,
                :reference
            """;

    private final JdbcClient jdbc;

    JdbcSchemaConfigurations(final JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Map<String, SchemaConfiguration> find(final Set<String> schemas) {
        return this.jdbc.sql("SELECT schema_name, mode, reference FROM ddc.ddc_gateway_schema WHERE schema_name IN (:schemas)")
                .param("schemas", schemas)
                .query((row, number) -> new SchemaConfiguration(row.getString("schema_name"),
                        SchemaMode.valueOf(row.getString("mode")), row.getString("reference")))
                .list().stream().collect(Collectors.toMap(SchemaConfiguration::schema, Function.identity()));
    }

    @Override
    public void save(final SchemaConfiguration configuration, final String changedBy) {
        this.jdbc.sql(SAVE).param("schema", configuration.schema()).param("mode", configuration.mode().name())
                .param("reference", configuration.reference()).param("changedBy", changedBy).update();
    }
}
