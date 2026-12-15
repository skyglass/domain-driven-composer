package net.skycomposer.sgc.gateway.intake.application.service;

import org.springframework.stereotype.Service;

import net.skycomposer.sgc.ddd.ApplicationService;
import net.skycomposer.sgc.gateway.intake.application.port.DatabaseProviderLoader;
import net.skycomposer.sgc.gateway.intake.application.port.ReferenceDatabases;
import net.skycomposer.sgc.gateway.intake.domain.DatabaseProviderCatalog;

/**
 * Finds the database providers of an instance at startup ({@code uc~statement-intake.database-provider-finder~1}):
 * the loader lists what is installed, and the catalog decides whether the instance may start; an instance that may not
 * fails to start with the catalog's error code.
 */
@ApplicationService
@Service
public class DatabaseProviderFinderUseCase {
    private final DatabaseProviderCatalog catalog;

    /**
     * @param loader     where the providers are installed
     * @param references the references, each naming its provider
     * @throws IllegalStateException with an error code when the instance may not start
     */
    public DatabaseProviderFinderUseCase(final DatabaseProviderLoader loader, final ReferenceDatabases references) {
        this.catalog = DatabaseProviderCatalog.decide(loader.discover(), references.all());
    }

    /** @return the providers the instance found, for its readiness */
    public DatabaseProviderCatalog providers() {
        return this.catalog;
    }
}
