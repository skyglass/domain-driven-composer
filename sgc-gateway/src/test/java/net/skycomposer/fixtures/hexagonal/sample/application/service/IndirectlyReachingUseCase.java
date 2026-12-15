package net.skycomposer.fixtures.hexagonal.sample.application.service;

import net.skycomposer.sgc.ddd.ApplicationService;

/** A use case that reaches JDBC through a helper, which ADR-20 forbids. */
@ApplicationService
public class IndirectlyReachingUseCase {
    /** @param helper the helper that reaches JDBC */
    public void run(final IndirectHelper helper) {
        helper.connection();
    }
}
