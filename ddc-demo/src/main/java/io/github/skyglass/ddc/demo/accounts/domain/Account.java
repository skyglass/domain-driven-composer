package io.github.skyglass.ddc.demo.accounts.domain;

import java.math.BigDecimal;

import io.github.skyglass.ddc.model.Aggregate;
import io.github.skyglass.ddc.model.AggregateId;
import io.github.skyglass.ddc.model.Field;

/**
 * A customer's account of Rewind Bank, described by hand with the composer's annotations. Its commands, its rules, and
 * its repository come with later issues.
 */
@Aggregate("account")
public class Account {
    @AggregateId
    private String accountId;

    @Field
    private String owner;

    @Field(type = "DECIMAL(12,2)")
    private BigDecimal balance;

    @Field(type = "DECIMAL(12,2)")
    private BigDecimal overdraftLimit;

    @Field
    private boolean needsDecision;

    /** @return the account's identity, such as {@code acc-42} */
    public String accountId() {
        return this.accountId;
    }

    /** @return the account's owner */
    public String owner() {
        return this.owner;
    }

    /** @return the current balance */
    public BigDecimal balance() {
        return this.balance;
    }

    /** @return how far the balance may go below zero */
    public BigDecimal overdraftLimit() {
        return this.overdraftLimit;
    }

    /** @return whether a person has to decide on the account */
    public boolean needsDecision() {
        return this.needsDecision;
    }
}
