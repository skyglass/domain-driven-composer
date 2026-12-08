package io.github.skyglass.ddc.model;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.jmolecules.ddd.annotation.AggregateRoot;

/**
 * Marks the root of an aggregate: a cluster of domain objects saved and loaded as one unit, in one transaction
 * (ADR-72). The composer describes it in the domain schema with its {@link AggregateId identity} and its
 * {@link Field fields}.
 *
 * <pre>{@code
 * @Aggregate("account")
 * class Account {
 *     @AggregateId String accountId;
 *     @Field(type = "DECIMAL(12,2)") BigDecimal balance;
 * }
 * }</pre>
 */
@Documented
@AggregateRoot
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface Aggregate {
    /** @return the aggregate's name in the domain schema, in kebab case, for example {@code account} */
    String value();
}
