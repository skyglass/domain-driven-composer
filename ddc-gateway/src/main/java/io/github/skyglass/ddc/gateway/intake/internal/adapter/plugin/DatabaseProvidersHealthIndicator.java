package io.github.skyglass.ddc.gateway.intake.internal.adapter.plugin;

import org.jmolecules.architecture.hexagonal.PrimaryAdapter;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.stereotype.Component;

import io.github.skyglass.ddc.gateway.intake.application.service.DatabaseProviderFinderUseCase;

/** Shows in readiness which database providers the instance found, such as {@code postgresql} (ADR-151). */
@PrimaryAdapter
@Component("databaseProvidersHealthIndicator")
class DatabaseProvidersHealthIndicator implements HealthIndicator {
    private final DatabaseProviderFinderUseCase finder;

    DatabaseProvidersHealthIndicator(final DatabaseProviderFinderUseCase finder) {
        this.finder = finder;
    }

    @Override
    public Health health() {
        return Health.up().withDetail("providers", this.finder.providers().names()).build();
    }
}
