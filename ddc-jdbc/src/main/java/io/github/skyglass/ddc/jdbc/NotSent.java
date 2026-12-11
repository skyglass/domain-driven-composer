package io.github.skyglass.ddc.jdbc;

import java.io.IOException;

/** The cause of a command that never left, because the connection was already lost: sending it again is safe. */
final class NotSent extends IOException {
    private static final long serialVersionUID = 1L;

    /** @param cause what ended the connection */
    NotSent(final Throwable cause) {
        super("The command was not sent: " + cause.getMessage(), cause);
    }
}
