package net.skycomposer.sgc.gateway.intake.internal.adapter.postgresql;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;

import org.jmolecules.architecture.hexagonal.SecondaryAdapter;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import net.skycomposer.sgc.gateway.intake.application.port.SchemaConfigurations;

/**
 * Removes, at every start, the pass-through declarations that an instance of an older release wrote during a rolling
 * upgrade, after the migration removed the earlier ones (ADR-173, ADR-52): each is removed once, with its audit row,
 * whichever instance starts first.
 */
@SecondaryAdapter
@Component
class PassThroughDeclarationsRemoval implements ApplicationRunner {
    /** Who the audit names for the removals at start. */
    static final String REMOVED_BY = "gateway start";
    private static final Logger LOGGER = System.getLogger(PassThroughDeclarationsRemoval.class.getName());

    private final SchemaConfigurations configurations;

    PassThroughDeclarationsRemoval(final SchemaConfigurations configurations) {
        this.configurations = configurations;
    }

    // [impl -> dsn~schemas-declared-only-with-sql~1]
    @Override
    public void run(final ApplicationArguments arguments) {
        final int removed = this.configurations.removePassThroughDeclarations(REMOVED_BY);
        if (removed > 0) {
            LOGGER.log(Level.INFO, "Removed {0} pass-through declarations of an older release; a schema needs no "
                    + "declaration.", removed);
        }
    }
}
