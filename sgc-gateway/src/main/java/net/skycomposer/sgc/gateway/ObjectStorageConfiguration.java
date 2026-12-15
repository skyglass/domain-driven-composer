package net.skycomposer.sgc.gateway;

import java.net.URI;
import java.time.Duration;
import java.util.function.Supplier;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import net.skycomposer.sgc.storage.S3ObjectStorage;
import net.skycomposer.sgc.storage.S3StorageSettings;

/**
 * The gateway's object storage (ADR-155), created only when {@code sgc.gateway.object-storage.endpoint} is set. Its
 * credentials are secret references, read from the secret store whenever a call signs its request, so a rotated secret
 * applies at the next call (ADR-137); none is ever a plain value of the configuration.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty("sgc.gateway.object-storage.endpoint")
public class ObjectStorageConfiguration {

    /**
     * @param endpoint        the storage's URL, for example {@code http://seaweedfs:8333}
     * @param bucket          the bucket, which the operator creates
     * @param region          the signing region; Amazon S3 needs the bucket's
     * @param accessKeyId     the secret reference of the access key ID
     * @param secretAccessKey the secret reference of the secret access key
     * @param connectTimeout  how long opening a connection may take
     * @param requestTimeout  how long a whole call may take
     * @param secrets         the secret store, which reads both credentials at each call
     * @return the storage, closed with the application
     */
    // [impl -> dsn~object-storage-behind-one-port~1]
    @Bean
    public S3ObjectStorage objectStorage(@Value("${sgc.gateway.object-storage.endpoint}") final URI endpoint,
            @Value("${sgc.gateway.object-storage.bucket:}") final String bucket,
            @Value("${sgc.gateway.object-storage.region:us-east-1}") final String region,
            @Value("${sgc.gateway.object-storage.access-key-id}") final String accessKeyId,
            @Value("${sgc.gateway.object-storage.secret-access-key}") final String secretAccessKey,
            @Value("${sgc.gateway.object-storage.connect-timeout:5s}") final Duration connectTimeout,
            @Value("${sgc.gateway.object-storage.request-timeout:30s}") final Duration requestTimeout,
            final SecretStore secrets) {
        return new S3ObjectStorage(new S3StorageSettings(endpoint, bucket, region,
                readAtUse(secrets, SecretReference.parse(accessKeyId)),
                readAtUse(secrets, SecretReference.parse(secretAccessKey)), connectTimeout, requestTimeout));
    }

    static Supplier<String> readAtUse(final SecretStore secrets, final SecretReference reference) {
        return () -> secrets.read(reference).use(String::new);
    }
}
