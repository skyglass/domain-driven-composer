package io.github.skyglass.fixtures.transactions.application.service;

import org.springframework.transaction.support.TransactionTemplate;

/** A use case that opens a further transaction in code, which ADR-19 forbids. */
public class ProgrammaticTransactionUseCase {
    private final TransactionTemplate transactions;

    /** @param transactions the template it opens transactions with */
    public ProgrammaticTransactionUseCase(final TransactionTemplate transactions) {
        this.transactions = transactions;
    }

    /** Runs a second transaction. */
    public void run() {
        transactions.executeWithoutResult(status -> { });
    }
}
