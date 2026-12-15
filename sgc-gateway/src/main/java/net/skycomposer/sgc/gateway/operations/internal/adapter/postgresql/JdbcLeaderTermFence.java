package net.skycomposer.sgc.gateway.operations.internal.adapter.postgresql;

import java.util.Objects;

import org.jmolecules.architecture.hexagonal.SecondaryAdapter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import net.skycomposer.sgc.errors.ErrorMessage;
import net.skycomposer.sgc.gateway.operations.application.port.InstanceGroup;
import net.skycomposer.sgc.gateway.operations.application.port.LeaderTermFence;

/**
 * Raises the configuration database's leader term to the job's term, and only when it is not later: the row stays
 * locked until the job's transaction ends, so a later leader's job waits for it and then refuses every older term.
 */
@SecondaryAdapter
@Component
class JdbcLeaderTermFence implements LeaderTermFence {
    private final JdbcClient jdbc;
    private final ObjectProvider<InstanceGroup> group;

    JdbcLeaderTermFence(final JdbcClient jdbc, final ObjectProvider<InstanceGroup> group) {
        this.jdbc = Objects.requireNonNull(jdbc, "jdbc must not be null");
        this.group = Objects.requireNonNull(group, "group must not be null");
    }

    // [impl -> dsn~restart-only-when-the-previous-execution-cannot-act~1]
    @Override
    public void admit() {
        final InstanceGroup current = this.group.getIfAvailable();
        final long term = current == null ? 0 : current.status().term();
        final int admitted = this.jdbc.sql("UPDATE sgc.sgc_gateway_leader_term SET term = :term WHERE id = 1 "
                + "AND term <= :term").param("term", term).update();
        if (admitted == 0) {
            final long newest = this.jdbc.sql("SELECT term FROM sgc.sgc_gateway_leader_term WHERE id = 1")
                    .query(Long.class).list().stream().mapToLong(Long::longValue).findFirst().orElse(term);
            throw new IllegalStateException(ErrorMessage.error("E-SGC-65")
                    .message("A leader job of term {{term}} may not write: a leader of term {{newest}} already wrote.",
                            term, newest)
                    .mitigation("Nothing to do: this instance is no longer the leader of the instance group, and the "
                            + "current leader runs the job.")
                    .toString());
        }
    }
}
