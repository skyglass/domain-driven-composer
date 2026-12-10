package io.github.skyglass.ddc.gateway.intake.internal.adapter.plugin;

import java.security.CodeSource;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.ServiceConfigurationError;
import java.util.ServiceLoader;
import java.util.concurrent.ConcurrentHashMap;

import org.jmolecules.architecture.hexagonal.SecondaryAdapter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import io.github.skyglass.ddc.database.spi.DatabaseProvider;
import io.github.skyglass.ddc.gateway.intake.application.port.DatabaseProviderLoader;
import io.github.skyglass.ddc.gateway.intake.domain.ProviderDiscovery;

/**
 * Finds the database providers on the gateway's class path with {@link ServiceLoader} (ADR-56, ADR-151), so that a
 * provider's jar put beside the gateway is found without a change of the gateway.
 */
@SecondaryAdapter
@Component
class ServiceLoaderDatabaseProviders implements DatabaseProviderLoader {
    /** More entries than any installation has: a loader that keeps failing cannot loop forever. */
    private static final int MOST_ENTRIES = 1_000;
    private final ClassLoader classLoader;
    private final Map<String, DatabaseProvider> loaded = new ConcurrentHashMap<>();

    @Autowired
    ServiceLoaderDatabaseProviders() {
        this(Thread.currentThread().getContextClassLoader());
    }

    /** @param classLoader where the providers are installed */
    ServiceLoaderDatabaseProviders(final ClassLoader classLoader) {
        this.classLoader = classLoader;
    }

    // [impl -> dsn~pluggable-database-providers~1]
    @Override
    public List<ProviderDiscovery> discover() {
        final List<ProviderDiscovery> discoveries = new ArrayList<>();
        final Iterator<DatabaseProvider> providers = ServiceLoader.load(DatabaseProvider.class, this.classLoader)
                .iterator();
        for (int entry = 0; entry < MOST_ENTRIES; entry++) {
            try {
                if (!providers.hasNext()) {
                    break;
                }
                final DatabaseProvider provider = providers.next();
                this.loaded.putIfAbsent(provider.name(), provider);
                discoveries.add(new ProviderDiscovery.Found(provider.name(), source(provider)));
            } catch (final ServiceConfigurationError | LinkageError | RuntimeException error) {
                discoveries.add(new ProviderDiscovery.Broken(reason(error)));
            }
        }
        return discoveries;
    }

    @Override
    public Optional<DatabaseProvider> provider(final String name) {
        if (this.loaded.isEmpty()) {
            discover();
        }
        return Optional.ofNullable(this.loaded.get(name));
    }

    private static String reason(final Throwable error) {
        final Throwable cause = error.getCause();
        return cause == null ? String.valueOf(error.getMessage()) : error.getMessage() + ", because " + cause;
    }

    private static String source(final DatabaseProvider provider) {
        final CodeSource code = provider.getClass().getProtectionDomain().getCodeSource();
        return provider.getClass().getName() + (code == null ? "" : " in " + code.getLocation());
    }
}
