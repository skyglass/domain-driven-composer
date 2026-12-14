package io.github.skyglass.ddc.gateway.writeintake.internal.adapter.catalog;

import java.lang.System.Logger.Level;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.jmolecules.architecture.hexagonal.SecondaryAdapter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import io.github.skyglass.ddc.database.spi.ProviderException;
import io.github.skyglass.ddc.database.spi.StructureCatalog.ColumnType;
import io.github.skyglass.ddc.database.spi.StructureCatalog.FunctionArity;
import io.github.skyglass.ddc.database.spi.StructureCatalog.RelationStructure;
import io.github.skyglass.ddc.database.spi.StructureCatalog.TypeAssignments;
import io.github.skyglass.ddc.errors.ErrorMessage;
import io.github.skyglass.ddc.gateway.BackgroundWork;
import io.github.skyglass.ddc.gateway.ReferenceCatalogs;
import io.github.skyglass.ddc.gateway.ReferenceCatalogs.CatalogSession;
import io.github.skyglass.ddc.gateway.writeintake.application.port.CatalogStructures;
import io.github.skyglass.ddc.gateway.writeintake.domain.StructureLookup;
import io.github.skyglass.ddc.gateway.writeintake.domain.StructureView;
import io.micrometer.core.instrument.MeterRegistry;

/**
 * The structures of each reference database, read with its catalog login (ADR-206) on the shared executor (ADR-158),
 * and cached: derived, never a source of truth (ADR-52). A request waits for a read at most
 * {@code ddc.gateway.intake.metadata-wait}, and a name whose read takes longer or fails is unknown, which no check
 * judges.
 * One read per name runs at a time, and its waiters share it; a structure older than
 * {@code ddc.gateway.intake.structure-max-age} is read again, which catches DDL the DBA ran directly.
 */
@SecondaryAdapter
@Component
class CachedCatalogStructures implements CatalogStructures, AutoCloseable {
    static final String READS = "ddc.intake.structure.reads";
    private static final String SEPARATOR = "\u0000";

    private final System.Logger log = System.getLogger(CachedCatalogStructures.class.getName());
    private final Map<Key, Entry> entries = new ConcurrentHashMap<>();
    private final Map<String, Instant> refused = new ConcurrentHashMap<>();
    private final Map<String, CatalogSession> sessions = new ConcurrentHashMap<>();
    private final ReferenceCatalogs catalogs;
    private final Executor executor;
    private final MeterRegistry registry;
    private final Clock clock;
    private final Settings settings;

    @Autowired
    CachedCatalogStructures(final ReferenceCatalogs catalogs, final BackgroundWork background,
            final MeterRegistry registry, @Value("${ddc.gateway.intake.metadata-wait:1s}") final Duration metadataWait,
            @Value("${ddc.gateway.intake.unknown-name-ttl:10s}") final Duration unknownNameTtl,
            @Value("${ddc.gateway.intake.structure-max-age:60s}") final Duration maxAge) {
        this(catalogs, background.executor(), registry, Clock.systemUTC(),
                new Settings(metadataWait, unknownNameTtl, maxAge));
    }

    CachedCatalogStructures(final ReferenceCatalogs catalogs, final Executor executor, final MeterRegistry registry,
            final Clock clock, final Settings settings) {
        this.catalogs = catalogs;
        this.executor = executor;
        this.registry = registry;
        this.clock = clock;
        this.settings = settings;
    }

    /**
     * How long a request waits for the catalog, how long a refused name is remembered, and how old a cached structure
     * may become.
     *
     * @param metadataWait   the longest wait of a request for a read
     * @param unknownNameTtl how long a refused name is not read again
     * @param maxAge         the age after which a structure is read again
     */
    record Settings(Duration metadataWait, Duration unknownNameTtl, Duration maxAge) {
    }

    /** Opens the catalog sessions in the background at startup, without delaying or failing it. */
    @EventListener(ApplicationReadyEvent.class)
    void preload() {
        this.catalogs.references().forEach(reference -> this.executor.execute(() -> session(reference)));
    }

    @Override
    public StructureView view(final String reference) {
        return new View(reference, this.clock.instant(), null);
    }

    @Override
    public StructureView readAgain(final StructureView view) {
        final View first = (View) view;
        return new View(first.reference, this.clock.instant(), first.taken);
    }

    @Override
    public boolean recentlyRefused(final String reference, final String name) {
        final Instant at = this.refused.get(reference + SEPARATOR + name);
        return at != null && at.plus(this.settings.unknownNameTtl()).isAfter(this.clock.instant());
    }

    @Override
    public void refused(final String reference, final String name) {
        this.refused.put(reference + SEPARATOR + name, this.clock.instant());
    }

    @Override
    public void forget(final String reference, final Set<String> schemas) {
        this.entries.keySet().removeIf(key -> key.reference().equals(reference) && schemas.contains(key.schema()));
        this.refused.keySet().removeIf(name -> name.startsWith(reference + SEPARATOR));
    }

    @Override
    public void close() {
        this.sessions.values().forEach(open -> open.session().close());
        this.sessions.clear();
    }

    private Optional<CatalogSession> session(final String reference) {
        final CatalogSession existing = this.sessions.get(reference);
        if (existing != null) {
            return Optional.of(existing);
        }
        try {
            final Optional<CatalogSession> opened = this.catalogs.open(reference);
            opened.ifPresent(open -> {
                final CatalogSession raced = this.sessions.putIfAbsent(reference, open);
                if (raced != null) {
                    open.session().close();
                }
            });
            return opened.map(open -> this.sessions.get(reference));
        } catch (final ProviderException exception) {
            cannotRead(reference, exception);
            return Optional.empty();
        }
    }

    private void cannotRead(final String reference, final Exception exception) {
        this.log.log(Level.WARNING, () -> ErrorMessage.warning("W-DDC-90")
                .message("The gateway cannot read the structures of reference {{reference}}: {{reason}}.", reference,
                        exception.getMessage())
                .mitigation("Check the catalog login of the reference; until it works, the intake checks pass every "
                        + "write, and the database decides.")
                .toString());
    }

    /** What a lookup asks the catalog. */
    enum Kind {
        RELATION, FUNCTIONS, TYPE, ASSIGNMENTS
    }

    /**
     * One name of one reference's catalog.
     *
     * @param reference the reference
     * @param kind      what is looked up
     * @param schema    the schema
     * @param name      the name
     */
    record Key(String reference, Kind kind, String schema, String name) {
    }

    /**
     * A read of the catalog, done or running.
     *
     * @param value  the read's result
     * @param readAt when it started
     */
    private record Entry(CompletableFuture<StructureLookup<?>> value, Instant readAt) {
        boolean fresh(final Instant now, final Instant readBefore, final Duration maxAge) {
            if (!this.value.isDone()) {
                return true;
            }
            final boolean failed = this.value.isCompletedExceptionally()
                    || this.value.getNow(null) instanceof StructureLookup.Unknown;
            return !failed && this.readAt.plus(maxAge).isAfter(now)
                    && (readBefore == null || !this.readAt.isBefore(readBefore));
        }
    }

    /** The structures of one reference, as one check reads them. */
    private final class View implements StructureView {
        private final String reference;
        private final Instant taken;
        private final Instant readBefore;

        View(final String reference, final Instant taken, final Instant readBefore) {
            this.reference = reference;
            this.taken = taken;
            this.readBefore = readBefore;
        }

        @Override
        public StructureLookup<RelationStructure> relation(final String schema, final String name) {
            return lookup(new Key(this.reference, Kind.RELATION, schema, name), this.readBefore);
        }

        @Override
        public StructureLookup<List<FunctionArity>> functions(final String schema, final String name) {
            return lookup(new Key(this.reference, Kind.FUNCTIONS, schema, name), this.readBefore);
        }

        @Override
        public StructureLookup<Boolean> type(final String schema, final String name) {
            return lookup(new Key(this.reference, Kind.TYPE, schema, name), this.readBefore);
        }

        @Override
        public StructureLookup<TypeAssignments> assignments() {
            return lookup(new Key(this.reference, Kind.ASSIGNMENTS, "", ""), this.readBefore);
        }

        @Override
        public Optional<String> literalRefusal(final ColumnType column, final String literal) {
            return Optional.ofNullable(CachedCatalogStructures.this.sessions.get(this.reference))
                    .flatMap(open -> open.catalog().literalRefusal(column, literal));
        }

        private StructureLookup<?> read(final Key key) {
            final Optional<CatalogSession> open = session(key.reference());
            if (open.isEmpty()) {
                return StructureLookup.unknown();
            }
            synchronized (open.get()) {
                try {
                    return switch (key.kind()) {
                        case RELATION -> relation(key, open.get());
                        case FUNCTIONS -> {
                            final List<FunctionArity> arities = open.get().catalog().functions(open.get().session(),
                                    key.schema(), key.name());
                            yield arities.isEmpty() ? StructureLookup.missing() : StructureLookup.found(arities);
                        }
                        case TYPE -> open.get().catalog().typeExists(open.get().session(), key.schema(), key.name())
                                ? StructureLookup.found(Boolean.TRUE)
                                : StructureLookup.missing();
                        case ASSIGNMENTS -> open.get().catalog().assignments(open.get().session())
                                .<StructureLookup<?>>map(StructureLookup::found).orElseGet(StructureLookup::unknown);
                    };
                } catch (final ProviderException | RuntimeException exception) {
                    CachedCatalogStructures.this.sessions.remove(key.reference(), open.get());
                    open.get().session().close();
                    cannotRead(key.reference(), exception);
                    return StructureLookup.unknown();
                }
            }
        }

        private StructureLookup<RelationStructure> relation(final Key key, final CatalogSession open)
                throws ProviderException {
            CachedCatalogStructures.this.registry.counter(READS, "reference", key.reference(), "relation",
                    key.schema() + "." + key.name()).increment();
            return open.catalog().relation(open.session(), key.schema(), key.name())
                    .<StructureLookup<RelationStructure>>map(StructureLookup::found)
                    .orElseGet(StructureLookup::missing);
        }

        @SuppressWarnings("unchecked")
        private <T> StructureLookup<T> lookup(final Key key, final Instant readBefore) {
            final CachedCatalogStructures cache = CachedCatalogStructures.this;
            final Instant now = cache.clock.instant();
            final Entry entry = cache.entries.compute(key, (ignored, current) -> current != null
                    && current.fresh(now, readBefore, cache.settings.maxAge()) ? current
                            : new Entry(CompletableFuture.supplyAsync(() -> read(key), cache.executor), now));
            try {
                return (StructureLookup<T>) entry.value().get(cache.settings.metadataWait().toMillis(),
                        TimeUnit.MILLISECONDS);
            } catch (final InterruptedException _) {
                Thread.currentThread().interrupt();
                return StructureLookup.unknown();
            } catch (final ExecutionException | TimeoutException _) {
                return StructureLookup.unknown();
            }
        }
    }
}
