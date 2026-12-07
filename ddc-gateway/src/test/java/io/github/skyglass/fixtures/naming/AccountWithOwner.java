package io.github.skyglass.fixtures.naming;

/** Breaks ADR-23 with a preposition in its name and a constant in camel case. */
public final class AccountWithOwner {
    /** A constant in camel case. */
    public static final int maxRetries = 3;

    private AccountWithOwner() {
    }
}
