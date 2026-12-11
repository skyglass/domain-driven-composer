package io.github.skyglass.ddc.gateway.study;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;

/**
 * Rewind Bank's work, the same on every path and in every language (ADR-193): single-statement reads of an account and
 * writes of a transfer, transactions that book a transfer between two accounts, batches of card feed rows, and a large
 * result of transfers fetched in chunks of 1000. One run of it gives one value per metric; the benchmark warms up with
 * a quarter of it, then repeats it.
 */
final class BenchmarkWorkload {
    static final String READ = "SELECT owner, balance FROM bench_bank.account_state WHERE account_id = ?";
    static final String WRITE = "INSERT INTO bench_bank.transfer (from_account, to_account, amount) VALUES (?, ?, ?)";
    static final String DEBIT = "UPDATE bench_bank.account_state SET balance = balance - ? WHERE account_id = ?";
    static final String CREDIT = "UPDATE bench_bank.account_state SET balance = balance + ? WHERE account_id = ?";
    static final String FEED = "INSERT INTO bench_bank.card_feed (account_id, merchant, amount) VALUES (?, ?, ?)";
    static final String LARGE = "SELECT transfer_id, from_account, to_account, amount, booked_at FROM bench_bank.transfer "
            + "WHERE transfer_id <= ? ORDER BY transfer_id";
    static final int FETCH_SIZE = Integer.getInteger("benchmark.fetchSize", 1000);

    private final Counts counts;
    private final int accounts;
    private final Random random;

    /**
     * @param counts   how much of each kind of work one run does
     * @param accounts the accounts the work picks from
     * @param seed     the seed of the accounts it picks, the same on every path
     */
    BenchmarkWorkload(final Counts counts, final int accounts, final long seed) {
        this.counts = counts;
        this.accounts = accounts;
        this.random = new Random(seed);
    }

    /**
     * @param reads        single-statement reads
     * @param writes       single-statement writes
     * @param transactions transactions of two updates and an insert
     * @param batches      batches of card feed rows
     * @param batchSize    rows per batch
     * @param largeRows    rows of the large result
     */
    record Counts(int reads, int writes, int transactions, int batches, int batchSize, int largeRows) {
        /**
         * @param transfers the transfers already booked
         * @return the counts of one run
         */
        static Counts of(final int transfers) {
            return new Counts(2000, 500, 300, 10, 1000, Math.min(transfers, 1_000_000));
        }

        /** @return a quarter of these counts, for the warm-up */
        Counts warmUp() {
            return new Counts(this.reads / 4, this.writes / 4, this.transactions / 4, Math.max(1, this.batches / 4),
                    this.batchSize, this.largeRows / 4);
        }
    }

    /**
     * @param connection a connection of the path, with autocommit on
     * @return one value per metric: latencies in milliseconds, rates per second, the large result's time in
     *         milliseconds
     * @throws SQLException if the database or the gateway refuses a statement
     */
    Map<String, Double> run(final Connection connection) throws SQLException {
        final Map<String, Double> metrics = new LinkedHashMap<>();
        percentiles(metrics, "read", reads(connection));
        percentiles(metrics, "write", writes(connection));
        final double[] transactions = transactions(connection);
        metrics.put("transaction.p50", percentile(transactions, 50));
        metrics.put("transaction.p99", percentile(transactions, 99));
        metrics.put("transactions-per-second", transactions.length / (Arrays.stream(transactions).sum() / 1000));
        metrics.put("batch-rows-per-second", batchRowsPerSecond(connection));
        metrics.put("large-result.ms", largeResultMillis(connection));
        return metrics;
    }

    private double[] reads(final Connection connection) throws SQLException {
        final double[] latencies = new double[this.counts.reads()];
        try (PreparedStatement read = connection.prepareStatement(READ)) {
            for (int index = 0; index < latencies.length; index++) {
                final long start = System.nanoTime();
                read.setLong(1, account());
                try (ResultSet rows = read.executeQuery()) {
                    while (rows.next()) {
                        rows.getString(1);
                        rows.getBigDecimal(2);
                    }
                }
                latencies[index] = millisSince(start);
            }
        }
        return latencies;
    }

    private double[] writes(final Connection connection) throws SQLException {
        final double[] latencies = new double[this.counts.writes()];
        try (PreparedStatement write = connection.prepareStatement(WRITE)) {
            for (int index = 0; index < latencies.length; index++) {
                final long start = System.nanoTime();
                transfer(write);
                write.executeUpdate();
                latencies[index] = millisSince(start);
            }
        }
        return latencies;
    }

    private double[] transactions(final Connection connection) throws SQLException {
        final double[] latencies = new double[this.counts.transactions()];
        connection.setAutoCommit(false);
        try (PreparedStatement debit = connection.prepareStatement(DEBIT);
                PreparedStatement credit = connection.prepareStatement(CREDIT);
                PreparedStatement write = connection.prepareStatement(WRITE)) {
            for (int index = 0; index < latencies.length; index++) {
                final long start = System.nanoTime();
                final long from = account();
                final long to = account();
                final BigDecimal amount = amount();
                debit.setBigDecimal(1, amount);
                debit.setLong(2, from);
                debit.executeUpdate();
                credit.setBigDecimal(1, amount);
                credit.setLong(2, to);
                credit.executeUpdate();
                write.setLong(1, from);
                write.setLong(2, to);
                write.setBigDecimal(3, amount);
                write.executeUpdate();
                connection.commit();
                latencies[index] = millisSince(start);
            }
        } finally {
            connection.setAutoCommit(true);
        }
        return latencies;
    }

    private double batchRowsPerSecond(final Connection connection) throws SQLException {
        final long start = System.nanoTime();
        try (PreparedStatement feed = connection.prepareStatement(FEED)) {
            for (int batch = 0; batch < this.counts.batches(); batch++) {
                for (int row = 0; row < this.counts.batchSize(); row++) {
                    feed.setLong(1, account());
                    feed.setString(2, "merchant-" + row % 50);
                    feed.setBigDecimal(3, amount());
                    feed.addBatch();
                }
                feed.executeBatch();
            }
        }
        return this.counts.batches() * this.counts.batchSize() / (millisSince(start) / 1000);
    }

    private double largeResultMillis(final Connection connection) throws SQLException {
        final long start = System.nanoTime();
        connection.setAutoCommit(false);
        long read = 0;
        try (PreparedStatement large = connection.prepareStatement(LARGE)) {
            large.setFetchSize(FETCH_SIZE);
            large.setLong(1, this.counts.largeRows());
            try (ResultSet rows = large.executeQuery()) {
                while (rows.next()) {
                    rows.getLong(1);
                    rows.getLong(2);
                    rows.getLong(3);
                    rows.getBigDecimal(4);
                    rows.getTimestamp(5);
                    read++;
                }
            }
            connection.commit();
        } finally {
            connection.setAutoCommit(true);
        }
        if (read != this.counts.largeRows()) {
            throw new IllegalStateException("The large result had " + read + " rows, not " + this.counts.largeRows());
        }
        return millisSince(start);
    }

    private void transfer(final PreparedStatement write) throws SQLException {
        write.setLong(1, account());
        write.setLong(2, account());
        write.setBigDecimal(3, amount());
    }

    private long account() {
        return 1 + this.random.nextInt(this.accounts);
    }

    private BigDecimal amount() {
        return BigDecimal.valueOf(1 + this.random.nextInt(9000), 2);
    }

    private static double millisSince(final long start) {
        return (System.nanoTime() - start) / 1e6;
    }

    private static void percentiles(final Map<String, Double> metrics, final String name, final double[] latencies) {
        metrics.put(name + ".p50", percentile(latencies, 50));
        metrics.put(name + ".p95", percentile(latencies, 95));
        metrics.put(name + ".p99", percentile(latencies, 99));
    }

    /**
     * @param values  measured values
     * @param percent the percentile, such as 99
     * @return the value at that percentile, by the nearest rank
     */
    static double percentile(final double[] values, final int percent) {
        final double[] sorted = values.clone();
        Arrays.sort(sorted);
        final int rank = (int) Math.ceil(percent / 100.0 * sorted.length);
        return sorted[Math.clamp(rank - 1L, 0, sorted.length - 1)];
    }
}
