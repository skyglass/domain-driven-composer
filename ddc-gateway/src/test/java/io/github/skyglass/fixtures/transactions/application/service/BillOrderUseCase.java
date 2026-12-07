package io.github.skyglass.fixtures.transactions.application.service;

import org.springframework.transaction.annotation.Transactional;

/** A use case that keeps ADR-19. */
public class BillOrderUseCase {
    /** Bills an order in one transaction. */
    @Transactional
    public void bill() {
        // the fixture only needs the shape
    }
}
