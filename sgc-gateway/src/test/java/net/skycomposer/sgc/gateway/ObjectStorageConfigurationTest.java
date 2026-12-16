package net.skycomposer.sgc.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.convert.ApplicationConversionService;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import net.skycomposer.sgc.storage.FileSystemObjectStorage;
import net.skycomposer.sgc.storage.ObjectStorage;
import net.skycomposer.sgc.storage.S3ObjectStorage;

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
            .withUserConfiguration(ObjectStorageConfiguration.class, ObjectStorageDirectoryConfiguration.class)
            .withBean(SecretStore.class, () -> this.secrets);

    @Test
    void createsNoStorageWithoutAnEndpoint() {
        this.runner.run(context -> assertThat(context).doesNotHaveBean(ObjectStorage.class));
    }

    // [utest -> dsn~object-storage-behind-one-port~1]
    @Test
    void createsTheStorageWhenAnEndpointIsSet() {
        this.runner.withPropertyValues("sgc.gateway.object-storage.endpoint=http://127.0.0.1:1",
                "sgc.gateway.object-storage.bucket=sgc-gateway",
                "sgc.gateway.object-storage.access-key-id=env:SGC_OBJECT_STORAGE_ACCESS_KEY_ID",
                "sgc.gateway.object-storage.secret-access-key=file:/run/secrets/object-storage-secret-access-key")
                .run(context -> assertThat(context).hasSingleBean(S3ObjectStorage.class));
    }

    // [utest -> dsn~object-storage-behind-one-port~1]
    @Test
    void createsTheStorageInADirectoryForOneInstance(@TempDir final Path directory) {
        this.runner.withPropertyValues("sgc.gateway.object-storage.directory=" + directory)
                .run(context -> assertThat(context).hasSingleBean(ObjectStorage.class)
                        .hasSingleBean(FileSystemObjectStorage.class));
    }

    @Test
    void refusesToStartWithADirectoryAndAnEndpoint(@TempDir final Path directory) {
        this.runner.withPropertyValues("sgc.gateway.object-storage.directory=" + directory,
                "sgc.gateway.object-storage.endpoint=http://127.0.0.1:1",
                "sgc.gateway.object-storage.bucket=sgc-gateway",
                "sgc.gateway.object-storage.access-key-id=env:ID",
                "sgc.gateway.object-storage.secret-access-key=env:KEY")
                .run(context -> assertThat(context).hasFailed().getFailure().rootCause()
                        .hasMessageStartingWith("E-SGC-102"));
    }

    @Test
    void refusesToStartWithAnEndpointButNoBucket() {
        this.runner.withPropertyValues("sgc.gateway.object-storage.endpoint=http://127.0.0.1:1",
                "sgc.gateway.object-storage.access-key-id=env:ID",
                "sgc.gateway.object-storage.secret-access-key=env:KEY")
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
