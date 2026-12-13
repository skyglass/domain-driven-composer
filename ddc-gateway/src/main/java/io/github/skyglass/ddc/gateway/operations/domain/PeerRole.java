package io.github.skyglass.ddc.gateway.operations.domain;

/** What a peer of the instance group does in the current term (ADR-196). */
public enum PeerRole {
    /** Orders the entries of the term. */
    LEADER,
    /** Stores the leader's entries and votes. */
    FOLLOWER,
    /** Asks the other peers for their votes. */
    CANDIDATE,
    /** Stores the leader's entries without voting, as a peer that lost its storage does until it caught up. */
    LISTENER,
    /** Not started, or stopped. */
    STOPPED
}
