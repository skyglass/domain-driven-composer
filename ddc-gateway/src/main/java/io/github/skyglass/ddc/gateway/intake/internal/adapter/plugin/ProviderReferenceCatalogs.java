package io.github.skyglass.ddc.gateway.intake.internal.adapter.plugin;

import java.util.List;
import java.util.Optional;

import org.jmolecules.architecture.hexagonal.SecondaryAdapter;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import io.github.skyglass.ddc.database.spi.DatabasePassword;
import io.github.skyglass.ddc.database.spi.DatabaseProvider;
import io.github.skyglass.ddc.database.spi.LoginCredentials;
import io.github.skyglass.ddc.database.spi.ProviderException;
import io.github.skyglass.ddc.database.spi.StructureCatalog;
import io.github.skyglass.ddc.gateway.ReferenceCatalogs;
import io.github.skyglass.ddc.gateway.SecretReference;
import io.github.skyglass.ddc.gateway.SecretStore;
import io.github.skyglass.ddc.gateway.intake.application.port.DatabaseProviderLoader;
import io.github.skyglass.ddc.gateway.intake.application.port.ProviderEndpoints;
import io.github.skyglass.ddc.gateway.intake.application.port.ReferenceDatabases;
import io.github.skyglass.ddc.gateway.intake.domain.ReferenceDatabase;

/**
 * Opens sessions with the catalog login of a configured reference through its provider (ADR-206), from
 * {@code ddc.gateway.references.<name>.catalog-user} and {@code catalog-password}, a secret reference.
 */
@SecondaryAdapter
@Component
class ProviderReferenceCatalogs implements ReferenceCatalogs {
    private final ReferenceDatabases databases;
    private final ProviderEndpoints endpoints;
    private final DatabaseProviderLoader providers;
    private final SecretStore secrets;
    private final Environment environment;

    ProviderReferenceCatalogs(final ReferenceDatabases databases, final ProviderEndpoints endpoints,
            final DatabaseProviderLoader providers, final SecretStore secrets, final Environment environment) {
        this.databases = databases;
        this.endpoints = endpoints;
        this.providers = providers;
        this.secrets = secrets;
        this.environment = environment;
    }

    // [impl -> dsn~catalog-login-without-data-rights~1]
    @Override
    public Optional<CatalogSession> open(final String reference) throws ProviderException {
        final Optional<CatalogLogin> login = CatalogLogin.of(this.environment, reference);
        final Optional<ReferenceDatabase> database = this.databases.find(reference);
        if (login.isEmpty() || database.isEmpty()) {
            return Optional.empty();
        }
        final Optional<DatabaseProvider> provider = this.providers.provider(database.get().provider());
        final Optional<StructureCatalog> catalog = provider.flatMap(DatabaseProvider::structureCatalog);
        if (catalog.isEmpty()) {
            return Optional.empty();
        }
        final DatabasePassword password = this.secrets.read(login.get().catalogPassword()).use(DatabasePassword::of);
        return Optional.of(new CatalogSession(catalog.get(), provider.get().open(this.endpoints.endpoint(database.get()),
                new LoginCredentials.Password(login.get().catalogUser(), password))));
    }

    @Override
    public List<String> references() {
        return this.databases.all().stream().map(ReferenceDatabase::name)
                .filter(name -> CatalogLogin.of(this.environment, name).isPresent()).sorted().toList();
    }

    /**
     * The catalog login of a reference.
     *
     * @param catalogUser     the login's user
     * @param catalogPassword the secret reference of its password
     */
    record CatalogLogin(String catalogUser, SecretReference catalogPassword) {
        static Optional<CatalogLogin> of(final Environment environment, final String reference) {
            final String prefix = "ddc.gateway.references." + reference + ".";
            final String user = environment.getProperty(prefix + "catalog-user");
            final String password = environment.getProperty(prefix + "catalog-password");
            return user == null || password == null ? Optional.empty()
                    : Optional.of(new CatalogLogin(user, SecretReference.parse(password)));
        }
    }
}
