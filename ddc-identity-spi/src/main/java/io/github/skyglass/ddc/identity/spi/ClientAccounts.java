package io.github.skyglass.ddc.identity.spi;

import java.util.Optional;

/** Looks a client's account up at the identity provider, for the admission of a login that carries no token. */
public interface ClientAccounts {
    /**
     * @param name the account's name
     * @return the account, or empty when the identity provider has no account of that name
     * @throws IdentityProviderUnavailableException when the identity provider cannot be asked
     */
    Optional<ClientAccount> account(String name) throws IdentityProviderUnavailableException;
}
