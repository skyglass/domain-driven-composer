package io.github.skyglass.ddc.demo.accounts.domain;

import java.math.BigDecimal;

import io.github.skyglass.ddc.model.DomainEvent;
import io.github.skyglass.ddc.model.Field;

/**
 * Money was deposited into an account.
 *
 * @param accountId the account's identity
 * @param amount    the deposited amount, above zero
 */
@DomainEvent(aggregate = "account", channels = "ledger")
public record MoneyDeposited(String accountId, @Field(type = "DECIMAL(12,2)") BigDecimal amount) {
}
