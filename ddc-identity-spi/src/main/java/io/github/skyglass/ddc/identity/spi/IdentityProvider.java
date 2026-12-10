package io.github.skyglass.ddc.identity.spi;

/** An OpenID Connect identity provider: it checks clients' access tokens and issues a client's token for its secret. */
public interface IdentityProvider extends TokenValidator, ClientCredentials {
}
