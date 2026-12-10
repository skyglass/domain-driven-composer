package io.github.skyglass.ddc.gateway.intake.application.port;

import java.util.List;

import org.jmolecules.architecture.hexagonal.Port;

import io.github.skyglass.ddc.gateway.intake.domain.ProviderDiscovery;

/** Finds the database providers installed beside the gateway (ADR-151). */
@Port
public interface DatabaseProviderLoader {
    /** @return every provider found, and every one that cannot be loaded, in the order they were found */
    List<ProviderDiscovery> discover();
}
