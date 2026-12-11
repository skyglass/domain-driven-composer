package io.github.skyglass.ddc.database.postgresql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.time.Duration;

import javax.net.ssl.SSLSocket;

import org.junit.jupiter.api.Test;

import io.github.skyglass.ddc.database.spi.ProviderEndpoint;
import io.github.skyglass.ddc.database.spi.ReferenceEndpoint;

class ReferenceConnectorTest {
    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    /** A message the relay writes leaves at once, instead of waiting for the database's delayed acknowledgement. */
    @Test
    void sendsEveryMessageToTheDatabaseWithoutDelay() throws Exception {
        try (FakeReferenceDatabase database = new FakeReferenceDatabase();
                SSLSocket socket = ReferenceConnector.connect(reference(database.port()), TestTls.trusting(),
                        TIMEOUT)) {
            assertThat(socket.getTcpNoDelay()).isTrue();
        }
    }

    @Test
    void refusesADatabaseThatDoesNotAcceptTls() throws IOException {
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            Thread.ofVirtual().start(() -> {
                try (Socket accepted = server.accept()) {
                    accepted.getInputStream().readNBytes(8);
                    accepted.getOutputStream().write('N');
                    accepted.getOutputStream().flush();
                    accepted.getInputStream().read();
                } catch (final IOException _) {
                    // the connector closed
                }
            });
            assertThatThrownBy(() -> ReferenceConnector.connect(reference(server.getLocalPort()),
                    TestTls.trusting(), TIMEOUT)).isInstanceOf(ReferenceConnector.ReferenceRefusedException.class)
                    .hasMessageContaining("E-PG-3").hasMessageContaining("does not accept TLS");
        }
    }

    @Test
    void aShimSocketWorksOnTheDatabasesConnectionOnceConnected() throws Exception {
        try (FakeReferenceDatabase database = new FakeReferenceDatabase()) {
            final Socket shim = ReferenceConnector.shimSocket(
                    new ProviderEndpoint(reference(database.port()), TestTls.trusting(), TIMEOUT),
                    (input, output) -> input);
            assertThat(shim.isConnected()).isFalse();
            assertThat(shim.getInetAddress()).isNull();
            assertThat(shim.getSoTimeout()).isZero();
            shim.setSoTimeout(100);
            shim.setTcpNoDelay(true);
            shim.setKeepAlive(true);
            assertThatThrownBy(shim::getInputStream).isInstanceOf(SocketException.class);
            assertThatThrownBy(shim::getOutputStream).isInstanceOf(SocketException.class);
            shim.connect(new InetSocketAddress("localhost", database.port()));
            shim.setSoTimeout(1234);
            shim.setTcpNoDelay(true);
            shim.setKeepAlive(true);
            shim.setReceiveBufferSize(1);
            shim.setSendBufferSize(1);
            assertThat(shim.isConnected()).isTrue();
            assertThat(shim.getInetAddress()).isNotNull();
            assertThat(shim.getSoTimeout()).isEqualTo(1234);
            assertThat(shim.getInputStream()).isNotNull();
            assertThat(shim.getOutputStream()).isNotNull();
            assertThat(shim.isClosed()).isFalse();
            shim.close();
            assertThat(shim.isClosed()).isTrue();
        }
    }

    private static ReferenceEndpoint reference(final int port) {
        return new ReferenceEndpoint("bank", "localhost", port, "bank");
    }
}
