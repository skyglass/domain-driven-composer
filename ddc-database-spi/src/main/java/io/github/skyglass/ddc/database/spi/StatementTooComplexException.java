package io.github.skyglass.ddc.database.spi;

/**
 * A statement nested deeper than the limit, refused before the parser runs (ADR-207), so that no statement can overflow
 * the parser's stack.
 */
public final class StatementTooComplexException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    private final int depth;
    private final int limit;

    /**
     * @param depth the depth the statement reaches, or more, when the scan stopped at the limit
     * @param limit the limit it exceeds
     */
    public StatementTooComplexException(final int depth, final int limit) {
        super("The statement is nested " + depth + " levels deep, more than the limit of " + limit + ".");
        this.depth = depth;
        this.limit = limit;
    }

    /** @return the depth the statement reaches */
    public int depth() {
        return this.depth;
    }

    /** @return the limit it exceeds */
    public int limit() {
        return this.limit;
    }
}
