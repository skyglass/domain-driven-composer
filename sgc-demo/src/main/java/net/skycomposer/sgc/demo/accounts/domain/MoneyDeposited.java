package net.skycomposer.sgc.demo.accounts.domain;

import java.math.BigDecimal;

import net.skycomposer.sgc.model.DomainEvent;
import net.skycomposer.sgc.model.Field;

/**
 * Money was deposited into an account.
 *
 * @param accountId the account's identity
 * @param amount    the deposited amount, above zero
 */
@DomainEvent(aggregate = "account", channels = "ledger")
public record MoneyDeposited(String accountId, @Field(type = "DECIMAL(12,2)") BigDecimal amount) {
}
