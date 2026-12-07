package io.github.skyglass.fixtures.hexagonal.sample.application.service;

import io.github.skyglass.ddc.ddd.ApplicationService;

/** A use case that reaches JDBC through a helper, which ADR-20 forbids. */
@ApplicationService
public class IndirectlyReachingUseCase {
    /** @param helper the helper that reaches JDBC */
    public void run(final IndirectHelper helper) {
        helper.connection();
    }
}
