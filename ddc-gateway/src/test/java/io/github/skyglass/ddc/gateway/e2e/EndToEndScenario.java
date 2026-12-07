package io.github.skyglass.ddc.gateway.e2e;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Names the persona scenario of {@code doc/end_to_end_testing_scenarios.md} a test runs (ADR-31). */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface EndToEndScenario {

    /** @return the scenario's number, {@code E2E-<NN>} */
    String value();

    /** @return the slug of the backlog issue that makes the scenario runnable */
    String madeRunnableBy();
}
