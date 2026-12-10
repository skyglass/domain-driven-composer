package io.github.skyglass.ddc.identity.spi;

/**
 * A pluggable identity provider, found with {@link java.util.ServiceLoader} (ADR-61): the gateway compiles against this
 * interface only, and an installation chooses the provider by its name.
 */
public interface IdentityProviderPlugin {
    /** @return the provider's name, such as {@code keycloak}, which {@code ddc.gateway.identity.provider} names */
    String name();

    /**
     * @param settings the realm and how to reach it
     * @return the provider of that realm
     */
    IdentityProvider open(IdentityProviderSettings settings);
}
