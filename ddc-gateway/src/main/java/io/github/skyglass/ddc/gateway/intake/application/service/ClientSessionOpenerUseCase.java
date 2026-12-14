package io.github.skyglass.ddc.gateway.intake.application.service;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import io.github.skyglass.ddc.ddd.ApplicationService;
import io.github.skyglass.ddc.errors.ErrorMessage;
import io.github.skyglass.ddc.gateway.intake.application.port.ReferenceDatabases;
import io.github.skyglass.ddc.gateway.intake.domain.ReferenceDatabase;

/**
 * Opens a client's session on its reference database ({@code uc~statement-intake.client-session-opener~1}): the
 * reference the login's {@code database} names, otherwise the default reference. The database authenticates the
 * client's own login, which the plugin forwards (ADR-58); the gateway has no login of its own for the session.
 */
@ApplicationService
@Service
public class ClientSessionOpenerUseCase {
    private final ReferenceDatabases references;
    private final String defaultReference;

    ClientSessionOpenerUseCase(final ReferenceDatabases references,
            @Value("${ddc.gateway.default-reference}") final String defaultReference) {
        this.references = references;
        this.defaultReference = defaultReference;
    }

    /**
     * @param database the database the client's login names
     * @return the reference database the session connects to
     * @throws IllegalArgumentException with error code {@code E-DDC-23} if neither that reference nor the default one
     *                                  is configured
     */
    public ReferenceDatabase open(final String database) {
        return this.references.find(database).or(() -> this.references.find(this.defaultReference))
                .orElseThrow(() -> new IllegalArgumentException(ErrorMessage.error("E-DDC-23")
                        .message("No reference database serves the database {{database}}, and the default reference "
                                + "{{reference}} is not configured.", database, this.defaultReference)
                        .mitigation("Configure ddc.gateway.references.{{reference|uq}}.url, or log in to the "
                                + "database of a configured reference.", this.defaultReference)
                        .toString()));
    }

    /** @return every configured reference database */
    public List<ReferenceDatabase> references() {
        return this.references.all();
    }
}
