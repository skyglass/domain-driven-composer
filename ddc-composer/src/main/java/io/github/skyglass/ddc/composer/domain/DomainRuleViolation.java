package io.github.skyglass.ddc.composer.domain;

import io.github.skyglass.ddc.errors.ErrorMessage;

/**
 * A description of the domain model that breaks a rule of the domain schema, with the place it was found, such as
 * {@code Account} or {@code Account.notes}, and the message that says what to change (ADR-48).
 */
public final class DomainRuleViolation extends RuntimeException {
    private static final long serialVersionUID = 1L;

    private final String location;
    private final transient ErrorMessage error;

    /**
     * @param location the class, or the class and member, that breaks the rule
     * @param error    the message with its code and mitigation
     */
    public DomainRuleViolation(final String location, final ErrorMessage error) {
        super(error.toString());
        this.location = location;
        this.error = error;
    }

    /** @return the class, or the class and member, that breaks the rule */
    public String location() {
        return this.location;
    }

    /** @return the message with its code and mitigation */
    public ErrorMessage error() {
        return this.error;
    }
}
