package io.github.skyglass.ddc.gateway.writeintake.domain;

import org.jmolecules.ddd.annotation.ValueObject;

/**
 * What the catalog answered for one name: found, certainly missing, or unknown, when it could not answer in time.
 *
 * @param <T> what a found name has
 */
@ValueObject
public sealed interface StructureLookup<T> {

    /**
     * @param value what the name has
     * @param <T>   its type
     * @return the lookup of a name the catalog has
     */
    static <T> StructureLookup<T> found(final T value) {
        return new Found<>(value);
    }

    /**
     * @param <T> the type a found name would have
     * @return the lookup of a name the catalog does not have
     */
    static <T> StructureLookup<T> missing() {
        return new Missing<>();
    }

    /**
     * @param <T> the type a found name would have
     * @return the lookup of a name the catalog could not answer for
     */
    static <T> StructureLookup<T> unknown() {
        return new Unknown<>();
    }

    /** @return what a found name has; empty when the name is missing or unknown */
    default java.util.Optional<T> foundValue() {
        return this instanceof Found<T>(final T value) ? java.util.Optional.of(value) : java.util.Optional.empty();
    }

    /**
     * A name the catalog has.
     *
     * @param value what it has
     * @param <T>   its type
     */
    record Found<T>(T value) implements StructureLookup<T> {
    }

    /**
     * A name the catalog does not have.
     *
     * @param <T> the type a found name would have
     */
    record Missing<T>() implements StructureLookup<T> {
    }

    /**
     * A name the catalog could not answer for, which no check judges.
     *
     * @param <T> the type a found name would have
     */
    record Unknown<T>() implements StructureLookup<T> {
    }
}
