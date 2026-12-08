package io.github.skyglass.ddc.model;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.jmolecules.ddd.annotation.Identity;

/**
 * Marks the one field of an {@link Aggregate} that names an instance, its identity (ADR-72). Its domain type follows
 * the rules of {@link Field}.
 */
@Documented
@Identity
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface AggregateId {
}
