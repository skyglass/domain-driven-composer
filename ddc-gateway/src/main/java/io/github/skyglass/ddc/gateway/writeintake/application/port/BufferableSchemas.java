package io.github.skyglass.ddc.gateway.writeintake.application.port;

import org.jmolecules.architecture.hexagonal.Port;

import io.github.skyglass.ddc.gateway.writeintake.domain.Bufferability;

/**
 * Whether a schema of a reference may take asynchronous writes: it exists, and the DBA granted the gateway's apply
 * login the writes on its tables (ADR-149), as the reference's catalog shows them.
 */
@Port
public interface BufferableSchemas {

    /**
     * @param reference the reference
     * @param schema    the schema
     * @return what the reference's catalog shows of the schema
     */
    Bufferability check(String reference, String schema);
}
