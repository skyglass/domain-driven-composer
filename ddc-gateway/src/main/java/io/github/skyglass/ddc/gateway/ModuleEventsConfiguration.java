package io.github.skyglass.ddc.gateway;

import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.resilience.annotation.EnableResilientMethods;

/**
 * Turns on the retry of {@link ModuleEventListener}s (ADR-115). The retry runs outside the listener's transaction, so
 * every attempt has a transaction of its own.
 */
@Configuration(proxyBeanMethods = false)
@EnableResilientMethods(order = Ordered.LOWEST_PRECEDENCE - 1)
public class ModuleEventsConfiguration {
}
