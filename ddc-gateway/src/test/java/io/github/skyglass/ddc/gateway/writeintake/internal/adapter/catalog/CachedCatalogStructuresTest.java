package io.github.skyglass.ddc.gateway.writeintake.internal.adapter.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Executor;

import org.junit.jupiter.api.Test;

import io.github.skyglass.ddc.database.spi.ProviderException;
import io.github.skyglass.ddc.database.spi.ProviderSession;
import io.github.skyglass.ddc.database.spi.StructureCatalog;
import io.github.skyglass.ddc.gateway.ReferenceCatalogs;
import io.github.skyglass.ddc.gateway.writeintake.domain.StructureLookup;
import io.github.skyglass.ddc.gateway.writeintake.domain.StructureView;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

class CachedCatalogStructuresTest {
    private static final String BANK = "rewind-bank";
    private static final CachedCatalogStructures.Settings SETTINGS = new CachedCatalogStructures.Settings(
            Duration.ofMillis(50), Duration.ofSeconds(10), Duration.ofSeconds(60));

    private final FakeCatalog catalog = new FakeCatalog();
    private final ProviderSession session = mock(ProviderSession.class);
    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final MovingClock clock = new MovingClock();
    private final List<Runnable> queued = new ArrayList<>();
    private boolean hasLogin = true;
    private boolean loginRefused;
    private int opened;

    private final ReferenceCatalogs catalogs = new ReferenceCatalogs() {
        @Override
        public Optional<ReferenceCatalogs.CatalogSession> open(final String reference)
                throws ProviderException {
            if (CachedCatalogStructuresTest.this.loginRefused) {
                throw new ProviderException("28P01", "password authentication failed", null);
            }
            CachedCatalogStructuresTest.this.opened++;
            return CachedCatalogStructuresTest.this.hasLogin
                    ? Optional.of(new ReferenceCatalogs.CatalogSession(CachedCatalogStructuresTest.this.catalog,
                            CachedCatalogStructuresTest.this.session))
                    : Optional.empty();
        }

        @Override
        public List<String> references() {
            return List.of(BANK);
        }
    };

    private CachedCatalogStructures structures(final Executor executor) {
        return new CachedCatalogStructures(this.catalogs, executor, this.registry, this.clock, SETTINGS);
    }

    private CachedCatalogStructures structures() {
        return structures(Runnable::run);
    }

    private double reads() {
        return this.registry.counter(CachedCatalogStructures.READS, "reference", BANK, "relation",
                "transfers.transfer").count();
    }

    @Test
    void aStructureIsReadOnceAndThenServedFromTheCache() {
        final CachedCatalogStructures structures = structures();
        this.catalog.columns.put("transfers.transfer", Set.of("id", "amount"));
        assertThat(structures.view(BANK).relation("transfers", "transfer")).isEqualTo(StructureLookup.found(
                new StructureCatalog.RelationStructure("transfers", "transfer", Set.of("id", "amount"), Set.of())));
        assertThat(structures.view(BANK).relation("transfers", "transfer")).isInstanceOf(StructureLookup.Found.class);
        assertThat(reads()).isEqualTo(1);
        assertThat(this.opened).isEqualTo(1);
    }

    // [utest -> dsn~intake-refuses-only-what-the-database-certainly-refuses~1]
    @Test
    void readingAgainReadsWhatWasCachedBeforeTheFirstViewOnce() {
        final CachedCatalogStructures structures = structures();
        this.catalog.columns.put("transfers.transfer", Set.of("id"));
        structures.view(BANK).relation("transfers", "transfer");
        this.clock.advance(Duration.ofSeconds(1));
        final StructureView first = structures.view(BANK);
        this.catalog.columns.put("transfers.transfer", Set.of("id", "note"));
        assertThat(((StructureLookup.Found<StructureCatalog.RelationStructure>) first.relation("transfers",
                "transfer")).value().columns()).containsExactly("id");
        this.clock.advance(Duration.ofSeconds(1));
        final StructureView again = structures.readAgain(first);
        assertThat(((StructureLookup.Found<StructureCatalog.RelationStructure>) again.relation("transfers",
                "transfer")).value().columns()).containsExactlyInAnyOrder("id", "note");
        again.relation("transfers", "transfer");
        assertThat(reads()).isEqualTo(2);
    }

    @Test
    void aNameReadDuringTheFirstViewIsNotReadAgain() {
        final CachedCatalogStructures structures = structures();
        final StructureView first = structures.view(BANK);
        assertThat(first.relation("transfers", "transfr")).isInstanceOf(StructureLookup.Missing.class);
        structures.readAgain(first).relation("transfers", "transfr");
        assertThat(this.catalog.reads).containsExactly("relation transfers.transfr");
    }

    @Test
    void aStructureOlderThanItsMaximumAgeIsReadAgain() {
        final CachedCatalogStructures structures = structures();
        structures.view(BANK).relation("transfers", "transfer");
        this.clock.advance(Duration.ofSeconds(61));
        structures.view(BANK).relation("transfers", "transfer");
        assertThat(reads()).isEqualTo(2);
    }

    @Test
    void aReadSlowerThanTheWaitIsUnknownAndItsWaitersShareIt() {
        final CachedCatalogStructures structures = structures(this.queued::add);
        assertThat(structures.view(BANK).relation("transfers", "transfer")).isInstanceOf(
                StructureLookup.Unknown.class);
        assertThat(structures.view(BANK).relation("transfers", "transfer")).isInstanceOf(
                StructureLookup.Unknown.class);
        assertThat(this.queued).hasSize(1);
        this.queued.getFirst().run();
        assertThat(structures.view(BANK).relation("transfers", "transfer")).isInstanceOf(
                StructureLookup.Missing.class);
    }

    @Test
    void functionsAndTypesAreLookedUp() {
        final CachedCatalogStructures structures = structures();
        this.catalog.functions.put("pg_catalog.round", List.of(new StructureCatalog.FunctionArity(2, 1, false)));
        this.catalog.types.add("pg_catalog.numeric");
        final StructureView view = structures.view(BANK);
        assertThat(view.functions("pg_catalog", "round")).isInstanceOf(StructureLookup.Found.class);
        assertThat(view.functions("pg_catalog", "roundd")).isInstanceOf(StructureLookup.Missing.class);
        assertThat(view.type("pg_catalog", "numeric")).isEqualTo(StructureLookup.found(Boolean.TRUE));
        assertThat(view.type("pg_catalog", "colour")).isInstanceOf(StructureLookup.Missing.class);
    }

    @Test
    void theAssignmentRulesAreReadOnceAndTheLiteralRulesComeFromTheOpenCatalog() {
        final CachedCatalogStructures structures = structures();
        final StructureCatalog.ColumnType integer = new StructureCatalog.ColumnType("pg_catalog", "int4",
                StructureCatalog.TypeCategory.NUMERIC, java.util.OptionalInt.empty());
        final StructureView before = structures.view(BANK);
        assertThat(before.literalRefusal(integer, "eleven")).isEmpty();
        this.catalog.assignments = Optional.of(new StructureCatalog.TypeAssignments(Set.of(), Set.of("int4")));
        assertThat(before.assignments()).isEqualTo(StructureLookup.found(this.catalog.assignments.get()));
        assertThat(structures.view(BANK).assignments()).isEqualTo(StructureLookup.found(this.catalog.assignments
                .get()));
        assertThat(this.catalog.assignmentReads).isEqualTo(1);
        assertThat(before.literalRefusal(integer, "eleven")).contains("22P02");
        this.catalog.assignments = Optional.empty();
        structures.forget(BANK, Set.of(""));
        assertThat(structures.view(BANK).assignments()).isInstanceOf(StructureLookup.Unknown.class);
    }

    // [utest -> dsn~catalog-login-without-data-rights~1]
    @Test
    void aReferenceWithoutACatalogLoginOrWithARefusedOneIsUnknownAndRetried() {
        this.hasLogin = false;
        final CachedCatalogStructures structures = structures();
        assertThat(structures.view(BANK).relation("transfers", "transfer")).isInstanceOf(
                StructureLookup.Unknown.class);
        this.hasLogin = true;
        this.loginRefused = true;
        assertThat(structures.view(BANK).relation("transfers", "transfer")).isInstanceOf(
                StructureLookup.Unknown.class);
        this.loginRefused = false;
        assertThat(structures.view(BANK).relation("transfers", "transfer")).isInstanceOf(
                StructureLookup.Missing.class);
    }

    @Test
    void aFailedReadIsUnknownAndClosesTheSession() {
        final CachedCatalogStructures structures = structures();
        this.catalog.failing = true;
        assertThat(structures.view(BANK).relation("transfers", "transfer")).isInstanceOf(
                StructureLookup.Unknown.class);
        verify(this.session).close();
        this.catalog.failing = false;
        assertThat(structures.view(BANK).relation("transfers", "transfer")).isInstanceOf(
                StructureLookup.Missing.class);
        assertThat(this.opened).isEqualTo(2);
    }

    @Test
    void forgettingASchemaReadsItsStructuresAgain() {
        final CachedCatalogStructures structures = structures();
        structures.view(BANK).relation("transfers", "transfer");
        structures.refused(BANK, "colour");
        structures.forget(BANK, Set.of("transfers"));
        structures.view(BANK).relation("transfers", "transfer");
        assertThat(reads()).isEqualTo(2);
        assertThat(structures.recentlyRefused(BANK, "colour")).isFalse();
    }

    @Test
    void aRefusedNameIsRememberedForItsTimeToLive() {
        final CachedCatalogStructures structures = structures();
        structures.refused(BANK, "colour");
        assertThat(structures.recentlyRefused(BANK, "colour")).isTrue();
        assertThat(structures.recentlyRefused(BANK, "note")).isFalse();
        this.clock.advance(Duration.ofSeconds(11));
        assertThat(structures.recentlyRefused(BANK, "colour")).isFalse();
    }

    @Test
    void thePreloadOpensTheCatalogSessionsAndCloseClosesThem() {
        final CachedCatalogStructures structures = structures();
        structures.preload();
        assertThat(this.opened).isEqualTo(1);
        structures.close();
        verify(this.session).close();
    }

    private static final class FakeCatalog implements StructureCatalog {
        private final Map<String, Set<String>> columns = new HashMap<>();
        private final Map<String, List<FunctionArity>> functions = new HashMap<>();
        private final Set<String> types = new java.util.HashSet<>();
        private final List<String> reads = new ArrayList<>();
        private boolean failing;
        private Optional<TypeAssignments> assignments = Optional.empty();
        private int assignmentReads;

        @Override
        public Optional<TypeAssignments> assignments(final ProviderSession session) {
            this.assignmentReads++;
            return this.assignments;
        }

        @Override
        public Optional<String> literalRefusal(final ColumnType column, final String literal) {
            return literal.equals("eleven") ? Optional.of("22P02") : Optional.empty();
        }

        @Override
        public boolean schemaExists(final ProviderSession session, final String schema) {
            return true;
        }

        @Override
        public Optional<RelationStructure> relation(final ProviderSession session, final String schema,
                final String name) throws ProviderException {
            if (this.failing) {
                throw new ProviderException("08003", "the connection is closed", null);
            }
            this.reads.add("relation " + schema + "." + name);
            return Optional.ofNullable(this.columns.get(schema + "." + name))
                    .map(names -> new RelationStructure(schema, name, names, Set.of()));
        }

        @Override
        public List<FunctionArity> functions(final ProviderSession session, final String schema, final String name) {
            return this.functions.getOrDefault(schema + "." + name, List.of());
        }

        @Override
        public boolean typeExists(final ProviderSession session, final String schema, final String name) {
            return this.types.contains(schema + "." + name);
        }
    }

    private static final class MovingClock extends Clock {
        private Instant now = Instant.parse("2026-12-14T10:00:00Z");

        void advance(final Duration duration) {
            this.now = this.now.plus(duration);
        }

        @Override
        public Instant instant() {
            return this.now;
        }

        @Override
        public java.time.ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(final java.time.ZoneId zone) {
            return this;
        }
    }
}
