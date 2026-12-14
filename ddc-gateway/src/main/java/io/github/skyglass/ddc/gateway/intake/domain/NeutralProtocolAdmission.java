package io.github.skyglass.ddc.gateway.intake.domain;

import java.util.Collections;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.jmolecules.ddd.annotation.ValueObject;

import io.github.skyglass.ddc.errors.ErrorMessage;

/**
 * Decides what the gateway's WebSocket protocol lets in before a statement runs ({@code dom~neutral-protocol-admission~1},
 * ADR-152, ADR-185): a handshake without a browser origin or with an allowed one, a protocol version the gateway
 * serves, and the login as a session's first message.
 *
 * @param allowedOrigins the browser origins the installation allows, such as {@code https://console.example}
 * @param servedVersions the protocol versions the gateway serves
 */
@ValueObject
public record NeutralProtocolAdmission(Set<String> allowedOrigins, SortedSet<Integer> servedVersions) {
    /** The command that must open a session. */
    public static final String LOGIN_COMMAND = "login";
    /** The SQLSTATE of a session the gateway does not open. */
    public static final String REJECTED = "08004";
    /** The SQLSTATE of a message out of the protocol's order. */
    public static final String PROTOCOL_VIOLATION = "08P01";

    /** Keeps the origins in lower case and both sets unchangeable. */
    public NeutralProtocolAdmission {
        allowedOrigins = allowedOrigins.stream().map(NeutralProtocolAdmission::normalized)
                .collect(Collectors.toUnmodifiableSet());
        servedVersions = Collections.unmodifiableSortedSet(new TreeSet<>(servedVersions));
    }

    /**
     * @param origin the {@code Origin} header of the handshake, which browsers send and database drivers do not
     * @return why the handshake is refused, or empty when it is admitted
     */
    // [impl -> dsn~websocket-handshake-refuses-browser-origins~1]
    public Optional<Refusal> handshake(final Optional<String> origin) {
        if (origin.isEmpty() || this.allowedOrigins.contains(normalized(origin.get()))) {
            return Optional.empty();
        }
        return Optional.of(new Refusal(REJECTED, ErrorMessage.error("E-DDC-50")
                .message("The gateway refused the WebSocket handshake of a web page of {{origin}}.", origin.get())
                .mitigation("Connect with a database driver, which sends no browser origin, or ask the operator to "
                        + "add the origin to ddc.gateway.ws.allowed-origins (now: {{allowed|uq}}).", allowed())
                .toString()));
    }

    /**
     * @param version the protocol version the client's login names
     * @return why the login is refused, or empty when the gateway serves the version
     */
    // [impl -> dsn~database-neutral-protocol-over-websocket~1]
    public Optional<Refusal> login(final int version) {
        if (this.servedVersions.contains(version)) {
            return Optional.empty();
        }
        return Optional.of(new Refusal(REJECTED, ErrorMessage.error("E-DDC-51")
                .message("The gateway does not serve the protocol version {{version}}.", version)
                .mitigation("Log in with one of the protocol versions {{served|uq}}, or update the client's driver.",
                        this.servedVersions.stream().map(String::valueOf).collect(Collectors.joining(", ")))
                .toString()));
    }

    /**
     * @param command the command of a session's first message
     * @return why the message is refused, or empty when it is the login
     */
    public Optional<Refusal> firstMessage(final String command) {
        if (LOGIN_COMMAND.equals(command)) {
            return Optional.empty();
        }
        return Optional.of(new Refusal(PROTOCOL_VIOLATION, ErrorMessage.error("E-DDC-52")
                .message("The gateway received the command {{command}} before the session's login.", command)
                .mitigation("Send the command login first, with the protocol version and the client's own login.")
                .toString()));
    }

    private String allowed() {
        return this.allowedOrigins.isEmpty() ? "none" : String.join(", ", new TreeSet<>(this.allowedOrigins));
    }

    private static String normalized(final String origin) {
        return origin.trim().toLowerCase(Locale.ROOT);
    }
}
