package net.skycomposer.sgc.demo.transfers.domain;

import java.math.BigDecimal;

import net.skycomposer.sgc.model.DomainEvent;
import net.skycomposer.sgc.model.Field;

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
