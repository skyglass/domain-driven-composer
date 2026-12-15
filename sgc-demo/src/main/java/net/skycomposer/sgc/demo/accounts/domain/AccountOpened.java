package net.skycomposer.sgc.demo.accounts.domain;

import net.skycomposer.sgc.model.DomainEvent;

/**
 * An account was opened for its owner.
 *
 * @param accountId the account's identity
 * @param owner     its owner
 */
@DomainEvent(aggregate = "account", channels = "ledger")
public record AccountOpened(String accountId, String owner) {
}
