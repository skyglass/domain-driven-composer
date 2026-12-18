package net.skycomposer.sgc.gateway.access.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import net.skycomposer.sgc.database.spi.ProviderException;
import net.skycomposer.sgc.database.spi.RelationName;
import net.skycomposer.sgc.database.spi.SchemaGrants;
import net.skycomposer.sgc.database.spi.SessionRole;
import net.skycomposer.sgc.database.spi.StatementAnalysis;
import net.skycomposer.sgc.database.spi.StatementKind;
import net.skycomposer.sgc.database.spi.StructureReferences;
import net.skycomposer.sgc.database.spi.StructureReferences.ScopeItem;
import net.skycomposer.sgc.gateway.access.application.port.GrantCatalog;
import net.skycomposer.sgc.gateway.access.application.port.GrantSnapshots;
import net.skycomposer.sgc.gateway.access.domain.GrantRefusal;
import net.skycomposer.sgc.gateway.access.domain.GrantSnapshot;

class GrantSnapshotRefresherUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-12-17T10:00:00Z");
    private static final SchemaGrants.Table PAYMENT = new SchemaGrants.Table("payment", List.of("id", "amount"),
            false, Map.of());
    private static final SessionRole TELLER = SessionRole.of("teller");
    private static final String INSERT = "INSERT INTO payment (id, amount) VALUES (1, 2)";

    private final Map<String, Map<String, SchemaGrants>> catalogGrants = new HashMap<>();
    private final Map<String, Set<String>> buffered = new HashMap<>();
    private final List<String> failing = new ArrayList<>();
    private final List<String> reads = java.util.Collections.synchronizedList(new ArrayList<>());
    private final Map<String, GrantSnapshot> recorded = new HashMap<>();
    private final List<String> proposals = new ArrayList<>();
    private final CountDownLatch readStarted = new CountDownLatch(1);
    private CountDownLatch readReleased;
    private Instant now = NOW;

    private final GrantCatalog catalog = new GrantCatalog() {
        @Override
        public Map<String, Set<String>> bufferedSchemas() {
            return GrantSnapshotRefresherUseCaseTest.this.buffered;
        }

        @Override
        public Map<String, SchemaGrants> read(final String reference, final Set<String> schemas)
                throws ProviderException {
            GrantSnapshotRefresherUseCaseTest.this.reads.add(reference + " " + schemas);
            holdTheRead();
            if (GrantSnapshotRefresherUseCaseTest.this.failing.contains(reference)) {
                throw new ProviderException("08006", "gone", null);
            }
            final Map<String, SchemaGrants> found = new HashMap<>(GrantSnapshotRefresherUseCaseTest.this.catalogGrants
                    .getOrDefault(reference, Map.of()));
            found.keySet().retainAll(schemas);
            return found;
        }
    };

    private final GrantSnapshots snapshots = new GrantSnapshots() {
        @Override
        public Optional<GrantSnapshot> snapshot(final String reference, final String schema) {
            return Optional.ofNullable(GrantSnapshotRefresherUseCaseTest.this.recorded.get(reference + "/" + schema));
        }

        @Override
        public void recordGrants(final String reference, final SchemaGrants grants, final Instant read) {
            GrantSnapshotRefresherUseCaseTest.this.proposals.add("grants " + reference + "/" + grants.schema());
            GrantSnapshotRefresherUseCaseTest.this.recorded.put(reference + "/" + grants.schema(),
                    new GrantSnapshot(grants, read));
        }

        @Override
        public void refreshed(final String reference, final Set<String> schemas, final Instant refreshed) {
            GrantSnapshotRefresherUseCaseTest.this.proposals.add("refreshed " + reference + " " + schemas);
        }
    };

    private final GrantSnapshotRefresherUseCase refresher = new GrantSnapshotRefresherUseCase(this.catalog,
            this.snapshots, () -> this.now, Duration.ofSeconds(60), Duration.ofSeconds(1));

    private void holdTheRead() {
        this.readStarted.countDown();
        if (this.readReleased != null) {
            try {
                assertThat(this.readReleased.await(5, TimeUnit.SECONDS)).isTrue();
            } catch (final InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private static SchemaGrants grants(final String schema, final boolean mayInsert) {
        final Set<String> insert = mayInsert ? Set.of("id", "amount") : Set.of();
        return new SchemaGrants(schema, List.of(PAYMENT), Map.of("teller", new SchemaGrants.RoleGrants(
                Map.of("payment", new SchemaGrants.TablePrivileges(Set.of(), insert, Set.of(), false, false)),
                Set.of())));
    }

    private static StatementAnalysis insert() {
        final ScopeItem target = new ScopeItem(RelationName.of(null, "payment"), Optional.empty());
        return new StatementAnalysis(StatementKind.WRITE, Set.of(target.relation()), new StructureReferences(true,
                Optional.of(target), List.of("id", "amount"), List.of(target), Set.of(), List.of(), List.of()));
    }

    // [utest -> dsn~grant-snapshot-as-events~1]
    @Test
    void recordsOnlyTheSchemasWhoseGrantsChangedAndAlwaysTheRefresh() {
        this.buffered.put("rewind-bank", Set.of("bank"));
        this.catalogGrants.put("rewind-bank", Map.of("bank", grants("bank", true)));
        assertThat(this.refresher.refresh()).isEmpty();
        assertThat(this.refresher.refresh()).isEmpty();
        this.catalogGrants.put("rewind-bank", Map.of("bank", grants("bank", false)));
        assertThat(this.refresher.refresh()).isEmpty();
        assertThat(this.proposals).containsExactly("grants rewind-bank/bank", "refreshed rewind-bank [bank]",
                "refreshed rewind-bank [bank]", "grants rewind-bank/bank", "refreshed rewind-bank [bank]");
    }

    // [utest -> dsn~grant-snapshot-as-events~1]
    @Test
    void aReferenceWhoseCatalogFailsKeepsItsSnapshotAndIsReported() {
        this.buffered.put("rewind-bank", Set.of("bank"));
        this.failing.add("rewind-bank");
        assertThat(this.refresher.refresh()).containsExactly("rewind-bank");
        assertThat(this.proposals).isEmpty();
    }

    // [utest -> dsn~grant-snapshot-as-events~1]
    @Test
    void decidesFromTheSnapshotAndReadsASchemaWithoutOneAtOnce() {
        this.catalogGrants.put("rewind-bank", Map.of("bank", grants("bank", false)));
        final Optional<GrantRefusal> refused = this.refresher.refusal("rewind-bank", "bank", TELLER, INSERT, insert());
        assertThat(refused).hasValueSatisfying(refusal -> assertThat(refusal.message()).startsWith("E-SGC-122"));
        assertThat(this.proposals).containsExactly("grants rewind-bank/bank");
        this.recorded.put("rewind-bank/bank", new GrantSnapshot(grants("bank", true), NOW));
        assertThat(this.refresher.refusal("rewind-bank", "bank", TELLER, INSERT, insert())).isEmpty();
        assertThat(this.reads).hasSize(1);
    }

    // [utest -> dsn~grant-snapshot-as-events~1]
    @Test
    void readsAtOnceWhenTheSnapshotDoesNotKnowTheTableAndKeepsItWhenTheCatalogCannotTell() {
        this.recorded.put("rewind-bank/bank", new GrantSnapshot(new SchemaGrants("bank", List.of(), Map.of()), NOW));
        this.catalogGrants.put("rewind-bank", Map.of("bank", grants("bank", true)));
        assertThat(this.refresher.refusal("rewind-bank", "bank", TELLER, INSERT, insert())).isEmpty();
        assertThat(this.reads).hasSize(1);
        this.recorded.put("rewind-bank/bank", new GrantSnapshot(grants("bank", false), NOW.minusSeconds(61)));
        assertThat(this.refresher.refusal("rewind-bank", "bank", TELLER, INSERT, insert())).isEmpty();
        assertThat(this.reads).hasSize(2);
        this.recorded.put("rewind-bank/bank", new GrantSnapshot(new SchemaGrants("bank", List.of(), Map.of()), NOW));
        this.failing.add("rewind-bank");
        assertThat(this.refresher.refusal("rewind-bank", "bank", TELLER, INSERT, insert()))
                .hasValueSatisfying(refusal -> assertThat(refusal.message()).startsWith("E-SGC-125"));
    }

    // [utest -> dsn~grant-snapshot-as-events~1]
    @Test
    void aSchemaWhoseGrantsCannotBeReadIsNotKnown() {
        assertThat(this.refresher.refusal("rewind-bank", "bank", TELLER, INSERT, insert()))
                .hasValueSatisfying(refusal -> assertThat(refusal.message()).startsWith("E-SGC-125"));
        this.failing.add("rewind-bank");
        assertThat(this.refresher.refusal("rewind-bank", "bank", TELLER, INSERT, insert()))
                .hasValueSatisfying(refusal -> assertThat(refusal.sqlState()).isEqualTo("57P03"));
    }

    // [utest -> dsn~grant-snapshot-as-events~1]
    @Test
    void aWriteTheSnapshotRefusesIsTakenOnceAFreshReadShowsTheGrant() {
        this.recorded.put("rewind-bank/bank", new GrantSnapshot(grants("bank", false), NOW));
        this.catalogGrants.put("rewind-bank", Map.of("bank", grants("bank", true)));
        assertThat(this.refresher.refusal("rewind-bank", "bank", TELLER, INSERT, insert())).isEmpty();
        assertThat(this.reads).hasSize(1);
        assertThat(this.proposals).containsExactly("grants rewind-bank/bank");
    }

    // [utest -> dsn~grant-snapshot-as-events~1]
    @Test
    void aSchemaIsReadAgainForARefusalAtMostOncePerMinimumInterval() {
        this.recorded.put("rewind-bank/bank", new GrantSnapshot(grants("bank", false), NOW));
        this.catalogGrants.put("rewind-bank", Map.of("bank", grants("bank", false)));
        assertThat(this.refresher.refusal("rewind-bank", "bank", TELLER, INSERT, insert()))
                .hasValueSatisfying(refusal -> assertThat(refusal.message()).startsWith("E-SGC-122"));
        this.now = NOW.plusMillis(999);
        assertThat(this.refresher.refusal("rewind-bank", "bank", TELLER, INSERT, insert()))
                .hasValueSatisfying(refusal -> assertThat(refusal.message()).startsWith("E-SGC-122"));
        assertThat(this.reads).hasSize(1);
        this.now = NOW.plusSeconds(1);
        this.catalogGrants.put("rewind-bank", Map.of("bank", grants("bank", true)));
        assertThat(this.refresher.refusal("rewind-bank", "bank", TELLER, INSERT, insert())).isEmpty();
        assertThat(this.reads).hasSize(2);
    }

    // [utest -> dsn~grant-snapshot-as-events~1]
    @Test
    void aFailedFreshReadKeepsTheSnapshotsRefusal() {
        this.recorded.put("rewind-bank/bank", new GrantSnapshot(grants("bank", false), NOW));
        this.failing.add("rewind-bank");
        assertThat(this.refresher.refusal("rewind-bank", "bank", TELLER, INSERT, insert()))
                .hasValueSatisfying(refusal -> {
                    assertThat(refusal.sqlState()).isEqualTo("42501");
                    assertThat(refusal.message()).startsWith("E-SGC-122");
                });
        assertThat(this.reads).hasSize(1);
        assertThat(this.proposals).isEmpty();
    }

    // [utest -> dsn~grant-snapshot-as-events~1]
    @Test
    void aWriteThatComesWhileAFreshReadRunsWaitsForIt() throws Exception {
        this.recorded.put("rewind-bank/bank", new GrantSnapshot(grants("bank", false), NOW));
        this.catalogGrants.put("rewind-bank", Map.of("bank", grants("bank", true)));
        this.readReleased = new CountDownLatch(1);
        final CompletableFuture<Optional<GrantRefusal>> first = CompletableFuture.supplyAsync(
                () -> this.refresher.refusal("rewind-bank", "bank", TELLER, INSERT, insert()));
        assertThat(this.readStarted.await(5, TimeUnit.SECONDS)).isTrue();
        final CompletableFuture<Optional<GrantRefusal>> second = CompletableFuture.supplyAsync(
                () -> this.refresher.refusal("rewind-bank", "bank", TELLER, INSERT, insert()));
        this.readReleased.countDown();
        assertThat(first.get(5, TimeUnit.SECONDS)).isEmpty();
        assertThat(second.get(5, TimeUnit.SECONDS)).isEmpty();
        assertThat(this.reads).hasSize(1);
    }

    @Test
    void aRefusalForAnotherReasonThanAMissingPrivilegeIsNotReadAgain() {
        this.recorded.put("rewind-bank/bank", new GrantSnapshot(grants("bank", false), NOW));
        assertThat(this.refresher.refusal("rewind-bank", "bank", new SessionRole("teller", true), INSERT, insert()))
                .hasValueSatisfying(refusal -> assertThat(refusal.message()).startsWith("E-SGC-124"));
        assertThat(this.reads).isEmpty();
    }

    @Test
    void aStatementThatWritesNoTableIsNotDecided() {
        assertThat(this.refresher.refusal("rewind-bank", "bank", TELLER, "SELECT 1", StatementAnalysis.unrecognized()))
                .isEmpty();
        assertThat(this.reads).isEmpty();
    }
}
