package net.skycomposer.sgc.gateway.access.internal.adapter.catalog;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.jmolecules.architecture.hexagonal.SecondaryAdapter;
import org.springframework.stereotype.Component;

import net.skycomposer.sgc.database.spi.ProviderException;
import net.skycomposer.sgc.database.spi.ProviderSession;
import net.skycomposer.sgc.database.spi.SchemaGrants;
import net.skycomposer.sgc.errors.ErrorMessage;
import net.skycomposer.sgc.gateway.BufferedRegistrations;
import net.skycomposer.sgc.gateway.ReferenceCatalogs;
import net.skycomposer.sgc.gateway.access.application.port.GrantCatalog;

/** Reads the grants of the buffered schemas through each reference's catalog login (ADR-206, ADR-146). */
@SecondaryAdapter
@Component
class ReferenceGrantCatalog implements GrantCatalog {
    private final ReferenceCatalogs catalogs;
    private final BufferedRegistrations registrations;

    ReferenceGrantCatalog(final ReferenceCatalogs catalogs, final BufferedRegistrations registrations) {
        this.catalogs = catalogs;
        this.registrations = registrations;
    }

    @Override
    public Map<String, Set<String>> bufferedSchemas() {
        return this.registrations.registered();
    }

    // [impl -> dsn~grant-snapshot-as-events~1]
    @Override
    public Map<String, SchemaGrants> read(final String reference, final Set<String> schemas)
            throws ProviderException {
        final Optional<ReferenceCatalogs.CatalogSession> opened = this.catalogs.open(reference);
        if (opened.isEmpty()) {
            throw new ProviderException("57P03", ErrorMessage.error("E-SGC-127")
                    .message("The reference {{reference}} has no catalog login, so the gateway cannot read its grants.",
                            reference)
                    .mitigation("Configure sgc.gateway.references.<name>.catalog-user and catalog-password.")
                    .toString(), null);
        }
        try (ProviderSession session = opened.get().session()) {
            final Map<String, SchemaGrants> grants = new HashMap<>();
            for (final String schema : schemas) {
                opened.get().catalog().grants(session, schema).ifPresent(read -> grants.put(schema, read));
            }
            return grants;
        }
    }
}
