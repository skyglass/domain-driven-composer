package net.skycomposer.sgc.gateway.writeintake.internal.adapter.objectstorage;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

class PositionsBufferBacklogsTest {
    @Test
    void measuresTheBacklogOfEachSchemaItWasAskedAbout() {
        final BufferedWriteLogPositions positions = new BufferedWriteLogPositions();
        final SimpleMeterRegistry registry = new SimpleMeterRegistry();
        final PositionsBufferBacklogs backlogs = new PositionsBufferBacklogs(positions, registry);

        assertThat(backlogs.backlog("rewind-bank", "transfers")).isZero();
        assertThat(backlogs.backlog("rewind-bank", "transfers")).isZero();

        assertThat(registry.find("sgc.buffer.backlog").tag("schema", "transfers").gauges()).hasSize(1);
        assertThat(registry.get("sgc.buffer.backlog").tag("reference", "rewind-bank").gauge().value()).isZero();
    }
}
