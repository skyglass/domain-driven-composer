package net.skycomposer.sgc.gateway;

/**
 * A state of the instance group that a module other than the operations module keeps (ADR-196): every peer applies
 * the committed entries of its kind to it, in index order and each once, and restores it from its snapshot after a
 * restart. It is shared support, implemented by the module that keeps the state; see {@link InstanceGroupEntries}.
 */
public interface InstanceGroupEntryApplier {
    /** @return the kind of entries it applies */
    String kind();

    /**
     * @param index    the entry's index in the group's log
     * @param metadata the committed entry's metadata
     */
    void apply(long index, byte[] metadata);

    /** @return its whole state, to be restored by {@link #restore(byte[])} */
    byte[] snapshot();

    /** @param snapshot a state {@link #snapshot()} returned; an empty array restores the initial state */
    void restore(byte[] snapshot);
}
