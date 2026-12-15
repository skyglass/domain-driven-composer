package net.skycomposer.sgc.identity.spi;

/**
 * An OpenID Connect identity provider: it checks clients' access tokens, issues a client's token for its secret, and
 * looks a client's account up for the admission of a password login.
 */
public interface IdentityProvider extends TokenValidator, ClientCredentials, ClientAccounts {
}
