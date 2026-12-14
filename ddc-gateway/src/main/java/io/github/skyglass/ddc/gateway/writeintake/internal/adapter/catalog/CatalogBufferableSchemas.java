package io.github.skyglass.ddc.gateway.writeintake.internal.adapter.catalog;

import java.util.Optional;

import org.jmolecules.architecture.hexagonal.SecondaryAdapter;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import io.github.skyglass.ddc.database.spi.ProviderException;
import io.github.skyglass.ddc.errors.ErrorMessage;
import io.github.skyglass.ddc.gateway.ReferenceCatalogs;
import io.github.skyglass.ddc.gateway.ReferenceCatalogs.CatalogSession;
import io.github.skyglass.ddc.gateway.writeintake.application.port.BufferableSchemas;
import io.github.skyglass.ddc.gateway.writeintake.domain.Bufferability;

/**
 * Reads with the reference's catalog login whether a schema exists and whether the apply login of
 * {@code ddc.gateway.references.<name>.apply-user} may write its tables; a reference without an apply login buffers
 * nothing.
 */
@SecondaryAdapter
@Component
class CatalogBufferableSchemas implements BufferableSchemas {
    private static final System.Logger LOG = System.getLogger(CatalogBufferableSchemas.class.getName());

    private final ReferenceCatalogs catalogs;
    private final Environment environment;

    CatalogBufferableSchemas(final ReferenceCatalogs catalogs, final Environment environment) {
        this.catalogs = catalogs;
        this.environment = environment;
    }

    @Override
    public Bufferability check(final String reference, final String schema) {
        final String applyUser = this.environment.getProperty("ddc.gateway.references." + reference + ".apply-user");
        if (applyUser == null) {
            return Bufferability.NOT_BUFFERABLE;
        }
        final Optional<CatalogSession> open;
        try {
            open = this.catalogs.open(reference);
        } catch (final ProviderException exception) {
            return cannotRead(reference, exception);
        }
        if (open.isEmpty()) {
            return Bufferability.UNKNOWN;
        }
        try (var session = open.get().session()) {
            return open.get().catalog().schemaExists(session, schema)
                    && open.get().catalog().mayWrite(session, applyUser, schema) ? Bufferability.BUFFERABLE
                            : Bufferability.NOT_BUFFERABLE;
        } catch (final ProviderException | RuntimeException exception) {
            return cannotRead(reference, exception);
        }
    }

    private static Bufferability cannotRead(final String reference, final Exception exception) {
        LOG.log(System.Logger.Level.WARNING, () -> ErrorMessage.warning("W-DDC-101")
                .message("The gateway cannot read the structures of reference {{reference}}: {{reason}}.", reference,
                        exception.getMessage())
                .mitigation("Check the catalog login of the reference; until it works, asynchronous writes to schemas "
                        + "it has not taken before are refused, and the client may retry.")
                .toString());
        return Bufferability.UNKNOWN;
    }
}
