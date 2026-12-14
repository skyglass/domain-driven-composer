package io.github.skyglass.ddc.gateway.intake.domain;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.jmolecules.ddd.annotation.ValueObject;

import io.github.skyglass.ddc.errors.ErrorMessage;

/**
 * The database providers of one gateway instance ({@code dom~database-provider-catalog~1}, ADR-151): an instance starts
 * only when every provider loads, no two share a name, and every reference names an installed provider.
 *
 * @param names the providers' names, in the order they were found
 */
@ValueObject
public record DatabaseProviderCatalog(List<String> names) {
    /** Keeps its own copy of the names. */
    public DatabaseProviderCatalog {
        names = List.copyOf(names);
    }

    /**
     * @param discoveries what was found where providers are installed
     * @param references  the references, each naming its provider
     * @return the catalog
     * @throws IllegalStateException with an error code and a mitigation when a provider cannot be loaded, two share a
     *                               name, or a reference names a provider that is not installed
     */
    // [impl -> dsn~pluggable-database-providers~1]
    public static DatabaseProviderCatalog decide(final List<ProviderDiscovery> discoveries,
            final List<ReferenceDatabase> references) {
        final Map<String, String> found = new LinkedHashMap<>();
        for (final ProviderDiscovery discovery : discoveries) {
            switch (discovery) {
                case ProviderDiscovery.Broken(final String reason) -> throw new IllegalStateException(
                        ErrorMessage.error("E-DDC-47").message("A database provider cannot be loaded: {{reason}}.",
                                reason)
                                .mitigation("Replace the provider's jar with one built for this gateway's version, or "
                                        + "remove it from the gateway's class path.")
                                .toString());
                case ProviderDiscovery.Found(final String name, final String source) -> {
                    final String first = found.putIfAbsent(name, source);
                    if (first != null) {
                        throw new IllegalStateException(ErrorMessage.error("E-DDC-48")
                                .message("Two database providers are named {{provider}}: {{first}} and {{second}}.",
                                        name, first, source)
                                .mitigation("Remove one of them from the gateway's class path.").toString());
                    }
                }
            }
        }
        for (final ReferenceDatabase reference : references) {
            if (!found.containsKey(reference.provider())) {
                throw new IllegalStateException(ErrorMessage.error("E-DDC-49")
                        .message("Reference {{reference}} names the database provider {{provider}}, which is not "
                                + "installed; installed: {{installed|uq}}.", reference.name(), reference.provider(),
                                String.join(", ", found.keySet()))
                        .mitigation("Put the provider's jar on the gateway's class path, or correct "
                                + "ddc.gateway.references.{{reference|uq}}.url.", reference.name())
                        .toString());
            }
        }
        return new DatabaseProviderCatalog(new ArrayList<>(found.keySet()));
    }
}
