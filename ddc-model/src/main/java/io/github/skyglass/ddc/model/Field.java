package io.github.skyglass.ddc.model;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a domain field of an {@link Aggregate}, which becomes a typed column of its state, or names the domain type of a {@link DomainEvent}'s component (ADR-72). The domain type is
 * one of {@code TEXT}, {@code INTEGER}, {@code DECIMAL(p,s)}, {@code BOOLEAN}, {@code TIMESTAMP}, {@code UUID}, and
 * {@code JSON}. Without {@link #type()}, it is inferred from the Java type: {@code String} is {@code TEXT}, {@code int}
 * and {@code long} are {@code INTEGER}, {@code boolean} is {@code BOOLEAN}, {@code Instant} is {@code TIMESTAMP}, and
 * {@code UUID} is {@code UUID}; a {@code BigDecimal} names its precision and scale, for example
 * {@code @Field(type = "DECIMAL(12,2)")}.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ ElementType.FIELD, ElementType.RECORD_COMPONENT })
public @interface Field {
    /** @return the domain type, for example {@code DECIMAL(12,2)}; empty to infer it from the Java type */
    String type() default "";
}
