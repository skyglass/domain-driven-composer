package net.skycomposer.sgc.gateway.access.application.port;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.jmolecules.architecture.hexagonal.Port;

import net.skycomposer.sgc.database.spi.ProviderException;
import net.skycomposer.sgc.database.spi.SchemaGrants;

/** Reads the grants on schemas from a reference's catalog, through its catalog login (ADR-206, ADR-146). */
@Port
public interface GrantCatalog {
    /** @return the schemas registered as buffered, by reference, whose grants decide asynchronous writes */
    Map<String, Set<String>> bufferedSchemas();

    /**
     * @param reference the reference
     * @param schemas   its schemas
     * @return the grants of each schema the catalog could tell, by schema
     * @throws ProviderException when the catalog cannot be read
     */
    Map<String, SchemaGrants> read(String reference, Set<String> schemas) throws ProviderException;

    /**
     * @param reference the reference
     * @param schema    a schema
     * @return its grants; empty when the catalog cannot tell
     * @throws ProviderException when the catalog cannot be read
     */
    default Optional<SchemaGrants> read(final String reference, final String schema) throws ProviderException {
        return Optional.ofNullable(read(reference, Set.of(schema)).get(schema));
    }
}
