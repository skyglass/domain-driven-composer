package io.github.skyglass.ddc.database.spi;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** The lease of a gateway that bounds no sessions, which a plugin gets by default. */
class SessionLeaseTest {
    @Test
    void anUnboundedLeaseIsNeverRefusedAndNeverEndsTheSession() {
        final SessionLease lease = new ProtocolSession() {
            @Override
            public javax.net.ssl.SSLContext referenceTls() {
                return null;
            }

            @Override
            public java.util.concurrent.Executor threads() {
                return Runnable::run;
            }

            @Override
            public java.time.Duration loginTimeout() {
                return java.time.Duration.ZERO;
            }

            @Override
            public ReferenceEndpoint open(final String database) {
                return null;
            }

            @Override
            public java.util.List<ReferenceEndpoint> references() {
                return java.util.List.of();
            }

            @Override
            public java.util.Optional<GatewayAnswer.Refused> refusal(final String statement,
                    final SessionSearchPath searchPath, final String reference) {
                return java.util.Optional.empty();
            }

            @Override
            public java.util.Optional<java.util.List<String>> describeGatewayStatement(final String statement) {
                return java.util.Optional.empty();
            }

            @Override
            public java.util.Optional<GatewayAnswer> gatewayStatement(final String statement,
                    final String sessionSchema, final String reference, final ClientSessionAccess session) {
                return java.util.Optional.empty();
            }
        }.leaseSession();
        lease.inTransaction(true);
        lease.close();
        assertThat(lease.refusal()).isEmpty();
        assertThat(lease.end()).isNotDone();
    }
}
