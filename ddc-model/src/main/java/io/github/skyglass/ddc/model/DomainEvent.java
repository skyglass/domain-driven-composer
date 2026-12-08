package io.github.skyglass.ddc.model;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a record as a domain event: an immutable fact that an {@link Aggregate} records, with a name and a version,
 * sent to its channels (ADR-72). Its record components are its fields, with the domain types of {@link Field}.
 *
 * <pre>{@code
 * @DomainEvent(aggregate = "account", channels = "ledger")
 * record AccountOpened(String accountId, String owner) {}
 * }</pre>
 */
@Documented
@org.jmolecules.event.annotation.DomainEvent
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface DomainEvent {
    /** @return the event's name in the domain schema; empty for the record's simple name */
    String name() default "";

    /** @return the event's version, from 1 */
    int version() default 1;

    /** @return the name of the aggregate that records it, as in {@link Aggregate#value()} */
    String aggregate();

    /** @return the channels the event is sent to, none by default */
    String[] channels() default {};
}
