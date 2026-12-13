package io.github.skyglass.ddc.gateway.operations.domain;

import org.jmolecules.ddd.annotation.ValueObject;

/**
 * An entry a majority of the instance group's peers stored (ADR-196).
 *
 * @param index its index in the group's log
 * @param term  the term it was committed in
 */
@ValueObject
public record CommittedEntry(long index, long term) {
}
