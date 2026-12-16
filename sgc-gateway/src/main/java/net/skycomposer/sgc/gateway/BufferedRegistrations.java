package net.skycomposer.sgc.gateway;

import java.util.Map;
import java.util.Set;

import org.jmolecules.architecture.hexagonal.Port;

/**
 * The schemas registered as buffered at their first asynchronous write (ADR-149), as the log apply reads and ends them.
 * It is shared support: the intake registers and implements it, the log apply ends a registration whose schema is gone.
 */
@Port
public interface BufferedRegistrations {

    /** @return the schemas registered as buffered, by reference, as this instance saw them at most one refresh ago */
    Map<String, Set<String>> registered();

    /**
     * Ends a schema's registration with its audit row, if it is still registered as buffered on the reference.
     *
     * @param reference the schema's reference
     * @param schema    the schema
     * @param endedBy   who ended it, for the audit
     * @return whether a registration ended
     */
    boolean end(String reference, String schema, String endedBy);
}
