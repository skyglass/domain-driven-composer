package io.github.skyglass.ddc.gateway.bdd.access.loginwithanopenidtoken.tokenloginadmitter;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

import io.github.skyglass.ddc.database.spi.ProtocolStreams;
import io.github.skyglass.ddc.gateway.access.StandInIdentityProvider;

/**
 * A stand-in of PostgreSQL 18 with its OpenID validator, as far as a token login goes: it offers SASL
 * {@code OAUTHBEARER} to the roles the DBA lets log in with tokens, and accepts a token that is the realm's, has not
 * expired, carries the database's scope, and whose subject the DBA mapped to the role ({@code pg_ident.conf}); it
 * refuses every other one as PostgreSQL does. The real database is proven by {@code TokenLoginThroughTheGatewayIT}.
 */
final class StandInDatabase {
    private final StandInIdentityProvider realm;
    private final Supplier<Instant> clock;
    private final Set<String> tokenRoles = new HashSet<>();
    private final Map<String, String> roleBySubject = new HashMap<>();
    private final ByteArrayOutputStream received = new ByteArrayOutputStream();
    private Optional<String> sessionRole = Optional.empty();

    StandInDatabase(final StandInIdentityProvider realm, final Supplier<Instant> clock) {
        this.realm = realm;
        this.clock = clock;
    }

    void letLogInWithTokens(final String role) {
        this.tokenRoles.add(role);
    }

    void map(final String subject, final String role) {
        this.roleBySubject.put(subject, role);
    }

    /**
     * @param role the role the client's startup message names
     * @return the database's side of a connection whose startup message names the role
     */
    ProtocolStreams connectionOf(final String role) {
        if (!this.tokenRoles.contains(role)) {
            throw new IllegalStateException("The stand-in serves only the logins of token roles, not of " + role + ".");
        }
        final ByteArrayOutputStream offer = new ByteArrayOutputStream();
        offer.writeBytes(ByteBuffer.allocate(Integer.BYTES).putInt(10).array());
        offer.writeBytes("OAUTHBEARER".getBytes(StandardCharsets.US_ASCII));
        offer.write(0);
        offer.write(0);
        return new ProtocolStreams(new DataInputStream(new Answers(message('R', offer.toByteArray()), role)),
                this.received);
    }

    /** @return whether a token reached the database */
    boolean receivedAToken() {
        return this.received.size() > 0;
    }

    /**
     * @param text a credential
     * @return whether it reached the database
     */
    boolean received(final String text) {
        return this.received.toString(StandardCharsets.UTF_8).contains(text);
    }

    /** @return the role of the session the database opened, if it opened one */
    Optional<String> sessionRole() {
        return this.sessionRole;
    }

    private byte[] answer(final String role) {
        final String token = bearerToken(this.received.toByteArray());
        final StandInIdentityProvider.Token claims = this.realm.claims(token);
        if (claims != null && claims.expiry().isAfter(this.clock.get())
                && claims.scopes().contains(StandInIdentityProvider.DATABASE_SCOPE)
                && role.equals(this.roleBySubject.get(claims.subject()))) {
            this.sessionRole = Optional.of(role);
            final ByteArrayOutputStream accepted = new ByteArrayOutputStream();
            accepted.writeBytes(message('R', ByteBuffer.allocate(Integer.BYTES).putInt(0).array()));
            accepted.writeBytes(message('Z', new byte[] { 'I' }));
            return accepted.toByteArray();
        }
        final ByteArrayOutputStream error = new ByteArrayOutputStream();
        for (final String field : new String[] { "SFATAL", "C28000",
                "MOAuth bearer authentication failed for user \"" + role + "\"" }) {
            error.writeBytes(field.getBytes(StandardCharsets.UTF_8));
            error.write(0);
        }
        error.write(0);
        return message('E', error.toByteArray());
    }

    /** @return the token of the SASL initial response {@code n,,\x01auth=Bearer <token>\x01\x01} (RFC 7628) */
    private static String bearerToken(final byte[] initialResponse) {
        final String text = new String(initialResponse, StandardCharsets.UTF_8);
        final int start = text.indexOf("auth=Bearer ") + "auth=Bearer ".length();
        return text.substring(start, text.indexOf('\u0001', start));
    }

    static byte[] message(final char type, final byte[] body) {
        final ByteArrayOutputStream message = new ByteArrayOutputStream();
        message.write(type);
        message.writeBytes(ByteBuffer.allocate(Integer.BYTES).putInt(body.length + Integer.BYTES).array());
        message.writeBytes(body);
        return message.toByteArray();
    }

    /** The database's messages: its offer, then its answer to the initial response the gateway sent. */
    private final class Answers extends InputStream {
        private final String role;
        private InputStream current;
        private boolean answered;

        Answers(final byte[] offer, final String role) {
            this.current = new ByteArrayInputStream(offer);
            this.role = role;
        }

        @Override
        public int read() throws IOException {
            int next = this.current.read();
            if (next < 0 && !this.answered) {
                this.answered = true;
                this.current = new ByteArrayInputStream(answer(this.role));
                next = this.current.read();
            }
            return next;
        }
    }
}
