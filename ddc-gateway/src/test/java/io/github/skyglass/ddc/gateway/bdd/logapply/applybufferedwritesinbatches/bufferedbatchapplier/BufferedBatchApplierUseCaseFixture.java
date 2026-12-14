package io.github.skyglass.ddc.gateway.bdd.logapply.applybufferedwritesinbatches.bufferedbatchapplier;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.SQLWarning;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import io.github.skyglass.ddc.gateway.bdd.statementintake.TellerDatabase;
import io.github.skyglass.ddc.testsupport.SharedTestDatabase;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.search.Search;

/**
 * The teller's asynchronous deposits for {@code buffered-batch-applier}, sent in one session that stays open until
 * the scenario ends, and what the gateway's meters show of the apply batches that wrote them.
 */
final class BufferedBatchApplierUseCaseFixture {
    private static final String REWIND_BANK = "rewind-bank";
    private static final String BATCHES = "ddc.buffer.apply.batch.transactions";

    private final TellerDatabase teller;
    private final MeterRegistry registry;
    private final List<Integer> sent = new ArrayList<>();
    private Connection session;
    private long batchesBefore;

    BufferedBatchApplierUseCaseFixture(final TellerDatabase teller, final MeterRegistry registry) {
        this.teller = teller;
        this.registry = registry;
    }

    /** Sends one asynchronous deposit per key, each its own transaction, in the order given. */
    void deposit(final List<Integer> ids) throws SQLException {
        this.batchesBefore = batches();
        try (Statement statement = session().createStatement()) {
            for (final int id : ids) {
                statement.execute("/* ddc: async */ INSERT INTO transfers.transfer (id, amount) VALUES (" + id
                        + ", 10)");
                this.sent.add(id);
            }
        }
    }

    List<Integer> sent() {
        return List.copyOf(this.sent);
    }

    /** @return the apply batches the gateway committed since the deposits were sent */
    long batchesSinceSent() {
        return batches() - this.batchesBefore;
    }

    /** @return the notices of the teller's next statement in the same session */
    List<String> noticesOfTheNextStatement() throws SQLException {
        final List<String> notices = new ArrayList<>();
        try (Statement statement = session().createStatement()) {
            statement.execute("SELECT 1");
            for (SQLWarning warning = statement.getWarnings(); warning != null; warning = warning.getNextWarning()) {
                notices.add(warning.getMessage());
            }
        }
        return notices;
    }

    /** The DBA writes a row directly, outside the gateway. */
    static void insertDirectly(final int id, final String table) throws SQLException {
        try (Connection dba = SharedTestDatabase.asDba(); Statement statement = dba.createStatement()) {
            statement.execute("INSERT INTO " + table + " (id, amount) VALUES (" + id + ", 1)");
        }
    }

    void close() throws SQLException {
        if (this.session != null) {
            this.session.close();
            this.session = null;
        }
    }

    private Connection session() throws SQLException {
        if (this.session == null) {
            this.session = this.teller.throughTheGateway(REWIND_BANK, "");
        }
        return this.session;
    }

    private long batches() {
        return Search.in(this.registry).name(BATCHES).summaries().stream().mapToLong(summary -> summary.count())
                .sum();
    }
}
