package net.skycomposer.sgc.gateway.writeintake.internal.adapter.objectstorage;

import java.util.List;

import net.skycomposer.sgc.gateway.LoggedAsynchronousWrites;
import java.time.Duration;
import java.util.concurrent.Executor;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.util.unit.DataSize;

import net.skycomposer.sgc.gateway.BufferedWriteCommits;
import net.skycomposer.sgc.gateway.InstanceGroupEntries;
import io.micrometer.core.instrument.MeterRegistry;
import net.skycomposer.sgc.gateway.writeintake.application.port.BufferBacklogs;
import net.skycomposer.sgc.gateway.writeintake.application.port.BufferedWriteLog;
import net.skycomposer.sgc.storage.ObjectStorage;

/**
 * The buffered write log (ADR-149): in object storage and the instance group when the gateway has both, and otherwise
 * one that refuses every asynchronous transaction with the setting it misses.
 */
@Configuration(proxyBeanMethods = false)
class BufferedWriteLogConfiguration {

    @Bean
    BufferedWriteLogPositions bufferedWriteLogPositions(final ObjectProvider<BufferedWriteCommits> commits) {
        // asked at each commit: the listener is the leader's apply job, which is built after the log
        return new BufferedWriteLogPositions((reference, schema) -> commits
                .ifAvailable(listener -> listener.committed(reference, schema)));
    }

    @Bean
    BufferedWriteAppliedPositions bufferedWriteAppliedPositions(final BufferedWriteLogPositions positions) {
        return new BufferedWriteAppliedPositions(positions);
    }

    @Bean
    BufferBacklogs bufferBacklogs(final BufferedWriteLogPositions positions, final MeterRegistry registry) {
        return new PositionsBufferBacklogs(positions, registry);
    }

    @Bean
    LoggedAsynchronousWrites loggedAsynchronousWrites(final ObjectProvider<ObjectStorage> storage,
            final ObjectProvider<InstanceGroupEntries> group, final BufferedWriteLogPositions positions) {
        final ObjectStorage objects = storage.getIfAvailable();
        final InstanceGroupEntries entries = group.getIfAvailable();
        if (objects == null || entries == null) {
            return new LoggedAsynchronousWrites() {
                @Override
                public List<SchemaLog> logs() {
                    return List.of();
                }

                @Override
                public List<Logged> after(final String reference, final String schema, final long position,
                        final int limit) {
                    return List.of();
                }

                @Override
                public void applied(final String reference, final String schema, final long position) {
                    // without the write log, nothing is applied
                }
            };
        }
        return new ObjectStorageLoggedAsynchronousWrites(objects, positions, entries);
    }

    @Bean
    BufferedWriteLog bufferedWriteLog(final ObjectProvider<ObjectStorage> storage,
            final ObjectProvider<InstanceGroupEntries> group, final BufferedWriteLogPositions positions,
            @Value("${sgc.gateway.buffer.flush-interval:2ms}") final Duration flushInterval,
            @Value("${sgc.gateway.buffer.flush-size:1MB}") final DataSize flushSize,
            @Value("${sgc.gateway.instance-group.request-timeout:5s}") final Duration requestTimeout,
            @Qualifier("applicationTaskExecutor") final Executor uploads,
            @Qualifier("taskScheduler") final TaskScheduler timer) {
        final InstanceGroupEntries entries = group.getIfAvailable();
        if (entries == null) {
            return new UnavailableBufferedWriteLog("an instance group");
        }
        final ObjectStorage objects = storage.getIfAvailable();
        if (objects == null) {
            return new UnavailableBufferedWriteLog("object storage");
        }
        return new ObjectStorageBufferedWriteLog(objects, entries, positions,
                new ObjectStorageBufferedWriteLog.Settings(flushInterval, flushSize.toBytes(), requestTimeout), uploads,
                timer);
    }
}
