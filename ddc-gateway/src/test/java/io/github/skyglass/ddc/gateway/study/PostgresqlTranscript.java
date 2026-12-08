package io.github.skyglass.ddc.gateway.study;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What one recorded connection says in PostgreSQL's protocol v3: the startup parameters, the SASL mechanisms the server
 * offers and the one the driver picks with its channel-binding flag, the frontend messages in order, the statements,
 * {@code COPY}, a {@code CancelRequest}, and the errors.
 */
record PostgresqlTranscript(String kind, String protocolVersion, Map<String, String> startupParameters,
        List<String> offeredMechanisms, String chosenMechanism, String channelBindingFlag, boolean authenticated,
        List<Character> frontendMessages, List<String> statements, int maxExecutesPerSync, boolean copy,
        List<String> errors) {

    static PostgresqlTranscript of(final byte[] client, final byte[] server) {
        final ByteBuffer frontend = ByteBuffer.wrap(client);
        final Map<String, String> parameters = new LinkedHashMap<>();
        String kind = "empty";
        String version = "";
        if (frontend.remaining() >= 8) {
            final int length = frontend.getInt();
            final int code = frontend.getInt();
            if (code == RecordingPostgresqlProxy.CANCEL_REQUEST) {
                kind = "CancelRequest";
                frontend.position(Math.min(client.length, length));
            } else {
                kind = "startup";
                version = (code >>> 16) + "." + (code & 0xFFFF);
                final int end = Math.min(client.length, length);
                while (frontend.position() < end - 1) {
                    final String key = cString(frontend);
                    if (key.isEmpty()) {
                        break;
                    }
                    parameters.put(key, cString(frontend));
                }
                frontend.position(end);
            }
        }
        final List<Character> messages = new ArrayList<>();
        final List<String> statements = new ArrayList<>();
        String chosen = "";
        String flag = "";
        int executes = 0;
        int maxExecutes = 0;
        boolean copy = false;
        while (frontend.remaining() >= 5) {
            final char type = (char) frontend.get();
            final int length = frontend.getInt();
            if (length < 4 || length - 4 > frontend.remaining()) {
                break;
            }
            final ByteBuffer body = frontend.slice(frontend.position(), length - 4);
            frontend.position(frontend.position() + length - 4);
            messages.add(type);
            switch (type) {
            case 'p' -> {
                if (chosen.isEmpty() && body.remaining() > 0) {
                    chosen = cString(body);
                    if (body.remaining() >= 5) {
                        body.getInt();
                        flag = String.valueOf((char) body.get());
                    }
                }
            }
            case 'Q' -> statements.add("simple: " + cString(body));
            case 'P' -> {
                cString(body);
                statements.add("extended: " + cString(body));
            }
            case 'E' -> executes++;
            case 'S' -> {
                maxExecutes = Math.max(maxExecutes, executes);
                executes = 0;
            }
            case 'd', 'c' -> copy = true;
            default -> {
                // Bind, Describe, Close, Flush, Terminate: their order is in the messages.
            }
            }
        }
        final List<String> offered = new ArrayList<>();
        final List<String> errors = new ArrayList<>();
        boolean authenticated = false;
        final ByteBuffer backend = ByteBuffer.wrap(server);
        while (backend.remaining() >= 5) {
            final char type = (char) backend.get();
            final int length = backend.getInt();
            if (length < 4 || length - 4 > backend.remaining()) {
                break;
            }
            final ByteBuffer body = backend.slice(backend.position(), length - 4);
            backend.position(backend.position() + length - 4);
            if (type == 'R' && body.remaining() >= 4) {
                final int code = body.getInt();
                if (code == 0) {
                    authenticated = true;
                } else if (code == 10) {
                    for (String mechanism = cString(body); !mechanism.isEmpty(); mechanism = cString(body)) {
                        offered.add(mechanism);
                    }
                }
            } else if (type == 'E') {
                errors.add(errorText(body));
            } else if (type == 'G' || type == 'H') {
                copy = true;
            }
        }
        return new PostgresqlTranscript(kind, version, parameters, offered, chosen, flag, authenticated, messages,
                statements, maxExecutes, copy, errors);
    }

    /** @return the frontend messages without repeats, such as {@code p, Q, P B E S, X} */
    String messageSummary() {
        final StringBuilder summary = new StringBuilder();
        Character previous = null;
        for (final Character message : this.frontendMessages) {
            if (!message.equals(previous)) {
                summary.append(message);
            }
            previous = message;
        }
        return summary.toString();
    }

    private static String errorText(final ByteBuffer body) {
        String code = "";
        String message = "";
        while (body.remaining() > 0) {
            final byte field = body.get();
            if (field == 0) {
                break;
            }
            final String value = cString(body);
            if (field == 'C') {
                code = value;
            } else if (field == 'M') {
                message = value;
            }
        }
        return code + " " + message;
    }

    private static String cString(final ByteBuffer buffer) {
        final int start = buffer.position();
        while (buffer.hasRemaining() && buffer.get() != 0) {
            // to the terminating zero
        }
        final int end = buffer.position() - (buffer.position() > start && buffer.get(buffer.position() - 1) == 0 ? 1 : 0);
        final byte[] bytes = new byte[end - start];
        buffer.get(start, bytes);
        return new String(bytes, StandardCharsets.UTF_8);
    }
}
