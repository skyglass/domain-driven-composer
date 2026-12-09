package io.github.skyglass.ddc.composer.internal.adapter.processor;

import java.util.List;
import java.util.ServiceLoader;

import io.github.skyglass.ddc.composer.domain.DomainRuleViolation;
import io.github.skyglass.ddc.database.spi.SqlDialect;
import io.github.skyglass.ddc.errors.ErrorMessage;

/** The database plugins on the annotation processor path, found with {@link ServiceLoader} (ADR-56). */
final class DatabasePlugins {
    /** The processor option that chooses a plugin by its name. */
    static final String OPTION = "ddc.database";

    private final List<SqlDialect> dialects;

    /** @param dialects the dialects of the plugins found */
    DatabasePlugins(final List<SqlDialect> dialects) {
        this.dialects = List.copyOf(dialects);
    }

    /**
     * @param loader the class loader of the processor path
     * @return the plugins on it
     */
    static DatabasePlugins on(final ClassLoader loader) {
        return new DatabasePlugins(ServiceLoader.load(SqlDialect.class, loader).stream()
                .map(ServiceLoader.Provider::get).toList());
    }

    /**
     * @param chosen the plugin's name from {@code -Addc.database}, or {@code null} when none is chosen
     * @return the chosen plugin's dialect
     * @throws DomainRuleViolation if no plugin is chosen, or none of that name is on the processor path
     */
    // [impl -> dsn~database-plugins-behind-spi~1]
    SqlDialect chosen(final String chosen) {
        return this.dialects.stream().filter(dialect -> dialect.name().equals(chosen)).findFirst()
                .orElseThrow(() -> new DomainRuleViolation("", ErrorMessage.error("E-COMP-7")
                        .message("No database plugin of the name {{chosen}} is on the annotation processor path; available: {{available|uq}}.",
                                chosen == null ? "" : chosen, available())
                        .mitigation("Add a database plugin, such as ddc-database-postgresql, to the annotation processor path and choose it with -A{{option|uq}}=<name>.",
                                OPTION)));
    }

    private String available() {
        final List<String> names = this.dialects.stream().map(SqlDialect::name).sorted().toList();
        return names.isEmpty() ? "none" : String.join(", ", names);
    }
}
