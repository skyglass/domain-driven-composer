package net.skycomposer.sgc.gateway;

import java.util.Optional;

import org.jmolecules.architecture.hexagonal.Port;

import net.skycomposer.sgc.database.spi.LogApplier;
import net.skycomposer.sgc.database.spi.ProviderException;

/**
 * Opens an apply session of a reference database's apply login (ADR-149, ADR-145). It is shared support: the statement
 * intake, which knows the reference databases and their providers, implements it, and the log apply uses it.
 */
@Port
public interface ReferenceLogAppliers {

    /**
     * @param reference the reference
     * @return a session of its apply login; empty when it has no apply login or its provider applies no logs
     * @throws ProviderException when the database refuses the login or the apply schema is missing
     */
    Optional<LogApplier.ApplySession> open(String reference) throws ProviderException;
}
