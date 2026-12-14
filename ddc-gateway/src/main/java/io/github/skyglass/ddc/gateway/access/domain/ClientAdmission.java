package io.github.skyglass.ddc.gateway.access.domain;

import java.util.Arrays;
import java.util.Set;

import org.jmolecules.ddd.annotation.ValueObject;

import io.github.skyglass.ddc.errors.ErrorMessage;

/**
 * Which clients the identity provider admits to the database (ADR-145): admission can only refuse, and once a client
 * is connected, only its own role's grants decide what it may do.
 */
@ValueObject
public enum ClientAdmission {
    /** A client is admitted only while its account is enabled and holds {@link #CLIENT_ROLE}. */
    ROLE("role"),
    /** Every client whose login the database accepts is admitted. */
    NONE("none");

    /** The identity provider's role that admits a client to the database through the gateway. */
    public static final String CLIENT_ROLE = "ddc-gateway-client";

    private final String setting;

    ClientAdmission(final String setting) {
        this.setting = setting;
    }

    /**
     * @param setting the value of {@code ddc.gateway.protocol.admission}
     * @return the admission it names
     * @throws IllegalArgumentException with error code {@code E-DDC-79} if it names none
     */
    public static ClientAdmission of(final String setting) {
        return Arrays.stream(values()).filter(admission -> admission.setting.equals(setting)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException(ErrorMessage.error("E-DDC-79")
                        .message("ddc.gateway.protocol.admission is {{setting}}, which names no admission.", setting)
                        .mitigation("Set it to role, which admits only clients holding ddc-gateway-client, or to none.")
                        .toString()));
    }

    /** @return the setting's value */
    public String setting() {
        return this.setting;
    }

    /**
     * @param enabled whether the identity provider lets the account log in
     * @param roles   the account's roles at the identity provider
     * @return whether the client is admitted
     */
    // [impl -> dsn~postgresql-authorizes-keycloak-admits~1]
    public boolean admits(final boolean enabled, final Set<String> roles) {
        return this == NONE || enabled && roles.contains(CLIENT_ROLE);
    }
}
