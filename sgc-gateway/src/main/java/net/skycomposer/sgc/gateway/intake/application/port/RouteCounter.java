package net.skycomposer.sgc.gateway.intake.application.port;

import java.util.Set;

import org.jmolecules.architecture.hexagonal.Port;

import net.skycomposer.sgc.gateway.intake.domain.Route;

/**
 * Counts the routes taken, by route and schema ({@code sgc.gateway.statement.route}).
 */
@Port
public interface RouteCounter {
    /**
     * @param route   the route decided
     * @param schemas the schemas whose configurations decided it
     */
    void count(Route route, Set<String> schemas);
}
