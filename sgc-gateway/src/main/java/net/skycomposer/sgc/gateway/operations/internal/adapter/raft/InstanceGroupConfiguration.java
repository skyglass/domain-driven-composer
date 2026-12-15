package net.skycomposer.sgc.gateway.operations.internal.adapter.raft;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.Executor;
import java.util.stream.Stream;

import javax.net.ssl.KeyManager;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import net.skycomposer.sgc.errors.ErrorMessage;
import net.skycomposer.sgc.gateway.InstanceGroupEntryApplier;
import net.skycomposer.sgc.gateway.ProtocolTls;
import net.skycomposer.sgc.gateway.SecretReference;
import net.skycomposer.sgc.gateway.SecretStore;
import net.skycomposer.sgc.gateway.TrustedCertificates;
import net.skycomposer.sgc.gateway.operations.application.port.EntryApplier;

/**
 * Starts this instance's peer of the instance group when {@code sgc.gateway.instance-group.instance-id} is set
 * (ADR-196): alone without {@code peers}, as in development, or as one of the installation's peers with mutual TLS.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty("sgc.gateway.instance-group.instance-id")
class InstanceGroupConfiguration {
    private static final String PREFIX = "sgc.gateway.instance-group.";

    @Bean(destroyMethod = "close")
    RatisInstanceGroup instanceGroup(final Environment settings, final SecretStore secrets,
            final ObjectProvider<EntryApplier> appliers, final ObjectProvider<InstanceGroupEntryApplier> sharedAppliers,
            @Qualifier("applicationTaskExecutor") final Executor executor) {
        final RatisInstanceGroup group = new RatisInstanceGroup(settings(settings, secrets),
                Stream.concat(appliers.orderedStream(),
                        sharedAppliers.orderedStream().map(InstanceGroupSharedEntries::applier)).toList(),
                executor);
        try {
            group.start();
            return group;
        } catch (final RuntimeException failure) {
            try {
                group.close();
            } catch (final IOException closing) {
                failure.addSuppressed(closing);
            }
            throw failure;
        }
    }

    @Bean
    InstanceGroupSharedEntries instanceGroupSharedEntries(final RatisInstanceGroup group) {
        return new InstanceGroupSharedEntries(group);
    }

    @Bean
    LeaderJobHeartbeats leaderJobHeartbeats() {
        return new LeaderJobHeartbeats();
    }

    @Bean
    InstanceGroupLeaderElection instanceGroupLeaderElection(final RatisInstanceGroup group,
            final LeaderJobHeartbeats heartbeats, final Environment settings) {
        return new InstanceGroupLeaderElection(group, heartbeats, requestTimeout(settings));
    }

    static InstanceGroupSettings settings(final Environment settings, final SecretStore secrets) {
        final String keystore = settings.getProperty(PREFIX + "keystore", "");
        final InstanceGroupSettings.Tls tls = keystore.isBlank() ? null
                : tls(secrets, keystore, settings.getProperty(PREFIX + "keystore-password", ""),
                        settings.getProperty(PREFIX + "trusted-certificates", ""));
        return new InstanceGroupSettings(settings.getRequiredProperty(PREFIX + "instance-id"),
                InstanceGroupSettings.parsePeers(settings.getProperty(PREFIX + "peers", "")),
                settings.getProperty(PREFIX + "host", "127.0.0.1"), settings.getProperty(PREFIX + "port", Integer.class, 0),
                Path.of(settings.getRequiredProperty(PREFIX + "directory")),
                settings.getProperty(PREFIX + "election-timeout", Duration.class, Duration.ofSeconds(1)),
                requestTimeout(settings),
                settings.getProperty(PREFIX + "snapshot-entries", Long.class, 10_000L), tls);
    }

    static InstanceGroupSettings.Tls tls(final SecretStore secrets, final String keystore, final String password,
            final String trustedCertificates) {
        if (password.isBlank() || trustedCertificates.isBlank()) {
            throw new IllegalArgumentException(ErrorMessage.error("E-SGC-64")
                    .message("The instance group's key store is set without its password or the certificates the "
                            + "peers trust.")
                    .mitigation("Set sgc.gateway.instance-group.keystore-password and "
                            + "sgc.gateway.instance-group.trusted-certificates as secret references.")
                    .toString());
        }
        try {
            final KeyManager[] keys = ProtocolTls.keyManagers(secrets.read(SecretReference.parse(keystore)),
                    secrets.read(SecretReference.parse(password)));
            final TrustManager[] trust = TrustedCertificates.trustManagers(
                    secrets.read(SecretReference.parse(trustedCertificates)), PREFIX + "trusted-certificates");
            return new InstanceGroupSettings.Tls(keys[0], firstX509(trust));
        } catch (final IllegalStateException exception) {
            throw new IllegalStateException(ErrorMessage.error("E-SGC-62")
                    .message("The instance group's TLS material cannot be read: {{cause}}.", exception.getMessage())
                    .mitigation("Store the installation's PKCS12 key store, base64-encoded, behind "
                            + "sgc.gateway.instance-group.keystore, its password behind "
                            + "sgc.gateway.instance-group.keystore-password, and the PEM certificate of the "
                            + "installation's CA behind sgc.gateway.instance-group.trusted-certificates.")
                    .toString(), exception);
        }
    }

    private static TrustManager firstX509(final TrustManager[] managers) {
        for (final TrustManager manager : managers) {
            if (manager instanceof X509TrustManager) {
                return manager;
            }
        }
        return managers[0];
    }

    private static Duration requestTimeout(final Environment settings) {
        return settings.getProperty(PREFIX + "request-timeout", Duration.class, Duration.ofSeconds(5));
    }
}
