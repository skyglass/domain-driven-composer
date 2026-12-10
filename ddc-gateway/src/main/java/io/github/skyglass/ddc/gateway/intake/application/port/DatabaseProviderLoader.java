package io.github.skyglass.ddc.gateway.intake.application.port;

import java.util.List;
import java.util.Optional;

import org.jmolecules.architecture.hexagonal.Port;

import io.github.skyglass.ddc.gateway.intake.domain.ProviderDiscovery;

import io.github.skyglass.ddc.database.spi.DatabaseProvider;

/** Finds the database providers installed beside the gateway (ADR-151). */
@Port
public interface DatabaseProviderLoader {
    /** @return every provider found, and every one that cannot be loaded, in the order they were found */
    List<ProviderDiscovery> discover();

    /**
     * @param name a provider's name, the scheme of a reference's address
     * @return the installed provider of that name, if one loaded
     */
    Optional<DatabaseProvider> provider(String name);
}
