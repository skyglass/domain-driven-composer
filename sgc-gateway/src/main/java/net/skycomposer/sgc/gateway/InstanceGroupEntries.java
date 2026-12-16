package net.skycomposer.sgc.gateway;

import java.util.concurrent.CompletableFuture;

/**
 * The entries of the instance group as the other modules propose them (ADR-196): metadata only, at most 64 KiB, whose
 * data stays in object storage. It is shared support: the operations module implements it with its peer, and a module
 * that keeps a state of the group applies its entries with an {@link InstanceGroupEntryApplier}, so neither depends on
 * the other.
 */
public interface InstanceGroupEntries {
    /** @return this instance's peer in the group */
    String instanceId();

    /** @return the current term, as this instance knows it */
    long term();

    /**
     * Proposes an entry; a follower forwards it to the leader.
     *
     * @param kind           the kind of its applier
     * @param idempotencyKey the key that makes a resent proposal take effect once
     * @param metadata       the metadata, at most 64 KiB
     * @return completes with the entry's index once a majority of the peers stored it, or fails with {@code E-SGC-60}
     *         when no majority acknowledged it
     */
    CompletableFuture<Long> propose(String kind, String idempotencyKey, byte[] metadata);
}
