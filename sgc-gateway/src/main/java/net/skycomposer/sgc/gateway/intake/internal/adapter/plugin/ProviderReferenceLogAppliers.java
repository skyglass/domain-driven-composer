package net.skycomposer.sgc.gateway.intake.internal.adapter.plugin;

import java.util.Optional;

import org.jmolecules.architecture.hexagonal.SecondaryAdapter;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import net.skycomposer.sgc.database.spi.DatabasePassword;
import net.skycomposer.sgc.database.spi.DatabaseProvider;
import net.skycomposer.sgc.database.spi.LogApplier;
import net.skycomposer.sgc.database.spi.LoginCredentials;
import net.skycomposer.sgc.database.spi.ProviderException;
import net.skycomposer.sgc.gateway.ReferenceLogAppliers;
import net.skycomposer.sgc.gateway.SecretReference;
import net.skycomposer.sgc.gateway.SecretStore;
import net.skycomposer.sgc.gateway.intake.application.port.DatabaseProviderLoader;
import net.skycomposer.sgc.gateway.intake.application.port.ProviderEndpoints;
import net.skycomposer.sgc.gateway.intake.application.port.ReferenceDatabases;
import net.skycomposer.sgc.gateway.intake.domain.ReferenceDatabase;

/**
 * Opens an apply session of a reference's apply login, {@code sgc.gateway.references.<name>.apply-user} with the
 * secret of {@code apply-password}, on the apply schema of {@code sgc.gateway.buffer.apply.schema}.
 */
@SecondaryAdapter
@Component
class ProviderReferenceLogAppliers implements ReferenceLogAppliers {
    private final ReferenceDatabases databases;
    private final ProviderEndpoints endpoints;
    private final DatabaseProviderLoader providers;
    private final SecretStore secrets;
    private final Environment environment;

    ProviderReferenceLogAppliers(final ReferenceDatabases databases, final ProviderEndpoints endpoints,
            final DatabaseProviderLoader providers, final SecretStore secrets, final Environment environment) {
        this.databases = databases;
        this.endpoints = endpoints;
        this.providers = providers;
        this.secrets = secrets;
        this.environment = environment;
    }

    // [impl -> dsn~buffered-asynchronous-writes~1]
    @Override
    public Optional<LogApplier.ApplySession> open(final String reference) throws ProviderException {
        final String prefix = "sgc.gateway.references." + reference + ".";
        final String user = this.environment.getProperty(prefix + "apply-user");
        final String password = this.environment.getProperty(prefix + "apply-password");
        final Optional<ReferenceDatabase> database = this.databases.find(reference);
        if (user == null || password == null || database.isEmpty()) {
            return Optional.empty();
        }
        final Optional<LogApplier> applier = this.providers.provider(database.get().provider())
                .flatMap(DatabaseProvider::logApplier);
        if (applier.isEmpty()) {
            return Optional.empty();
        }
        final DatabasePassword secret = this.secrets.read(SecretReference.parse(password)).use(DatabasePassword::of);
        return Optional.of(applier.get().open(this.endpoints.endpoint(database.get()),
                new LoginCredentials.Password(user, secret),
                this.environment.getProperty("sgc.gateway.buffer.apply.schema", "sgc_apply")));
    }
}
