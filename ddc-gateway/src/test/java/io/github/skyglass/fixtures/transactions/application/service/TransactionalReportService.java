package io.github.skyglass.fixtures.transactions.application.service;

import org.springframework.transaction.annotation.Transactional;

/** An application service that is not a use case but opens a transaction, which ADR-19 forbids. */
@Transactional
public class TransactionalReportService {
    /** Writes a report. */
    public void report() {
        // the fixture only needs the annotation
    }
}
