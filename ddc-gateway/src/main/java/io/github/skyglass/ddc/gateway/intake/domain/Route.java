package io.github.skyglass.ddc.gateway.intake.domain;

/**
 * Where a statement goes (ADR-177).
 */
public enum Route {
    /** unchanged to a reference database */
    PASS_THROUGH,
    /** into the gateway's buffer of a buffered schema */
    BUFFER,
    /** into the transaction log of a replicable schema */
    REPLICATE,
    /** nowhere: the statement cannot be routed */
    REFUSE
}
