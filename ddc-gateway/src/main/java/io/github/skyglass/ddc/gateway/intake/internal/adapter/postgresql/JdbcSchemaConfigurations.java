package io.github.skyglass.ddc.gateway.intake.internal.adapter.postgresql;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.jmolecules.architecture.hexagonal.SecondaryAdapter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import io.github.skyglass.ddc.gateway.intake.application.port.SchemaConfigurations;
import io.github.skyglass.ddc.gateway.intake.domain.SchemaConfiguration;
import io.github.skyglass.ddc.gateway.intake.domain.SchemaDeclaration;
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

    private static final String DECLARE = """
            WITH declared AS (
                INSERT INTO ddc.ddc_gateway_schema (schema_name, mode, reference, declared_by, declared_at)
                VALUES (:schema, :mode, :reference, :declaredBy, now())
                ON CONFLICT (schema_name) DO NOTHING
                RETURNING schema_name
            )
            INSERT INTO ddc.ddc_gateway_schema_audit
                (schema_name, changed_by, changed_at, mode_before, reference_before, mode_after, reference_after)
            SELECT schema_name, :declaredBy, now(), NULL, NULL, :mode, :reference FROM declared
            """;
    private static final String END = """
            WITH ended AS (
                DELETE FROM ddc.ddc_gateway_schema WHERE schema_name = :schema RETURNING schema_name, mode, reference
            )
            INSERT INTO ddc.ddc_gateway_schema_audit
                (schema_name, changed_by, changed_at, mode_before, reference_before, mode_after, reference_after)
            SELECT schema_name, :endedBy, now(), mode, reference, NULL, NULL FROM ended
            """;

    private static final String SCHEMA = "schema";
    private static final String MODE = "mode";
    private static final String REFERENCE = "reference";

    private final JdbcClient jdbc;
    private final SchemaConfigurationSnapshot snapshot;

    /**
     * @param jdbc            the configuration database
     * @param refreshInterval how long routing uses one read of every schema's configuration
     */
    JdbcSchemaConfigurations(final JdbcClient jdbc,
            @Value("${ddc.gateway.schema-configurations.refresh-interval:5s}") final Duration refreshInterval) {
        this.jdbc = jdbc;
        this.snapshot = new SchemaConfigurationSnapshot(this::readAll, refreshInterval, System::nanoTime);
    }

    @Override
    public Map<String, SchemaConfiguration> find(final Set<String> schemas) {
        return this.snapshot.find(schemas);
    }

    private Map<String, SchemaConfiguration> readAll() {
        return this.jdbc.sql("SELECT schema_name, mode, reference FROM ddc.ddc_gateway_schema")
                .query((row, number) -> new SchemaConfiguration(row.getString("schema_name"),
                        SchemaMode.valueOf(row.getString(MODE)), row.getString(REFERENCE)))
                .list().stream().collect(Collectors.toMap(SchemaConfiguration::schema, Function.identity()));
    }

    @Override
    public void save(final SchemaConfiguration configuration, final String changedBy) {
        try {
            this.jdbc.sql(SAVE).param(SCHEMA, configuration.schema()).param(MODE, configuration.mode().name())
                    .param(REFERENCE, configuration.reference()).param("changedBy", changedBy).update();
        } finally {
            this.snapshot.changed();
        }
    }

    @Override
    public boolean declare(final SchemaConfiguration configuration, final String declaredBy) {
        try {
            return this.jdbc.sql(DECLARE).param(SCHEMA, configuration.schema())
                    .param(MODE, configuration.mode().name()).param(REFERENCE, configuration.reference())
                    .param("declaredBy", declaredBy).update() == 1;
        } finally {
            this.snapshot.changed();
        }
    }

    @Override
    public boolean end(final String schema, final String endedBy) {
        try {
            return this.jdbc.sql(END).param(SCHEMA, schema).param("endedBy", endedBy).update() == 1;
        } finally {
            this.snapshot.changed();
        }
    }

    @Override
    public List<SchemaDeclaration> all() {
        return this.jdbc.sql("SELECT schema_name, mode, reference, declared_by, declared_at FROM ddc.ddc_gateway_schema "
                + "ORDER BY schema_name")
                .query((row, number) -> new SchemaDeclaration(new SchemaConfiguration(row.getString("schema_name"),
                        SchemaMode.valueOf(row.getString(MODE)), row.getString(REFERENCE)),
                        row.getString("declared_by"), row.getTimestamp("declared_at").toInstant()))
                .list();
    }
}
