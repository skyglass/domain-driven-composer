package io.github.skyglass.ddc.gateway.operations.internal.adapter.raft;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.skyglass.ddc.testsupport.TestCertificateAuthority;

class InstanceGroupSettingsTest {
    private static final Path DIRECTORY = Path.of("target", "instance-group");

    private static InstanceGroupSettings settings(final String id, final String peers,
            final InstanceGroupSettings.Tls tls) {
        return new InstanceGroupSettings(id, InstanceGroupSettings.parsePeers(peers), "127.0.0.1", 0, DIRECTORY,
                Duration.ofSeconds(1), Duration.ofSeconds(5), 10_000, tls);
    }

    @Test
    void parsesPeers() {
        assertThat(InstanceGroupSettings.parsePeers(" gw-1@gw-1.internal:9871, gw-2@10.0.0.2:9871 ,"))
                .containsExactly(new InstanceGroupSettings.Peer("gw-1", "gw-1.internal", 9871),
                        new InstanceGroupSettings.Peer("gw-2", "10.0.0.2", 9871));
    }

    @Test
    void refusesAPeerOfAnotherForm() {
        assertThatIllegalArgumentException().isThrownBy(() -> InstanceGroupSettings.parsePeers("gw-1:9871"))
                .withMessageStartingWith("E-DDC-61:").withMessageContaining("<id>@<host>:<port>");
    }

    @Test
    void refusesAPortThatIsNoNumber() {
        assertThatIllegalArgumentException().isThrownBy(() -> InstanceGroupSettings.parsePeers("gw-1@host:http"))
                .withMessageStartingWith("E-DDC-61:").withMessageContaining("not a number");
    }

    @Test
    void runsAloneWithoutPeers() {
        assertThat(settings("gw-1", "", null).alone()).isTrue();
    }

    @Test
    void refusesPeersThatDoNotListThisInstance() {
        assertThatIllegalArgumentException().isThrownBy(() -> settings("gw-9", "gw-1@a:1", null))
                .withMessageStartingWith("E-DDC-61:").withMessageContaining("gw-9");
    }

    // [utest -> dsn~raft-groups-coordinate-the-gateway~1]
    @Test
    void refusesSeveralPeersWithoutTls() {
        assertThatIllegalArgumentException().isThrownBy(() -> settings("gw-1", "gw-1@a:1,gw-2@b:1", null))
                .withMessageStartingWith("E-DDC-61:").withMessageContaining("ddc.gateway.instance-group.keystore");
    }

    @Test
    void keepsItsPeers() {
        final InstanceGroupSettings.Tls tls = InstanceGroupPeers.tls(
                TestCertificateAuthority.instances(),
                TestCertificateAuthority.instances());
        assertThat(settings("gw-1", "gw-1@a:1,gw-2@b:2", tls).peers()).extracting(InstanceGroupSettings.Peer::address)
                .isEqualTo(List.of("a:1", "b:2"));
    }
}
