package net.skycomposer.sgc.database.spi;

import java.util.Objects;

/**
 * The role a session's statements run as, as PostgreSQL answers it: the role the client logged in as, and whether the
 * session runs as another role since, after {@code SET ROLE} or {@code SET SESSION AUTHORIZATION}, or may do so because
 * the gateway could not ask (decide-asynchronous-writes-by-grant-snapshots).
 *
 * @param login   the role the client logged in as, PostgreSQL's {@code session_user} right after the login
 * @param changed whether the session may run as another role than its login
 */
public record SessionRole(String login, boolean changed) {

    /** Validates the role. */
    public SessionRole {
        Objects.requireNonNull(login, "login must not be null");
    }

    /**
     * @param login the role the client logged in as
     * @return the session's role while it runs as its login
     */
    public static SessionRole of(final String login) {
        return new SessionRole(login, false);
    }

    /**
     * @param login       the role the client logged in as
     * @param sessionUser PostgreSQL's {@code session_user} now
     * @param currentUser PostgreSQL's {@code current_user} now
     * @return the session's role, changed when either differs from the login
     */
    public static SessionRole of(final String login, final String sessionUser, final String currentUser) {
        return new SessionRole(login, !login.equals(sessionUser) || !login.equals(currentUser));
    }

    /** @return the same login, marked as possibly running as another role */
    public SessionRole uncertain() {
        return new SessionRole(this.login, true);
    }
}
