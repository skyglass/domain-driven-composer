package net.skycomposer.sgc.gateway;

import org.jmolecules.architecture.hexagonal.Port;

/**
 * The in-memory signal that the instance group committed new transactions into a buffered schema's write log
 * (ADR-211). It is lossy: it is never persisted, and whoever listens also polls.
 */
@Port
@FunctionalInterface
public interface BufferedWriteCommits {
    /**
     * @param reference the schema's reference
     * @param schema    the buffered schema whose log grew
     */
    void committed(String reference, String schema);
}
