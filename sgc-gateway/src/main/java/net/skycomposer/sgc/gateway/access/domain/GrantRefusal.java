package net.skycomposer.sgc.gateway.access.domain;

import org.jmolecules.ddd.annotation.ValueObject;

/**
 * Why the grant snapshot refuses an asynchronous write.
 *
 * @param sqlState the SQLSTATE PostgreSQL would answer, or the gateway's own
 * @param message  the message with its error code and mitigation
 */
@ValueObject
public record GrantRefusal(String sqlState, String message) {
    /** @return whether PostgreSQL would refuse the write for a missing privilege ({@code 42501}) */
    public boolean missingPrivilege() {
        return "42501".equals(this.sqlState);
    }

    /** @return the error code the message starts with */
    public String code() {
        final int end = this.message.indexOf(':');
        return end < 0 ? this.message : this.message.substring(0, end);
    }
}
