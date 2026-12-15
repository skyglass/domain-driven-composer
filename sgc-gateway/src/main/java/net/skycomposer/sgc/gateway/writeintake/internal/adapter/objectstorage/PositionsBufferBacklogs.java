package net.skycomposer.sgc.gateway.writeintake.internal.adapter.objectstorage;

import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.jmolecules.architecture.hexagonal.SecondaryAdapter;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import net.skycomposer.sgc.gateway.writeintake.application.port.BufferBacklogs;

/**
 * Each buffered schema's backlog from the instance group's state of its write log, also as the gauge
 * {@code sgc.buffer.backlog}, registered at the schema's first asynchronous write on this instance.
 */
@SecondaryAdapter
final class PositionsBufferBacklogs implements BufferBacklogs {
    private final BufferedWriteLogPositions positions;
    private final MeterRegistry registry;
    private final Set<BufferedWriteLogPositions.LogId> measured = ConcurrentHashMap.newKeySet();

    PositionsBufferBacklogs(final BufferedWriteLogPositions positions, final MeterRegistry registry) {
        this.positions = Objects.requireNonNull(positions, "positions must not be null");
        this.registry = Objects.requireNonNull(registry, "registry must not be null");
    }

    @Override
    public long backlog(final String reference, final String schema) {
        if (this.measured.add(new BufferedWriteLogPositions.LogId(reference, schema))) {
            Gauge.builder("sgc.buffer.backlog", this.positions, positions -> positions.backlog(reference, schema))
                    .description("The committed transactions of a buffered schema's write log not applied yet")
                    .tag("reference", reference).tag("schema", schema).register(this.registry);
        }
        return this.positions.backlog(reference, schema);
    }
}
