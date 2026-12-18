package net.skycomposer.sgc.gateway.writeintake.domain;

import java.util.Objects;

import org.jmolecules.ddd.annotation.ValueObject;

/**
 * What an asynchronous transaction's marker says of its producer ({@code dom~producer-sessions~1}): the producer's
 * name, its epoch, and the transaction's sequence number in that epoch.
 *
 * @param producer the producer's name
 * @param epoch    the producer's epoch, from 1
 * @param sequence the transaction's sequence number in the epoch, from 1
 */
@ValueObject
public record ProducerMark(String producer, long epoch, long sequence) {
    /** Validates the mark. */
    public ProducerMark {
        Objects.requireNonNull(producer, "producer must not be null");
        if (producer.isBlank() || epoch < 1 || sequence < 1) {
            throw new IllegalArgumentException("A producer has a name, and its epoch and sequence number start at 1.");
        }
    }
}
