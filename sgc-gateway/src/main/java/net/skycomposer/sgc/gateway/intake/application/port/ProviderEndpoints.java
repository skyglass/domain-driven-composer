package net.skycomposer.sgc.gateway.intake.application.port;

import org.jmolecules.architecture.hexagonal.Port;

import net.skycomposer.sgc.database.spi.ProviderEndpoint;
import net.skycomposer.sgc.gateway.intake.domain.ReferenceDatabase;

/** How a provider reaches a reference database: its address, the TLS that verifies it, and the login timeout. */
@Port
public interface ProviderEndpoints {
    /**
     * @param reference a configured reference database
     * @return the endpoint a provider's session connects to
     */
    ProviderEndpoint endpoint(ReferenceDatabase reference);
}
