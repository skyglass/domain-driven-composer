package net.skycomposer.sgc.gateway.writeintake.application.port;

import org.jmolecules.architecture.hexagonal.Port;

/** How many of a buffered schema's committed transactions are not applied yet, as every instance knows it (ADR-52). */
@Port
public interface BufferBacklogs {

    /**
     * @param reference the schema's reference
     * @param schema    the schema
     * @return its committed and unapplied transactions
     */
    long backlog(String reference, String schema);
}
