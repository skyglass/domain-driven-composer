package net.skycomposer.sgc.database.spi;

import java.security.cert.Certificate;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;

import javax.net.ssl.SSLContext;

import net.skycomposer.sgc.errors.ErrorMessage;

/** What the gateway decides for one client connection that a {@link WireProtocolServer} serves. */
public interface ProtocolSession {
    /** @return the TLS towards the reference database, which verifies its certificate and host name (ADR-161) */
    SSLContext referenceTls();

    /** @return the gateway's threads for the session's work, so the plugin starts none of its own (ADR-55) */
    Executor threads();

    /** @return how long connecting to the reference database and its login may take */
    Duration loginTimeout();

    /**
     * @param database the database the client's login names
     * @return the reference database the session connects to
     * @throws IllegalArgumentException with an error code if no reference can serve it
     */
    ReferenceEndpoint open(String database);

    /** @return every reference database, for a cancel request that names none */
    List<ReferenceEndpoint> references();

    /**
     * Decides a client's statement (ADR-177, ADR-149).
     *
     * @param statement  the statement, unbound when it arrives, bound when it runs after it was deferred
     * @param searchPath the session's schema and search path
     * @param reference  the reference the session is connected to
     * @return empty when it passes through; {@link GatewayAnswer.Refused} with its SQLSTATE, error code, and
     *         mitigation; {@link GatewayAnswer.Deferred} for an unbound statement the gateway answers when it runs;
     *         and for a bound one the gateway's answer, {@link GatewayAnswer.Accepted} for a write it took
     */
    Optional<GatewayAnswer> decide(ClientStatement statement, SessionSearchPath searchPath, String reference);

    /**
     * @param statement a statement as the client sent it
     * @return for one of the gateway's own statements, which never reaches the database (ADR-66), the columns of the
     *         rows it answers, none for a command; empty for any other statement
     */
    Optional<List<String>> describeGatewayStatement(String statement);

    /**
     * Answers one of the gateway's own statements (ADR-66, ADR-173).
     *
     * @param statement     the statement as the client sent it
     * @param sessionSchema the session's current schema
     * @param reference     the reference the session is connected to
     * @param session       the client's own session, for its facts and for work its grants decide
     * @return the answer, or empty when the statement is not the gateway's
     */
    Optional<GatewayAnswer> gatewayStatement(String statement, String sessionSchema, String reference,
            ClientSessionAccess session);

    /**
     * Admits a password login that the plugin relays to the database unchanged, before the database asks for the
     * password (ADR-145).
     *
     * @param user the user the client's startup message names
     * @return whether the login may go on, and the end of its session
     */
    default PasswordAdmission admitPasswordLogin(final String user) {
        return PasswordAdmission.admitted();
    }

    /**
     * Admits a password login of a role that the database lets log in only with a token: the password is the client's
     * access token, or the client's secret that the gateway exchanges for its token (ADR-58, ADR-61).
     *
     * @param user     the user the client's startup message names
     * @param password the password the client gave
     * @return the token to send to the database, or why the gateway refuses the login
     */
    default TokenAdmission admitTokenLogin(final String user, final String password) {
        return new TokenAdmission.Refused(ErrorMessage.error("E-SPI-1")
                .message("This gateway admits no token logins.")
                .mitigation("Log in with the role's database password, or ask the operator to configure the identity provider.")
                .toString());
    }

    /**
     * Leases the session before the plugin connects to the database (ADR-181).
     *
     * @return the session's lease, refused when the instance takes no more sessions
     */
    default SessionLease leaseSession() {
        return SessionLease.unbounded();
    }

    /**
     * Learns how a login ended, for the gateway's counters.
     *
     * @param kind     how the client logged in
     * @param accepted whether the login was accepted
     */
    default void loginEnded(final LoginKind kind, final boolean accepted) {
        // a gateway without counters learns nothing
    }

    /**
     * Learns the certificate a reference database presented, so that the gateway can tell whether it presents the same
     * certificate to its clients and holds that database's key (ADR-182).
     *
     * @param reference   the reference's name
     * @param certificate the database's own certificate, verified
     */
    default void referenceCertificate(final String reference, final Certificate certificate) {
        // a gateway that checks nothing learns nothing
    }
}
