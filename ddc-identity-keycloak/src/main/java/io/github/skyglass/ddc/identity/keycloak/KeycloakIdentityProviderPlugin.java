package io.github.skyglass.ddc.identity.keycloak;

import io.github.skyglass.ddc.identity.spi.IdentityProvider;
import io.github.skyglass.ddc.identity.spi.IdentityProviderPlugin;
import io.github.skyglass.ddc.identity.spi.IdentityProviderSettings;

/** Keycloak as the gateway's identity provider (ADR-61), named {@code keycloak}. */
public final class KeycloakIdentityProviderPlugin implements IdentityProviderPlugin {
    @Override
    public String name() {
        return "keycloak";
    }

    @Override
    public IdentityProvider open(final IdentityProviderSettings settings) {
        return new KeycloakIdentityProvider(settings.issuer(), settings.realm(), settings.tls(),
                settings.databaseScope(), settings.clock(), settings.admission());
    }
}
