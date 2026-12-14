package io.github.skyglass.ddc.identity.spi;

import java.util.Set;

/**
 * A client's account at the identity provider, as the gateway's admission sees it.
 *
 * @param name    the account's name, the database role a password login names
 * @param enabled whether the identity provider lets the account log in
 * @param roles   the identity provider's roles of the account
 */
public record ClientAccount(String name, boolean enabled, Set<String> roles) {
    /** Copies the roles. */
    public ClientAccount {
        roles = Set.copyOf(roles);
    }
}
