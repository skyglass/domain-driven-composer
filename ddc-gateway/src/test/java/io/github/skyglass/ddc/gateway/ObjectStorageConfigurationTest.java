package io.github.skyglass.ddc.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;
import org.springframework.boot.convert.ApplicationConversionService;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import io.github.skyglass.ddc.storage.ObjectStorage;
import io.github.skyglass.ddc.storage.S3ObjectStorage;

/** The gateway's object storage: only with an endpoint, and with credentials read through secret references. */
class ObjectStorageConfigurationTest {
    private final List<SecretReference> read = new ArrayList<>();
    private final SecretStore secrets = reference -> {
        this.read.add(reference);
        return Secret.of("value of " + reference.location());
    };
    // Spring Boot's conversions, as in the gateway: "5s" is a Duration.
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withInitializer(context -> context.getBeanFactory()
                    .setConversionService(ApplicationConversionService.getSharedInstance()))
            .withUserConfiguration(ObjectStorageConfiguration.class)
            .withBean(SecretStore.class, () -> this.secrets);

    @Test
    void createsNoStorageWithoutAnEndpoint() {
        this.runner.run(context -> assertThat(context).doesNotHaveBean(ObjectStorage.class));
    }

    // [utest -> dsn~object-storage-behind-one-port~1]
    @Test
    void createsTheStorageWhenAnEndpointIsSet() {
        this.runner.withPropertyValues("ddc.gateway.object-storage.endpoint=http://127.0.0.1:1",
                "ddc.gateway.object-storage.bucket=ddc-gateway",
                "ddc.gateway.object-storage.access-key-id=env:DDC_OBJECT_STORAGE_ACCESS_KEY_ID",
                "ddc.gateway.object-storage.secret-access-key=file:/run/secrets/object-storage-secret-access-key")
                .run(context -> assertThat(context).hasSingleBean(S3ObjectStorage.class));
    }

    @Test
    void refusesToStartWithAnEndpointButNoBucket() {
        this.runner.withPropertyValues("ddc.gateway.object-storage.endpoint=http://127.0.0.1:1",
                "ddc.gateway.object-storage.access-key-id=env:ID",
                "ddc.gateway.object-storage.secret-access-key=env:KEY")
                .run(context -> assertThat(context).hasFailed().getFailure().rootCause()
                        .hasMessageStartingWith("E-OBJ-3"));
    }

    // [utest -> dsn~object-storage-behind-one-port~1]
    @Test
    void readsACredentialThroughItsSecretReferenceAtEveryUse() {
        final SecretReference reference = SecretReference.parse("file:/run/secrets/object-storage-secret-access-key");
        final Supplier<String> credential = ObjectStorageConfiguration.readAtUse(this.secrets, reference);
        assertThat(this.read).isEmpty();
        assertThat(credential.get()).isEqualTo("value of file:/run/secrets/object-storage-secret-access-key");
        credential.get();
        assertThat(this.read).containsExactly(reference, reference);
    }
}
