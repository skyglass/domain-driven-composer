package io.github.skyglass.ddc.demo.transfers.domain;

import java.math.BigDecimal;

import io.github.skyglass.ddc.model.DomainEvent;
import io.github.skyglass.ddc.model.Field;

/**
 * A customer asked to transfer money between two accounts.
 *
 * @param transferId  the transfer's identity
 * @param fromAccount the account the money leaves
 * @param toAccount   the account the money goes to
 * @param amount      the amount, above zero
 */
@DomainEvent(aggregate = "transfer", channels = "transfers")
public record TransferRequested(String transferId, String fromAccount, String toAccount,
        @Field(type = "DECIMAL(12,2)") BigDecimal amount) {
}
