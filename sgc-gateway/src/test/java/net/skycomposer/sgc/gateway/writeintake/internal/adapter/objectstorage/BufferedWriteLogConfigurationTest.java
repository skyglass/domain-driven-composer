package net.skycomposer.sgc.gateway.writeintake.internal.adapter.objectstorage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.convert.ApplicationConversionService;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.concurrent.SimpleAsyncTaskScheduler;

import net.skycomposer.sgc.gateway.InstanceGroupEntries;
import net.skycomposer.sgc.gateway.writeintake.application.port.BufferedWriteLog;
import net.skycomposer.sgc.storage.FileSystemObjectStorage;
import net.skycomposer.sgc.storage.ObjectStorage;

/** The buffered write log: in object storage and the instance group, and refusing without either. */
class BufferedWriteLogConfigurationTest {
    private static final InstanceGroupEntries GROUP = new InstanceGroupEntries() {
        @Override
        public String instanceId() {
            return "gw-1";
        }

        @Override
        public long term() {
            return 1;
        }

        @Override
        public CompletableFuture<Long> propose(final String kind, final String idempotencyKey, final byte[] metadata) {
            return CompletableFuture.completedFuture(1L);
        }
    };
    private static final java.util.Set<String> REGISTERED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withInitializer(context -> context.getBeanFactory()
                    .setConversionService(ApplicationConversionService.getSharedInstance()))
            .withUserConfiguration(BufferedWriteLogConfiguration.class)
            .withBean("applicationTaskExecutor", Executor.class, () -> Runnable::run)
            .withBean("taskScheduler", TaskScheduler.class, SimpleAsyncTaskScheduler::new)
            .withBean(io.micrometer.core.instrument.MeterRegistry.class,
                    io.micrometer.core.instrument.simple.SimpleMeterRegistry::new)
            .withBean(net.skycomposer.sgc.gateway.LeaderJobRegistrar.class, () -> (settings, job) -> {
                REGISTERED.add(settings.kind());
                return () -> REGISTERED.remove(settings.kind());
            });

    @Test
    void logsInObjectStorageAndTheInstanceGroupWhenTheGatewayHasBoth(@TempDir final Path bucket) {
        this.runner.withBean(ObjectStorage.class, () -> new FileSystemObjectStorage(bucket))
                .withBean(InstanceGroupEntries.class, () -> GROUP)
                .withPropertyValues("sgc.gateway.buffer.flush-interval=5ms", "sgc.gateway.buffer.flush-size=64KB")
                .run(context -> {
                    assertThat(context.getBean(BufferedWriteLog.class)).isInstanceOf(ObjectStorageBufferedWriteLog.class);
                    assertThat(context).hasSingleBean(BufferedWriteLogPositions.class);
                    assertThat(context).hasSingleBean(WriteLogRetention.class);
                    assertThat(REGISTERED).contains("buffered-write-retention");
                });
    }

    @Test
    void refusesAsynchronousWritesWithoutAnInstanceGroup(@TempDir final Path bucket) {
        this.runner.withBean(ObjectStorage.class, () -> new FileSystemObjectStorage(bucket)).run(context ->
                assertThatThrownBy(context.getBean(BufferedWriteLog.class)
                        .append(IntakeBatchTest.transaction("transfers", null))::join)
                        .hasMessageContaining("E-SGC-107").hasMessageContaining("an instance group"));
    }

    @Test
    void refusesAsynchronousWritesWithoutObjectStorage() {
        this.runner.withBean(InstanceGroupEntries.class, () -> GROUP).run(context ->
                assertThatThrownBy(context.getBean(BufferedWriteLog.class)
                        .append(IntakeBatchTest.transaction("transfers", null))::join)
                        .hasMessageContaining("E-SGC-107").hasMessageContaining("object storage"));
    }
}
