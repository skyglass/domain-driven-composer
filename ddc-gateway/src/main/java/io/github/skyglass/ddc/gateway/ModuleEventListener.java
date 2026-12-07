package io.github.skyglass.ddc.gateway;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.resilience.annotation.Retryable;

/**
 * A listener of a module event (ADR-134): it runs after the publishing transaction commits, on the shared executor
 * (ADR-55), in a transaction of its own. A failed attempt is retried by the policy of
 * {@code ddc.gateway.module-events.retry.*} (ADR-115), each attempt in a new transaction; after the last one the
 * publication stays FAILED in the registry, the listener's dead letter, until it is resubmitted. The listener writes its
 * processed mark with {@link ProcessedModuleEvents} in the transaction of its effect (ADR-117).
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@ApplicationModuleListener
@Retryable(maxRetriesString = "${ddc.gateway.module-events.retry.max-retries}",
        delayString = "${ddc.gateway.module-events.retry.delay}",
        multiplierString = "${ddc.gateway.module-events.retry.multiplier}",
        maxDelayString = "${ddc.gateway.module-events.retry.max-delay}")
public @interface ModuleEventListener {
}
