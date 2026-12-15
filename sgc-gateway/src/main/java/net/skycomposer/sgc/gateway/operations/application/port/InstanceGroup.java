package net.skycomposer.sgc.gateway.operations.application.port;

import java.util.concurrent.CompletableFuture;

import org.jmolecules.architecture.hexagonal.Port;

import net.skycomposer.sgc.gateway.operations.domain.CommittedEntry;
import net.skycomposer.sgc.gateway.operations.domain.GroupEntry;
import net.skycomposer.sgc.gateway.operations.domain.GroupStatus;

/** The Raft group of the installation's instances (ADR-196): one leader, and one order of its entries. */
@Port
public interface InstanceGroup {
    /**
     * Proposes an entry; a follower forwards it to the leader.
     *
     * @param entry the entry
     * @return completes once a majority of the peers stored the entry, or fails with {@code E-SGC-60} when no majority
     *         acknowledged it
     */
    CompletableFuture<CommittedEntry> propose(GroupEntry entry);

    /** @return what this instance knows of the group */
    GroupStatus status();
}
