package net.skycomposer.sgc.gateway.access.domain;

import java.util.Arrays;

import org.jmolecules.ddd.annotation.ValueObject;

import net.skycomposer.sgc.errors.ErrorMessage;

/**
 * What a password means for a role that the database lets log in only with a token, one kind per installation
 * ({@code sgc.gateway.protocol.password-logins}, ADR-61).
 */
@ValueObject
public enum PasswordLogins {
    /** The password is the client's access token, which the gateway checks and forwards. */
    POSTGRESQL("postgresql"),
    /** The password is the client's secret, which the gateway exchanges for the client's token; the user is the client ID. */
    CLIENT_SECRET("client-secret");

    private final String setting;

    PasswordLogins(final String setting) {
        this.setting = setting;
    }

    /**
     * @param setting the value of {@code sgc.gateway.protocol.password-logins}
     * @return the kind it names
     * @throws IllegalArgumentException with error code {@code E-SGC-38} if it names none
     */
    public static PasswordLogins of(final String setting) {
        return Arrays.stream(values()).filter(kind -> kind.setting.equals(setting)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException(ErrorMessage.error("E-SGC-38")
                        .message("sgc.gateway.protocol.password-logins is {{setting}}, which names no kind of password "
                                + "login.", setting)
                        .mitigation("Set it to postgresql, where the password is the client's access token, or to "
                                + "client-secret, where it is the client's secret.")
                        .toString()));
    }
}
