package io.github.skyglass.ddc.demo.transfers.domain;

import java.math.BigDecimal;

import io.github.skyglass.ddc.model.Aggregate;
import io.github.skyglass.ddc.model.AggregateId;
import io.github.skyglass.ddc.model.Field;

/**
 * A transfer of money between two accounts of Rewind Bank, described by hand with the composer's annotations. Its
 * commands, its rules, its process, and its repository come with later issues.
 */
@Aggregate("transfer")
public class Transfer {
    @AggregateId
    private String transferId;

    @Field
    private String fromAccount;

    @Field
    private String toAccount;

    @Field(type = "DECIMAL(12,2)")
    private BigDecimal amount;

    @Field
    private String status;

    /** @return the transfer's identity */
    public String transferId() {
        return this.transferId;
    }

    /** @return the account the money leaves */
    public String fromAccount() {
        return this.fromAccount;
    }

    /** @return the account the money goes to */
    public String toAccount() {
        return this.toAccount;
    }

    /** @return the transferred amount, above zero */
    public BigDecimal amount() {
        return this.amount;
    }

    /** @return where the transfer stands: requested, completed, or failed */
    public String status() {
        return this.status;
    }
}
