package io.github.skyglass.ddc.gateway.operations.application.port;

import org.jmolecules.architecture.hexagonal.Port;

import io.github.skyglass.ddc.gateway.operations.domain.GroupEntry;

/**
 * A state machine of the instance group (ADR-196): every peer applies the committed entries of its kind to it, in index
 * order and each once, and restores it from its snapshot after a restart. It may read the objects an entry refers to,
 * so that every peer rebuilds the same state from object storage in its own zone.
 */
@Port
public interface EntryApplier {
    /** @return the kind of entries it applies */
    String kind();

    /**
     * @param index the entry's index in the group's log
     * @param entry the committed entry
     */
    void apply(long index, GroupEntry entry);

    /** @return its whole state, to be restored by {@link #restore(byte[])} */
    byte[] snapshot();

    /** @param snapshot a state {@link #snapshot()} returned; an empty array restores the initial state */
    void restore(byte[] snapshot);
}
