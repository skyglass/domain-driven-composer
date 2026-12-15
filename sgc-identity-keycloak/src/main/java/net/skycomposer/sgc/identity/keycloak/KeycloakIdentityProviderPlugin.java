package net.skycomposer.sgc.identity.keycloak;

import net.skycomposer.sgc.identity.spi.IdentityProvider;
import net.skycomposer.sgc.identity.spi.IdentityProviderPlugin;
import net.skycomposer.sgc.identity.spi.IdentityProviderSettings;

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
