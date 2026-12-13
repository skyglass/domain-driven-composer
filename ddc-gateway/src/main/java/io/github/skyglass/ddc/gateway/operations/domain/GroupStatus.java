package io.github.skyglass.ddc.gateway.operations.domain;

import java.util.List;
import java.util.Optional;

import org.jmolecules.ddd.annotation.ValueObject;

/**
 * What one instance knows of the instance group ({@code dom~group-status~1}, ADR-196), for its readiness and metrics.
 *
 * @param peer   this instance's peer
 * @param leader the leader it knows, or {@code null} when it knows none
 * @param term   the current term
 * @param peers  every peer of the group, listeners included
 * @param role   what this peer does in the term
 */
@ValueObject
public record GroupStatus(String peer, String leader, long term, List<String> peers, PeerRole role) {

    /** @param peers copied */
    public GroupStatus {
        peers = List.copyOf(peers);
    }

    /** @return the leader this instance knows */
    public Optional<String> knownLeader() {
        return Optional.ofNullable(this.leader);
    }

    /**
     * An instance is ready only while it knows a leader, because without one nothing it proposes can be acknowledged.
     *
     * @return whether the instance may take traffic
     */
    // [impl -> dsn~raft-groups-coordinate-the-gateway~1]
    public boolean ready() {
        return this.leader != null && this.role != PeerRole.STOPPED;
    }

    /** @return whether this instance is the leader */
    public boolean leads() {
        return this.role == PeerRole.LEADER && this.peer.equals(this.leader);
    }
}
