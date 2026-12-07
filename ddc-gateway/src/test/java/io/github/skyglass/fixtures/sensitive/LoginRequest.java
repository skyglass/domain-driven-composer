package io.github.skyglass.fixtures.sensitive;

/**
 * Holds a credential and a token in plain text, which ADR-136 forbids: the generated {@code toString()} prints both.
 *
 * @param user        the login name, not sensitive
 * @param password    a credential in plain text
 * @param accessToken a token in plain text
 */
public record LoginRequest(String user, char[] password, String accessToken) {
}
