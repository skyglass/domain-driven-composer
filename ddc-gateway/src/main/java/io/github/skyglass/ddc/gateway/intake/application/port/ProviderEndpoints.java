package io.github.skyglass.ddc.gateway.intake.application.port;

import org.jmolecules.architecture.hexagonal.Port;

import io.github.skyglass.ddc.database.spi.ProviderEndpoint;
import io.github.skyglass.ddc.gateway.intake.domain.ReferenceDatabase;

/** How a provider reaches a reference database: its address, the TLS that verifies it, and the login timeout. */
@Port
public interface ProviderEndpoints {
    /**
     * @param reference a configured reference database
     * @return the endpoint a provider's session connects to
     */
    ProviderEndpoint endpoint(ReferenceDatabase reference);
}
