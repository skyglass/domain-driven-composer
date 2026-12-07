package io.github.skyglass.fixtures.transactions.application.service;

/** A use case that calls another use case, which ADR-19 forbids. */
public class ShipOrderUseCase {
    private final BillOrderUseCase billing = new BillOrderUseCase();

    /** Ships an order and bills it in the same request. */
    public void ship() {
        billing.bill();
    }
}
