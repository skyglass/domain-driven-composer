package io.github.skyglass.ddc.gateway.operations.application.port;

import org.jmolecules.architecture.hexagonal.Port;

/**
 * Fences the writes of a leader-only job by the leader's term (ADR-201): in the job's own transaction, it admits a term
 * no older than the newest one any leader wrote with, and records it; a disconnected former leader is refused.
 */
@Port
public interface LeaderTermFence {
    /**
     * Admits the current term of this instance's leadership, or 0 without an instance group.
     *
     * @throws IllegalStateException {@code E-DDC-65} when a later term already wrote; the transaction must roll back
     */
    void admit();
}
