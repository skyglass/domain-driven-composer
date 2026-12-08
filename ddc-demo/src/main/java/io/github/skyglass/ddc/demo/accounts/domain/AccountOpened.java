package io.github.skyglass.ddc.demo.accounts.domain;

import io.github.skyglass.ddc.model.DomainEvent;

/**
 * An account was opened for its owner.
 *
 * @param accountId the account's identity
 * @param owner     its owner
 */
@DomainEvent(aggregate = "account", channels = "ledger")
public record AccountOpened(String accountId, String owner) {
}
