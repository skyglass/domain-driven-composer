package net.skycomposer.sgc.gateway;

import java.nio.file.Path;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import net.skycomposer.sgc.errors.ErrorMessage;
import net.skycomposer.sgc.storage.FileSystemObjectStorage;

/**
 * The gateway's object storage in a directory (ADR-155), for one instance and for tests, created only when
 * {@code sgc.gateway.object-storage.directory} is set; an installation of several instances sets an endpoint instead.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty("sgc.gateway.object-storage.directory")
public class ObjectStorageDirectoryConfiguration {

    /**
     * @param directory the directory that is the bucket, which the operator creates
     * @param endpoint  the storage's URL, which must not be set as well
     * @return the storage
     */
    // [impl -> dsn~object-storage-behind-one-port~1]
    @Bean
    public FileSystemObjectStorage directoryObjectStorage(
            @Value("${sgc.gateway.object-storage.directory}") final Path directory,
            @Value("${sgc.gateway.object-storage.endpoint:}") final String endpoint) {
        if (!endpoint.isBlank()) {
            throw new IllegalStateException(ErrorMessage.error("E-SGC-102")
                    .message("The gateway's object storage is set twice: as the directory {{directory}} and as the "
                            + "endpoint {{endpoint}}.", directory, endpoint)
                    .mitigation("Set either sgc.gateway.object-storage.directory, for one instance, or "
                            + "sgc.gateway.object-storage.endpoint, for several instances.")
                    .toString());
        }
        return new FileSystemObjectStorage(directory);
    }
}
