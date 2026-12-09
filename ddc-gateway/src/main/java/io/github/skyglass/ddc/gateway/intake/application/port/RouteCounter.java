package io.github.skyglass.ddc.gateway.intake.application.port;

import java.util.Set;

import org.jmolecules.architecture.hexagonal.Port;

import io.github.skyglass.ddc.gateway.intake.domain.Route;

/**
 * Counts the routes taken, by route and schema ({@code ddc.gateway.statement.route}).
 */
@Port
public interface RouteCounter {
    /**
     * @param route   the route decided
     * @param schemas the schemas whose configurations decided it
     */
    void count(Route route, Set<String> schemas);
}
