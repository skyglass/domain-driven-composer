package io.github.skyglass.ddc.ddd;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.jmolecules.architecture.hexagonal.Application;

/**
 * Coordinates one use case: it calls the domain and the ports and holds no domain rule (ADR-19). jMolecules has no term
 * of its own for it, so it is part of the hexagon's application core ({@link Application}, ADR-42).
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@Application
public @interface ApplicationService {
}
