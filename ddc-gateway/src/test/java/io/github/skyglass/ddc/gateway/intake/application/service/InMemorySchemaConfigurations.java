package io.github.skyglass.ddc.gateway.intake.application.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import io.github.skyglass.ddc.gateway.intake.application.port.SchemaConfigurations;
import io.github.skyglass.ddc.gateway.intake.domain.SchemaConfiguration;
import io.github.skyglass.ddc.gateway.intake.domain.SchemaDeclaration;

/** The schemas' configurations of the use cases' unit tests, in memory, with the lookups they made. */
class InMemorySchemaConfigurations implements SchemaConfigurations {
    final Map<String, SchemaDeclaration> stored = new TreeMap<>();
    final List<Set<String>> lookedUp = new ArrayList<>();
    final List<String> audit = new ArrayList<>();

    InMemorySchemaConfigurations(final SchemaConfiguration... configurations) {
        for (final SchemaConfiguration configuration : configurations) {
            save(configuration, "dba");
        }
    }

    @Override
    public Map<String, SchemaConfiguration> find(final Set<String> schemas) {
        this.lookedUp.add(schemas);
        final Map<String, SchemaConfiguration> found = new HashMap<>();
        this.stored.forEach((schema, declaration) -> {
            if (schemas.contains(schema)) {
                found.put(schema, declaration.configuration());
            }
        });
        return found;
    }

    @Override
    public void save(final SchemaConfiguration configuration, final String changedBy) {
        this.stored.put(configuration.schema(), new SchemaDeclaration(configuration, changedBy, Instant.EPOCH));
    }

    @Override
    public boolean declare(final SchemaConfiguration configuration, final String declaredBy) {
        if (this.stored.containsKey(configuration.schema())) {
            return false;
        }
        save(configuration, declaredBy);
        this.audit.add(declaredBy + " declared " + configuration.schema());
        return true;
    }

    @Override
    public boolean end(final String schema, final String endedBy) {
        if (this.stored.remove(schema) == null) {
            return false;
        }
        this.audit.add(endedBy + " ended " + schema);
        return true;
    }

    @Override
    public List<SchemaDeclaration> all() {
        return List.copyOf(this.stored.values());
    }
}
