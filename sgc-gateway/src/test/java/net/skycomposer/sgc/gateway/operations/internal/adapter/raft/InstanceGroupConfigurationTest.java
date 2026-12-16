package net.skycomposer.sgc.gateway.operations.internal.adapter.raft;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.boot.convert.ApplicationConversionService;
import org.springframework.mock.env.MockEnvironment;

import net.skycomposer.sgc.gateway.InstanceGroupEntries;
import net.skycomposer.sgc.gateway.InstanceGroupEntryApplier;
import net.skycomposer.sgc.gateway.SecretStore;
import net.skycomposer.sgc.gateway.VaultSecretStore;
import net.skycomposer.sgc.gateway.operations.application.port.EntryApplier;
import net.skycomposer.sgc.gateway.operations.domain.GroupEntry;
import net.skycomposer.sgc.testsupport.TestCertificateAuthority;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

class InstanceGroupConfigurationTest {
    private static final String PREFIX = "sgc.gateway.instance-group.";
    private final SecretStore secrets = new VaultSecretStore(Optional.empty(), false, new SimpleMeterRegistry());

    @Test
    void readsASinglePeerWithItsDefaults(@TempDir final Path directory) {
        final MockEnvironment environment = new MockEnvironment().withProperty(PREFIX + "instance-id", "gw-1")
                .withProperty(PREFIX + "directory", directory.toString());
        final InstanceGroupSettings settings = InstanceGroupConfiguration.settings(environment, this.secrets);
        assertThat(settings.alone()).isTrue();
        assertThat(settings.host()).isEqualTo("127.0.0.1");
        assertThat(settings.port()).isZero();
        assertThat(settings.electionTimeout()).isEqualTo(Duration.ofSeconds(1));
        assertThat(settings.requestTimeout()).isEqualTo(Duration.ofSeconds(5));
        assertThat(settings.snapshotEntries()).isEqualTo(10_000);
        assertThat(settings.tls()).isNull();
    }

    // [utest -> dsn~raft-groups-coordinate-the-gateway~1]
    @Test
    void readsThePeersAndTheirTlsThroughSecretReferences(@TempDir final Path directory) throws IOException {
        final TestCertificateAuthority authority = TestCertificateAuthority.instances();
        final Path keystore = Files.writeString(directory.resolve("keystore.b64"),
                Base64.getMimeEncoder().encodeToString(Files.readAllBytes(authority.serverKeystore())));
        final Path password = Files.writeString(directory.resolve("password"), authority.keystorePassword());
        final MockEnvironment environment = new MockEnvironment();
        environment.setConversionService(new ApplicationConversionService());
        environment.withProperty(PREFIX + "instance-id", "gw-1")
                .withProperty(PREFIX + "peers", "gw-1@a:9871,gw-2@b:9871,gw-3@c:9871")
                .withProperty(PREFIX + "directory", directory.toString())
                .withProperty(PREFIX + "election-timeout", "300ms")
                .withProperty(PREFIX + "keystore", "file:" + keystore)
                .withProperty(PREFIX + "keystore-password", "file:" + password)
                .withProperty(PREFIX + "trusted-certificates", "file:" + authority.caCertificate());
        final InstanceGroupSettings settings = InstanceGroupConfiguration.settings(environment, this.secrets);
        assertThat(settings.peers()).hasSize(3);
        assertThat(settings.electionTimeout()).isEqualTo(Duration.ofMillis(300));
        assertThat(settings.tls()).isNotNull();
    }

    @Test
    void startsAnInstanceThatRunsAlone(@TempDir final Path directory) throws IOException {
        final MockEnvironment environment = new MockEnvironment().withProperty(PREFIX + "instance-id", "gw-1")
                .withProperty(PREFIX + "directory", directory.toString());
        final List<String> shared = new CopyOnWriteArrayList<>();
        final InstanceGroupEntryApplier sharedApplier = new InstanceGroupEntryApplier() {
            @Override
            public String kind() {
                return "shared";
            }

            @Override
            public void apply(final long index, final byte[] metadata) {
                shared.add(new String(metadata, StandardCharsets.UTF_8));
            }

            @Override
            public byte[] snapshot() {
                return new byte[0];
            }

            @Override
            public void restore(final byte[] snapshot) {
                shared.clear();
            }
        };
        final InstanceGroupConfiguration configuration = new InstanceGroupConfiguration();
        try (RatisInstanceGroup group = configuration.instanceGroup(environment, this.secrets,
                new StaticListableBeanFactory().getBeanProvider(EntryApplier.class),
                new StaticListableBeanFactory(Map.of("shared", sharedApplier))
                        .getBeanProvider(InstanceGroupEntryApplier.class),
                Runnable::run)) {
            assertThat(InstanceGroupPeers.await(() -> group.status().leads(), Duration.ofSeconds(10))).isTrue();
            final InstanceGroupEntries entries = configuration.instanceGroupSharedEntries(group);
            assertThat(entries.instanceId()).isEqualTo("gw-1");
            assertThat(entries.term()).isPositive();
            assertThat(entries.propose("shared", "entry-1", "metadata".getBytes(StandardCharsets.UTF_8)).join())
                    .isPositive();
            assertThat(shared).containsExactly("metadata");
            assertThatThrownBy(entries.propose("shared", "entry-2", new byte[GroupEntry.MAX_METADATA_BYTES + 1])::join)
                    .hasMessageContaining("E-SGC-59");
        }
    }

    @Test
    void refusesAKeyStoreWithoutItsPasswordOrTrust() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> InstanceGroupConfiguration.tls(this.secrets, "file:/keystore", "", "file:/ca"))
                .withMessageStartingWith("E-SGC-64:");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> InstanceGroupConfiguration.tls(this.secrets, "file:/keystore", "file:/p", ""))
                .withMessageStartingWith("E-SGC-64:");
    }

    @Test
    void refusesUnreadableTlsMaterial(@TempDir final Path directory) throws IOException {
        final Path keystore = Files.writeString(directory.resolve("keystore.b64"), "bm90IGEga2V5IHN0b3Jl");
        final Path password = Files.writeString(directory.resolve("password"), "s3cr3t-value");
        assertThatIllegalStateException().isThrownBy(() -> InstanceGroupConfiguration.tls(this.secrets,
                "file:" + keystore, "file:" + password, "file:" + password))
                .withMessageStartingWith("E-SGC-62:").withMessageContaining("sgc.gateway.instance-group.keystore");
    }
}
